# HoloSkirmish MVP-0 真机实战与小白接线逐行审查 (`MVP0_FIELD_AUDIT.md`)

> 审查官：`field-critic` | 目标：拦截一切“Host Mock 全绿但真机通电首日即死”的隐蔽缺陷（严禁写业务代码，仅精准定位 file:line 与必改项）。

## 一、硬件固件与接线指南实审 (`lead/hardware-blaster @ 93e518b`) — ⛔ 7 项阻断级缺陷

1. **⛔ BLE Notify 发 COBS 与 RX / 安卓裸帧协议炸裂**
   - 位置：`firmware/mvp0/src/hal/esp32s3_hal.cpp` L39 vs L255–260
   - 缺陷：BLE `RxCallbacks::onWrite` 走 `decodeGearLinkRaw` 裸帧，但 `sendFrame()` BLE Notify 发的是 `cobs + 0x00`；安卓 `#120` 已锁定 BLE 走 raw 帧，真机首日上行 100% CRC 丢包。
   - 必改：BLE Notify 直接发送 `raw, rawLen`（COBS 仅保留给 `Serial` USB-CDC）。

2. **⛔ NimBLE-Arduino v1/v2 API 混写，PlatformIO 实板无法编译**
   - 位置：`firmware/mvp0/platformio.ini` L21 (`NimBLE-Arduino@^1.4.2`) vs `esp32s3_hal.cpp` L23/L34
   - 缺陷：L23 使用 v1 `ble_gap_conn_desc*`，L34 却混写 v2 才有的 `NimBLEConnInfo&`；Host 单测跳过 `esp32s3_hal.cpp` 掩盖了编译错误。
   - 必改：统一对齐 `NimBLE-Arduino@^1.4.2` 的 `onWrite(NimBLECharacteristic* pCharacteristic)`（或 `ble_gap_conn_desc*`）。

3. **⛔ `CMD_MATCH_CFG` 未联动 `BlasterController` + `reload()` 不同步遥测**
   - 位置：`src/main.cpp` L43–55、`src/hitrig/hitrig_controller.cpp` L72–79、`src/blaster/blaster_controller.cpp` L39–41
   - 缺陷：主机下发 `CMD_MATCH_CFG` 只改 `HitRig`，从未同步调用 `BlasterController::configure()`！两块板发射端永远用默认 `playerId=1` / `matchSalt=0`，对手端被 `srcId==playerId` 过滤，且切 `HIDE_ALL` 不掩码发射端残弹；短按 `reload()` 也不更新 `HitRig::cachedWireAmmo_`（换弹后心跳/HUD 仍显示 0 发直到开下一枪）。
   - 必改：通过配置回调接口把 `CMD_MATCH_CFG` 同步给 `BlasterController::configure()`；`reload()` 主动通知 `HitRig` 刷新 `wireSafeAmmo()` 与 `magFlags()`。

4. **⛔ Outbox 1000 Hz 洪水泛滥 + `cdcActive_` 永久假在线**
   - 位置：`src/hitrig/hitrig_controller.cpp` L589–594、`src/hal/esp32s3_hal.cpp` L253、`src/main.cpp` L65
   - 缺陷：`sendFrame()` 每次把 `cdcActive_ = true`（即使未接 USB）；且 `flushOutboxAndHeartbeat()` 只要有未 ACK 事件就在 `delay(1)` 循环里每 **1 ms（1000 Hz）** 重复轰炸 BLE/串口！
   - 必改：`cdcActive_` 仅由 `static_cast<bool>(Serial)` 或串口真实收包驱动；Outbox 重传增加 `≥250 ms` 间隔节流。

5. **⛔ 命中零蜂鸣 + 蜂鸣器高/低电平触发打架**
   - 位置：`src/hitrig/hitrig_controller.cpp` L409–466、`src/hal/esp32s3_hal.cpp` L159–175、`docs/BREADBOARD_WIRING_GUIDE.md` L35/45/70
   - 缺陷：接线指南 L70 写“板 1 射板 2 听蜂鸣器短鸣”验发射，但 `handleValidHit()` / `triggerElimination()` **从未调用 `buzzer_.beep()`**！另 `esp32s3_hal.cpp` 写高电平触发（`HIGH` 响），而原规范写淘宝主流低电平有源蜂鸣器模块（买错通电长鸣），指南 L35 也未写清 3 针模块 `VCC/GND/IO` 与极性。
   - 必改：受击短鸣（如 80 ms）、阵亡长鸣（如 300 ms）、复活短鸣（如 120 ms）；固件定义清晰宏（如 `BUZZER_ACTIVE_LOW`）并在指南 L14/L35 写死 3 针接法与对应触发电平选型。

