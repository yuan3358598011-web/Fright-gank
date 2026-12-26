# HoloSkirmish MVP-0 安卓与 KMP 架构蓝图（终版冻结 · `MVP0_ANDROID_BLUEPRINT.md`）

> 负责人：`android-lead` (`lead/android-app-map`) | 状态：开工前全组对齐终冻（严禁业务代码 / 严禁改 `main`）
> 对齐基线：`GLOSSARY.md` + `ADR-0001..0006` + `#50/#51/#52/#53/#55` 全员终审共识。

## 1. 仓库顶层与 KMP/Android 零撞文件模块拆分
- **顶层契约与许可边界（`ADR-0006`）**：根目录 `SAFETY.md`、`TRADEMARK.md`、`LICENSE-APACHE`、`LICENSE-CERN-OHL-S`、`specs/wire-v1/`（跨语言 Golden Fixtures）、`firmware/`、`hardware/`、`mobile/`。
- **只读骨架冻结（M0 Day-0 由 `android-lead` 独占生成，禁止工兵擅改）**：
  - `mobile/settings.gradle.kts`、`mobile/gradle/libs.versions.toml`、`mobile/build.gradle.kts`
  - `mobile/core/ports/**`（6 个纯 KMP `commonMain` 接口：`GearLinkPort`、`TacticalHudPort`、`MatchTransportPort`、`ArenaLocationPort`、`SpawnZonePort`、`MonotonicClock`）
  - `mobile/android-app/.../di/AppKoinModule.kt`（由 `android-lead` 合入时统一装配并过 Koin `verify()`）
- **5 名 `gemini-3-flash` 工兵硬隔离并行表（独立 worktree + 互斥目录，0 重叠文件）**：

| 工兵 | 独占路径（硬边界） | MVP-0 核心交付与演进预留 |
|---|---|---|
| `flash-protocol` | `mobile/core/protocol/**`, `specs/wire-v1/tests/**` | 40B `TacticalHudFrame`、≤64B `GearLinkFrame`+COBS、`mac32` 命名位、保留字节非 0 丢帧、Golden 单测（0 `android.*`） |
| `flash-domain` | `mobile/core/domain/**` | `Match`/`Combatant`/`Hit`/`Elimination`/`SpawnProtection(3s, SHOT_FIRED停)`/`RespawnPolicy`/`Outbox` 审计追平（0 `android/androidx`） |
| `flash-lan` | `mobile/core/data/**`, `mobile/android-app/.../lan/**` | `MatchHost` 127.0.0.1 环回、同 Wi-Fi NSD/UDP17500 一键进房、**客户端报 `WifiInfo.getFrequency()`**、`TRANSPORT_VPN` 预检、3.5s 静默重连/30s 续战 |
| `flash-gear` | `mobile/android-app/.../gear/**` | `GearLinkPort` 三适配：`UsbCdcGearLinkAdapter`(Day-1 推荐供电+通信) + `BleGattGearLinkAdapter`(独立 GATT 禁单例) + `FakeGearLinkAdapter` |
| `flash-hud-ui` | `mobile/android-app/.../hud/**`, `ui/**`, `service/**` | Tier-0 Compose `TacticalHud`（消费 40B 帧、`HitRig`+本机 OOB 直驱不冻屏、`HIDE_ALL` 0 视觉）、`SAFETY`+PIPL 弹窗、房主微亮常亮保活 |

- **MVP-0.5 无缝接缝**：`mobile/android-app/.../arena/**` 在 MVP-0 仅置 `MockSpawnZoneAdapter`（`RespawnPolicy=MVP0_AUTO_TIMER`）；MVP-0.5 落入 `GnssArenaAdapter` + `HoloBeaconRespawnAdapter` + 纯白 ENU 画布，**`:core:domain` / `:core:protocol` 0 改行**。

