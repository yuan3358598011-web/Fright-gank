# HoloSkirmish MVP-0 安卓与 KMP 架构蓝图及反向审查 (`MVP0_ANDROID_BLUEPRINT.md`)

> 负责人：`android-lead` (`lead/android-app-map`) | 状态：开工前颗粒度对齐（严禁业务代码 / 严禁改 `main`）
> 全量对齐：`GLOSSARY.md`（12 领域词）+ `ADR-0001..0006` + `RESUME_CARD.md`（MVP-0 `<¥80` 单人单板 ESP32-S3 → MVP-0.5 地图围栏 → Tier-1/2/3 零推倒演进）。

## 1. 仓库顶层与 KMP/Android 零撞文件模块拆分
- **顶层契约与许可边界（对齐 `ADR-0006`）**：
  - 根目录：`SAFETY.md`、`LICENSE-APACHE`（软件）、`LICENSE-CERN-OHL-S`（硬件）、`specs/wire-v1/`（跨语言 Golden Fixtures：28-bit `HoloTag` / ≤64B `GearLink` / 40B `TacticalHud` / LAN）、`firmware/`（硬件组）、`hardware/`（Tier-1 结构）、`mobile/`（本组 KMP+Android）。
- **只读骨架冻结（M0 Day-0 由 `android-lead` 独占生成，禁止工兵擅改）**：
  - `mobile/settings.gradle.kts`、`mobile/gradle/libs.versions.toml`、`mobile/build.gradle.kts`
  - `mobile/core/ports/**`（6 个纯 KMP `commonMain` 接口：`GearLinkPort`、`TacticalHudPort`、`MatchTransportPort`、`ArenaLocationPort`、`SpawnZonePort`、`MonotonicClock`）
  - `mobile/android-app/.../di/AppKoinModule.kt`（由 `android-lead` 合入时统一装配并跑 Koin `verify()`）
- **5 名 `gemini-3-flash` 工兵硬隔离并行表（1 工兵 = 独立 worktree + 互斥目录，0 重叠文件）**：

| 工兵 | 独占路径（硬边界） | MVP-0 核心交付与演进预留 |
|---|---|---|
| `flash-protocol` | `mobile/core/protocol/**`, `specs/wire-v1/tests/**` | 40B `TacticalHudFrame`、≤64B `GearLinkFrame`+COBS、LAN 帧、隐私裁剪、保留字节非 0 丢帧、Golden 单测（0 `android.*`） |
| `flash-domain` | `mobile/core/domain/**` | `Match`/`Combatant`/`Hit`/`Elimination`/`SpawnProtection(3s)`/`SelfAmmoHudPolicy`/`RespawnPolicy`/`Outbox` 审计追平（0 `android/androidx`） |
| `flash-lan` | `mobile/core/data/**`, `mobile/android-app/.../lan/**` | `MatchHost` 127.0.0.1 统一环回、TCP `TCP_NODELAY`、同 Wi-Fi NSD/UDP17500 一键进房+QR、`TRANSPORT_VPN` 预检、3.5s 静默重连/30s 续战 |
| `flash-gear` | `mobile/android-app/.../gear/**` | `GearLinkPort` 三适配：`BleGattGearLinkAdapter` + `UsbCdcGearLinkAdapter` + `FakeGearLinkAdapter`（按键 2s/NFC/QR 绑定） |
| `flash-hud-ui` | `mobile/android-app/.../hud/**`, `ui/**`, `service/**` | Tier-0 Compose `TacticalHud`（血条/可控残弹/红幕/倒计时/保护态）、`HIDE_ALL` 0 视觉、`SAFETY`+PIPL 弹窗、房主保活 FGS |

- **MVP-0.5 无缝接缝**：`mobile/android-app/.../arena/**` 在 MVP-0 仅置 `MockSpawnZoneAdapter`（`RespawnPolicy=MVP0_AUTO_TIMER`）；MVP-0.5 派单新增 `GnssArenaAdapter` + `HoloBeaconRespawnAdapter` + 纯白 ENU 画布，**`:core:domain` 与 `:core:protocol` 0 改行**。

