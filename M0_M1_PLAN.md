# HoloSkirmish 安卓 App 与 KMP 核心 M0–M1 阶段计划 (`android-lead`)

> 分支：`lead/android-app-map` | 阶段：架构与接口冻结（严禁编写业务代码 / 严禁改动 `main`）
> 基线：中国无 GMS 原生 Android + **KMP/Koin（去 Hilt）** 预留 iOS + 5 GHz 局域网 + 局部 ENU 多边形 + 室内 ¥28 `HoloBeacon` 双因子 + 40B 极简 HUD + 敌方 0 残弹泄露。

## 1. 跨组冻结接口边界（对齐 `#10` / `#11` / `#12` / `#19`）
- **眼镜 40B 定长小端 `GlassesHudFrame`（已与 `@glasses-lead` 冻结）**：`0..1 magic(0x4853)`、`2 ver`、`3 frameType`、`4..5 seq`、`6 hpPct`、`7 flags(DEAD/OOB/LOW_HP/LOCK/TIER0/TAMPER/LOW_AMMO/INDOOR)`、`8 ammoPolicy`、`9..10 ammo`、`11 deathOverlayState`、`12..13 respawnS`、`14 oobDs`、`15 opticsProfile`、`16 brightnessTier`、`17 textId`、`18..35 reserved(0)`、`36..39 CRC32`。强约束：`HIDE_ALL` 强清 `LOW_AMMO` 且 `ammo=0xFFFF`（全链路 0 视觉提示）；`DEAD` 强置 `flags.OOB=0, oobDs=0`；物理零他人字段；**HUD/BLE 保留字节任意非 `0x00` 即丢帧**。
- **BLE 单 Hub（已与 `@hardware-lead` 对齐，`CI 15–30ms` / `MTU ≥185B` / 单帧 `≤64B+seq+CRC16`）**：
  - 上行 Notify：`HIT`（受击源/队/伤/区/残血）、`HB`（常态 `≤2Hz`，电量+tamper+锁枪+换弹/空仓态+`HIDE_ALL` 硬件侧锁 `0xFFFF`）、`RESPAWN`（`HoloBeacon` BLE+IR/NFC 复活与室内 OOB 禁区信标）、`TEST`（赛前 3m 白墙 18mA 漫反射自检回包）。
  - 下行 Write：`CFG`（salt/pid/tid/18或800mA/AmmoPolicy+容量/换弹参数/5或25lux）、`CTRL`（锁枪[OOB/TAMPER/MOCK]/`RESPAWN_GRANT` 解锁/红晕同步/触发 3m `TEST`；`DEAD` 由背心 `<10ms` 本地自锁+自亮红晕，App 同步不抢权）。

## 2. 模块拆分与 `flash` 工兵并行零冲突策略
- **契约先行铁律**：M0 首步由 `android-lead` 独占冻结 `settings.gradle.kts`、`libs.versions.toml`、5 个纯领域 Port（`GearLinkPort` / `GlassesHudPort` / `LanTransportPort` / `LocationSourcePort[预留UWB]` / `MonotonicClock`）与 Golden Wire Fixtures 为只读基线；`AppKoinModule` 装配入口由主责汇总，杜绝 Git 撞文件。
- **1 工兵 = 1 独立模块/互斥包目录（各建独立 worktree，CI 校验通过后顺序合入）**：

| 工兵 (`gemini-3-flash`) | 独占路径（硬边界） | 核心职责与禁止触碰项 |
|---|---|---|
| `flash-protocol` | `core/protocol/**`, `fixtures/wire-v1/**` | LAN/BLE/40B HUD 编解码、隐私裁剪、**保留字节非 0 丢帧**、Golden 测试；禁 `android.*` |
| `flash-domain` | `core/domain/**` | 权威状态机、ENU 围栏双圈防抖、双因子复活、单调时钟/Outbox；0 `android/androidx` |
| `flash-lan-data` | `core/data/**`, `android-app/.../lan/**` | `internal` Repo、127.0.0.1 环回星型 Server/Client、NSD+UDP17500、5GHz/室外Ch149–165强检与`bindSocket` |
| `flash-ble-hud` | `android-app/.../ble/**`, `android-app/.../hud/**` | 单 Hub GATT、1" QR 防串枪配对、Tier 0 40B 模拟器、Rokid 侧载 IPC 桥 |
| `flash-map-ui` | `android-app/.../map/**`, `ui/**`, `service/**` | ENU 纯白网格+官方底图壳、Compose UDF、合规与 **PIPL 位置单独同意+赛后清内存**、FGS 保活/Mock 拦截 |

- **协程与跨平台防坑门禁**：Koin 必过 `verify()` 单测（禁 `createdAtStart` 阻塞）；单事件单次原子 `update {}`；独立 `Job?` 先 cancel 再 launch、teardown 用 `NonCancellable`；建房/重连电平触发全量快照；`:core:*` `commonMain` 严禁 Android 依赖，保证未来 iOS 仅补 `iosMain` 5 Port + SwiftUI 薄壳。