## 2. 终冻通信协议与双端边界（零增字节 / 零冲突）
- **40B `TacticalHudFrame` 终冻（`#51` + `#55`）**：
  - `0..1 magic(0x4853)`、`2 ver`、`3 frameType`、`4..5 seq`、`6 hpPct`（**`hp > 0 ⇒ max(1, round(hp*100/maxHp))`**）、
  - `7 flags`：`b0=DEAD`、`b1=OOB`、`b2=LOW_HP`、`b3=RULE_LOCKED`（**严禁含空仓，防 `HIDE_ALL` 泄密**）、`b4=TIER0_SIM`、`b5=GEAR_TAMPER`、`b6=LOW_AMMO_WARN`（`HIDE_ALL` 必强清 0）、`b7=OFFLINE_LOCAL`（`ADR-0004` 30s 断网态）、
  - `8 ammoPolicy`、`9..10 ammo`（`HIDE_ALL` 强置 `0xFFFF`）、`11 deathState`（`0=ALIVE, 1=DYING, 2=DEAD_OUTSIDE_SPAWN, 3=RESPAWN_COUNTING, 4=RESPAWN_PAUSED, 5=SPAWN_PROTECTED`）、`12..13 respawnS`、`14 oobDs`（`DEAD` 强置 0）、`15 opticsProfile`（`0=TIER0_PHONE_SIM, 1=TIER1_AUDIO_BRIM_ONLY, 2=TIER2_MONO_PRISM, 3=TIER2_WAVEGUIDE_GREEN, 4=TIER2_FULLCOLOR_2D`）、`16 bright`、`17 textId`、`18..35 reserved`（**全 `0x00`，任意非 0 丢帧**）、`36..39 CRC32`。
- **≤64B `GearLinkFrame`（BLE / USB-CDC 共享，`#52` + `#53` + `#55`）**：
  - **USB-CDC 按 VID 控流**（`usb-serial-for-android` 3.11+ MIT，COBS 定界，兼替易休眠充电宝由手机 C 口直供 MVP-0 板）：**`VID 0x303A`（S3 原生 USB）`DTR=1, RTS=0`；`VID 0x1A86`（CH343/CH9102）与 `0x10C4`（CP210x）`DTR=0, RTS=0`**；
  - 上行 `HIT`/`ELIM`/`RESPAWN_LOCAL`/`SHOT_FIRED` 携带 `eventSeq(u16)` + `hitRigUptimeMs(u32)` + 硬件 32 条环形缓冲补发 + 命名 `mac32(4B)`（MVP-0 `macMode=0` 置 0 不加解密，Tier-1 开 `macMode=1` 真 MAC，与 `reserved` 全 0 门禁解耦）；
  - 下行 `CFG` 含 `respawnPolicy(0=MVP0_AUTO_TIMER, 1=SPAWN_ZONE)` + `spawnProtectS(默3)`；
  - **Android 禁单 BLE 单例**：`GearLinkPort` 与 Tier-2 `TacticalHudPort` 各持独立 `BluetoothGatt` 会话；手机内 `GearLinkPort` + 本地 OOB 状态机直驱 `TacticalHudPort`（断网 30s HUD 0 冻屏）。

## 3. 频段体检、极简建房与 Android 暗雷护栏（对齐 `ADR-0002` 修订 + `#52`）
- **频段体检矩阵（由客户端上报 `WifiInfo.getFrequency()`，绕开房主 `@SystemApi SoftApInfo` 不可读）**：
  - `MVP-0 ≤2 人单板`（0 ESP-NOW）：允许 2.4 GHz 黄灯放行（护旧备用机）；
  - `Tier-1 ≥3 人 / ESP-NOW`：2.4 GHz **硬红灯拦截**；
  - 户外 5 GHz：**Ch 52–64（DFS）硬拦截**；**Ch 36–48 黄灯合规提示**引导切 ¥100 5.8G 便携路由（Ch 149–165 / 20 MHz）。
- **MVP-0 极简建房**：桌面同路由器默认 NSD/UDP `:17500` **一键进房（0 扫码、0 切网）**；户外热点走系统 Wi-Fi QR / 双码合一 QR（`WifiNetworkSpecifier` 严禁加 `NET_CAPABILITY_INTERNET`）。
- **Android 实战暗雷兜底**：`READY_CHECK` 预检 `TRANSPORT_VPN`（防 Clash/AdGuard 致 `bindSocket` 抛 `EPERM`）；`WIFI_MODE_FULL_LOW_LATENCY` 息屏失效 → 房主 `MatchHost` 采用「低亮度常亮防息屏 + API<34 `HIGH_PERF`」保活。