6. **⛔ 单板 TX 阻塞导致 32 ms RX 消隐窗口在发完瞬间耗尽**
   - 位置：`src/blaster/blaster_controller.cpp` L69–70、`src/hal/esp32s3_hal.cpp` L103–105
   - 缺陷：`onBlasterTxStarted(nowMs, 32)` 取发送前时刻，随后 `rmt_write_items` 阻塞 26–31 ms，发完仅剩 1–6 ms 消隐且 RMT RX 环形缓冲已积存自射回波。
   - 必改：在 `transmitFrame()` 返回后用最新 `clock_.millis()` 延长消隐窗口（如发完后再延 +15 ms）并在发完后立即清空 RMT RX 积存回波。

7. **⛔ `docs/BREADBOARD_WIRING_GUIDE.md` 3 处小白实操硬错**
   - **BOM 漏料**（L11/L13）：缺 `100Ω`（L57 用）、`22Ω 1/2W`（L29 用）以及**公对公杜邦线**（只有母对公插不了面包板内跨线）；
   - **断光自测写错**（L70）：“拔掉 GPIO 4”无法验证死机常高断光，应改为**将 `470nF` 输入端短接 `3V3` 验证 `<0.5 ms` 自动熄灭**；
   - **遮光筒套错对象**（L71）：“**收发管**加 7 cm 黑纸筒”会把接收头 `TSOP4856` 视野缩成 ±2.5° 彻底打不中！必须改为**仅发射管 `TSAL6100` 套 7 cm 黑纸筒，`TSOP4856` 严禁套筒**（板间用小纸片隔断直漏即可）。

---

## 二、安卓 MVP-0 实审 (`lead/android-app-map @ c4cd40e`) — ⛔ 6 项真机首日必死缺陷

1. **⛔ 10 秒误锁枪 + 联机空壳（`MatchSessionRepository.kt`）**
   - L211：`val oobActive = sz.inSpawnZone.not()` 把“离开出生点”当越界，MVP-0 开局 10 秒全员永久 `RULE_LOCKED`（同 `#127`）→ MVP-0 无地图时 `oobActive` 必置 `false`（仅由 `ArenaLocationPort` 驱动）；
   - L88–140：`startHosting()` / `joinMatch()` **从未下发 `GearLinkCommand.ConfigureMatch` 给 ESP32-S3**；
   - L177–191：`processLocalEvent()` **从未回发 `GearLinkCommand.Ack(eventSeq)` 清硬件 Outbox**，也未将受击/淘汰经 `matchTransportPort` 上报房主；
   - L227–231：`matchTransportPort.inboundFrames.collect { _ -> }` **为空注释死代码**，两台手机 TCP 建连后 0 规则同步、0 战果同步！

2. **⛔ USB-CDC 必乱码/无权限 + BLE 地址写死全零（真机完全连不上 ESP32-S3）**
   - `MainActivity.kt` L96：`gearLink.switchToBle("00:00:00:00:00:00")` 硬编码全零 MAC，无 BLE 扫描或地址输入；
   - `AppKoinModule.kt` L38–42 & `UsbCdcGearLinkAdapter.kt` L29–72：从未调用 `usbManager.hasPermission()` / `requestPermission()`（真机 `openDevice` 必返 `null`）；L71 将 `SET_CONTROL_LINE_STATE` 发往 **CDC Data 接口 (`foundItf.id`)** 而非 **CDC Comm 接口 0**，且**漏发 `SET_LINE_CODING (115200 8N1)`**（CH343 卡 9600 波特率必乱码！）；
   - `BleGattGearLinkAdapter.kt` L71–76：`writeDescriptor(CCCD)` 未等 `onDescriptorWrite` 即 `resume(true)`，紧随的 `send()` 会被 Android GATT 队列静默丢弃；且 USB/BLE `send()` 均写死 `seq = 1`（须单调递增）。

3. **⛔ Android 14+ 点建房直接 `SecurityException` 闪退**
   - `MatchKeepAliveService.kt` L38 启动 `FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE`，但 `MainActivity.kt` **从未申请 `BLUETOOTH_CONNECT`/`BLUETOOTH_SCAN`/`POST_NOTIFICATIONS` 运行时权限**；Android 14 (API 34+) 点“一键创建战局”必抛 `SecurityException` 崩溃！

4. **⛔ 合规红线违禁词 + D1-A 拦截形同虚设**
   - `MatchLobbyScreen.kt` L136 公然打印违禁词 **`"🎮 仿真枪快捷操纵板 (Fake Blaster)"`**（违反 `SAFETY.md` / `GLOSSARY.md` 红线，须改“模拟发射器 / 红外发射器”）；
   - `MatchLobbyScreen.kt` L86–105 & L182–188：算出 `isBlocked` / `outdoorDisclaimerChecked` 却**从未禁用建房按钮**；`MainActivity.kt` L102 写死 `isOutdoor = false` 无室内/室外切换；`onJoinMatch` 完全绕过合规与 PIPL 双弹窗！