## 3. M0–M1 阶段目标
### M0：契约冻结 + 纯软件闭环仿真（无枪/无眼镜零阻塞）
1. **协议与隐私闭环**：冻结 Wire v1 Golden Fixtures（LAN / BLE / 40B HUD），自动化白名单测试验证广播零 `ammoRemaining`、HUD 零他人字段、`HIDE_ALL` 零残弹/低弹提示、**HUD/BLE 保留字节非 0 即丢帧**。
2. **领域与围栏验证**：纯 JVM 跑通 `LOBBY→READY_CHECK→COUNTDOWN→RUNNING→POST_GAME`、ENU 多边形双圈迟滞（弃 `acc>15m`/`>9m/s`、出界 `>max(3m,0.5*acc)` 持续 2.5s 告警、10s 锁枪、`DEAD` 豁免）、双因子复活与 Outbox 原子对账。
3. **局域网与 Tier 0 联调**：6–8 机 5GHz 星型环回压测（2.4GHz 红灯禁开局、**室外局强检 5GHz 仅允 Ch149–165，5150–5350MHz 仅限室内**、`TCP_NODELAY`、256 帧有界写队列、`SO_TIMEOUT=100ms`）；`FakeGearLinkPort` + Tier 0 40B 模拟器 + 纯白 ENU 网格跑通整局、场地合规弹窗及 **PIPL 位置单独同意+仅局域网内存赛后清零**。

### M1：真机硬件联调 + Gate 1/3 压力验收（对接 2S 样机 + RV101 + ¥28 信标）
1. **单 Hub 实机联调**：实测背心 Hub BLE（`CI 15–30ms`、`MTU≥185B`）、1" QR 扫码配对、赛前 3m 白墙 18mA `TEST` 自检、`<10ms` 阵亡本地自锁同步、`≤2s` `GEAR_TAMPER` 拔线锁枪、磁吸换弹/空仓上报。
2. **眼镜与地图实测**：Rokid RV101 侧载 40B HUD 实机验证；官方高德/天地图底图 + 无网纯白网格无缝切换（零瓦片抓包/重分发、零 GCJ-02 逆向）；室外 `≥8m` 圈+IR 兜底、室内 BLE+IR/NFC 双因子实测。
3. **国产 ROM 锁屏保活**：FGS（`connectedDevice|location|mediaPlayback`，局间不停）+ 仅 `RUNNING` 持 60min `PARTIAL_WAKE_LOCK` + `WIFI_MODE_FULL_LOW_LATENCY` + HyperOS/ColorOS/OriginOS/HarmonyOS 战前白名单体检卡。

## 4. 联调验收标准（硬门禁）
- **静态与隐私合规（M0 CI）**：0 `com.google.android.gms.*`、`:core:domain` 0 `android.*`/`androidx.*`；Golden 跨语言 100% 匹配且**保留字节非 0 丢帧 100%**；Koin `verify()` 全绿；《合法封闭场地须知》与 **PIPL 位置单独同意**覆盖 100%，`POST_GAME`/退房内存定位缓存清零且 0 落盘/0 外传。
- **时延与射频（Gate 1）**：36 节点环境常态 BLE `≤2Hz`，受击→手机→HUD P95 **`<150 ms`**；2.4 GHz 与**室外非 Ch149–165（5150–5350MHz）**体检拦截率 100%；3.5s 判掉线且重连对账 0 丢状态。
- **反作弊与稳定性（Gate 3）**：`Location.isMock()` 拦截锁枪 **100%**；室内隔墙单 RSSI 蹭复活 **0%**；`DEAD` 返程误锁枪 **0%**；国产机锁屏 **60 min 0 杀进程 / 0 切蜂窝断联**。

## 5. 风险与硬退路
| 风险 | 触发判据 | 硬退路（不阻断开局） |
|---|---|---|
| 手机 5GHz 热点限连/掉速 | >5 机丢包或 ROM 强回落 2.4GHz | 切 ¥100 便携 5GHz 路由（复用 `TRANSPORT_WIFI+bindSocket`，零代码改动） |
| 官方离线底图加载失效 | 场地无网或 SDK 授权异常 | 1 秒自动切纯白 ENU 米制网格底板（围栏/复活算法 100% 独立于底图） |
| RV101 链路受阻或 BLE 抖动 | 侧载断链或部分机 BLE 丢包 | 眼镜退 Tier 0 手机 HUD + 头盔 ¥3 眉檐红晕；BLE 靠 `seq` 幂等重传+指数退避重连 |
| 树荫 GNSS 漂移 / 室内穿墙 | 精度持续 `>15m` 或跨墙单收 RSSI | 室外靠 ¥28 `HoloBeacon` 1.5–2m IR 兜底；室内严禁放宽单 RSSI，缺 IR/NFC 仅裁判端核销 |