## 2. MVP-0 手机↔面包板通信最小闭环与极简建房
- **为什么必须同时做 `BLE + USB-CDC + Fake` 三通道（共享同一 `GearLinkPort` 与 ≤64B 二进制帧）**：
  1. `FakeGearLinkAdapter`（App 内置注入 `Hit/Reload/Tamper`）：¥0 硬件跑通全栈与 CI；
  2. `UsbCdcGearLinkAdapter`（`usb-serial-for-android` 3.11+ **MIT 许可**兼容 Apache-2.0；COBS 帧定界；显式注册 Espressif `VID 0x303A` + `CH343/CH9102` `VID 0x1A86`；**必拉高 `DTR=true` 且防 `RTS` 复位锁死**）：Day-1 手机一根 USB-C 线直连供电、10 秒隔离 IR 接线故障与 Android BLE `status=133`；
  3. `BleGattGearLinkAdapter`（单板联调通过后一键切无线，复用同一编解码）。
- **MVP-0 极简建房（拒绝强逼开热点）**：
  - **路径 A（桌面/同路由器 Wi-Fi，MVP-0 默认）**：`MatchHost` 监听 TCP `:17501` + NSD/UDP `:17500` 定向广播；2 号机进 App **一键点击发现的 Match 秒进（0 扫码、0 切网）**，附 `holo://join` QR / 手输 IP 兜底。
  - **路径 B（无现成 Wi-Fi / 户外）**：系统 Wi-Fi QR 或双码合一 QR；调用 `WifiNetworkSpecifier` 时**严禁添加 `NET_CAPABILITY_INTERNET`**（否则 Android 必直接回调 `onUnavailable`），配对完成后绑定 `network.bindSocket()`。

## 3. 反向挑刺与必须开工前修补的 4 处硬伤
1. **⚡反驳 `ADR-0002`（MVP-0 2.4 GHz 例外）**：Tier-1（6–8 人 + ESP-NOW）必须硬拦 2.4 GHz；但 **MVP-0 仅 2 人单板（0 ESP-NOW、仅 2 路 BLE）且目标使用旧备用安卓机**，硬拦 2.4 GHz 会直接卡死无 5 GHz 热点或仅 2.4G 家庭路由的新手。→ **要求 `ADR-0002` 增补**：MVP-0 单板 `≤2` 人联调模式允许 2.4 GHz（黄灯提示不阻断），`≥3` 人或启用 ESP-NOW 立即硬红灯。
2. **⚡补齐 `GLOSSARY.md` vs 冻结协议的 3 处缺口（零字节膨胀）**：
   - `SpawnProtection`（3s 无敌、开火即终止）与 `SpawnZone` 离圈暂停倒计时未进 40B `TacticalHudFrame` → 扩展 `byte[11] deathState` 枚举为 `0=NONE, 1=DYING, 2=DEAD_RETURN, 3=RESPAWN_COUNTDOWN, 4=RESPAWN_PAUSED, 5=SPAWN_PROTECT`（偏移不变！）；
   - BLE `CFG` 增 `respawnPolicy(1B: 0=MVP0_AUTO_TIMER, 1=SPAWN_ZONE)` + `spawnProtectS(1B, 默3)`，确保 MVP-0 无地图也能跑通完整状态机且零废弃代码；
   - BLE `HIT`/`ELIM`/`RESPAWN_LOCAL` 强制携带 `hitRigUptimeMs(u32)` + `seq(u16)`，配合 `MonotonicClock` 偏移供 `ADR-0004` 离线复网审计（禁墙钟）。
3. **⛔揪出 2 个 Android 实战必踩暗雷**：
   - **国内 VPN 拦截 `bindSocket`（Google Issue #569667436）**：玩家常驻 Clash/v2rayNG/AdGuard（非 bypass `VpnService`）会导致 `network.bindSocket()` 抛 `EPERM` 无法连 `MatchHost` → `READY_CHECK` 必加 `TRANSPORT_VPN` 实时告警引导暂停或分流放行；
   - **`WIFI_MODE_FULL_LOW_LATENCY` 息屏即失效**（Android 官方 `WifiManager` 规范）：`MatchHost` 不可指望息屏持 `LOW_LATENCY`，须改「房主低亮度防息屏/裁判机模式 + API<34 `HIGH_PERF`」保活。
4. **⛔`CONTRACTS.md` 文本冲突未清零**：当前 `CONTRACTS.md` L7（2S 震动）、L22（Rokid 路径 B）、L27（户外硬拦 Ch36–64）分别与 `ADR-0005`/`0003`/`0002` 冲突，开工前必须统一刷至 `v3.1`，绝不能给 `flash` 工兵喂互相打架的基线。