5. **⛔ 房主无法被 2 号机发现或加入**
   - `AndroidLanDiscovery` 在 `AppKoinModule.kt` 注册后从未在 `MainActivity.kt` 注入或调用；且房主建房后直接跳走、从不展示自己的 `holo://join?addr=...` URI/IP，2 号机在大厅无从发现也无从输入地址。

6. **⛔ `TacticalHudScreen.kt` 阵亡全屏实心红幕违背 Gate 4（同 `#127`）**
   - L63 满屏 `Color.Red.copy(alpha = haloAlpha)` 覆盖中央 `±15°` 且在波导/全彩模拟态超 20% 亮像素 → 改周边红晕框（单绿态仅绿字细框）保留中央通透。


---

## 三、终审逐行复验结论 — ✅ ALL PASS（可放行首日真机试玩）

> 复验基线：`main` 未动 (`b046409`) ｜ `board` (`93ca7ba`) ｜ `glasses` (`e018094`) ｜ `hardware` (`0806454`) ｜ `android` (`6738a85`)

### 1. 硬件复验 (`lead/hardware-blaster @ 0806454`) — ✅ PASS
- 全部 7 项阻断 Bug + `#127` 3 项 + `main.cpp` L27 命名空间修复已逐行核实：BLE Notify 与 RX 双端对齐裸帧 (`setMTU(185)` + `portMUX`)、纯 NimBLE v1.4.2 API、`CMD_MATCH_CFG` 联动 `BlasterController` 与 `reload()` 刷新遥测、Outbox `≥250 ms` 节流与真实 `cdcActive_`、受击 80 / 阵亡 300 / 复活 120 ms 蜂鸣 + `BUZZER_ACTIVE_LOW` 静音防上电长鸣、TX 发后 `flushRxBuffer()` + `+15 ms` 尾消隐、开机 MAC 自动区分默认 `playerId (1..31)`、`BREADBOARD_WIRING_GUIDE.md` 全部补齐且 `make test` 全绿零残留二进制。

### 2. 安卓复验 (`lead/android-app-map @ 6738a85`) — ✅ PASS
- 全部 6 项阻断 Bug 逐行核实通过，`android-app-debug.apk` (9.8 MB) 产出、0 GMS、0 `android.*` 渗入 `:core:*`：
  1. `MatchSessionRepository.kt`：删误判 OOB 改为 `arenaOobActive`（MVP-0 恒 `false`）、1 Hz 精确倒计时、自动下发 `ConfigureMatch`、硬件事件回 `Ack`、`handleInboundFrame` 完整跑通 LAN 收发（快照物理 0 残弹）；
  2. `UsbCdcGearLinkAdapter.kt` / `BleGattGearLinkAdapter.kt` / `BleGearScanner.kt`：USB 权限门禁 + 双接口 claim + 向 Comm 接口发 `SET_LINE_CODING (115200 8N1)` 与 VID 分控 DTR/RTS；BLE 按 `SERVICE_UUID` 真扫描 + 严格等 `onDescriptorWrite(CCCD)` 回调 + 裸帧匹配 ESP32-S3 + 递增 `seqCounter`；
  3. `MatchKeepAliveService.kt` / `MainActivity.kt`：API 34+ 检 `BLUETOOTH_CONNECT` 降级防 `SecurityException` 闪退，启动申请运行时权限；
  4. `MatchLobbyScreen.kt`：清除“仿真枪”违禁词、补室内/室外开关、D1-A `actionEnabled` 真正禁用建房与加房按钮、VPN 冲突黄条、建房与加房均强制级联封闭场地+PIPL 双弹窗；
  5. `MainActivity.kt`：接入 `AndroidLanDiscovery` 一键发现并注册 NSD + 展示可复制 `holo://join` URI；
  6. `TacticalHudScreen.kt`：淘汰满屏红幕改周边呼吸红框（`0.8 Hz`）/ 单绿波导 4 dp 细绿框，中央 `±15°` 洁净通透。

### 3. 非阻塞 MVP-0.5 顺手优化清单（不阻断当前 MVP-0 放行）
1. `MainActivity.kt` L241–244：USB 首次授权弹窗后目前需再点一次“USB-CDC”切入，MVP-0.5 补 `ACTION_USB_PERMISSION` `BroadcastReceiver` 实现授权即自动连；
2. `MatchSessionRepository.kt` L324–332 & L164：`AUDIT_BATCH` 建议按 `peerId -> CombatantId` 精准路由（3–8 人局防重复对账），客户端 `CLIENT_WIFI_REPORT` 传 `AndroidNetworkPreflightProbe` 实测频率（当前占位 `5800`）；
3. `ComplianceDialogs.kt` L23：声明文案“激光对抗装备”可顺手统一为“红外对战发射器”；
4. `MainActivity.kt` L228：启动即申请 `ACCESS_FINE_LOCATION` 在 MVP-0.5 接地图时宜移至 PIPL 单独同意弹窗之后触发。
