# MVP-0 铁面合规与协议安全审计报告 (`mvp0-compliance-auditor`)

## 1. 静态静检与隔离合规 (PASS)
- **GMS 扫描**：源码 0 命中 `com.google.android.gms`、`firebase`、`play-services`、`GoogleApi`、`SoftApInfo`。
- **KMP 隔离**：`/home/antigravity/worktrees/android/mobile/core/{ports,protocol,domain,data}/src/commonMain` 0 命中 `import android.` / `import androidx.`。
- **Git 分支合规**：`board` main 分支（`b0464097`）未被污染，各 worktree 处于对应 lead 分支（android: `c4cd40e`, glasses: `e018094`, hardware: `93e518b`, board: `e681b8e`, protocol_qa: `370e149`）。硬件 worktree 存在本地开发修补未提交。

## 2. 无线频段、PIPL 与弹窗真接线 (PASS)
- **D1-A 真拦截**：`NetworkPreflightEvaluator.kt` 对户外 Ch 52–64 (`5250..5350`) 与 ≥3 人 2.4GHz 执行 `BLOCK_OUTDOOR_DFS_CH52_64` / `BLOCK_24G_MULTIPLAYER` 硬阻断；室内 5150–5350 未被误拦；户外 Ch 36–48 触发 `WARN_OUTDOOR_CH36_48_DISCLAIMER` 配合 `MatchLobbyScreen` 勾选框放行；`TRANSPORT_VPN` 触发 `WARN_VPN_CONFLICT`。
- **PIPL 与合法须知**：`ClosedVenueComplianceDialog` 与 `PiplLocationPrivacyDialog` 在 `MatchLobbyScreen` 点击“一键创建战局”时真正级联触发；对局结束/退出即刻清零内存定位，0 云端外传。
- **Mock 定位拦截**：`ArenaGeometryEngine.kt` 检测 `isMock == true` 触发 `MOCK_LOCATION` 锁枪。

## 3. 残弹隐私与防作弊协议安全 (PASS)
- **残弹隐私**：`MatchLanCodec` / `MatchHostStateMachine` / `TacticalHudCodec` 确认 LAN 广播与公开快照物理无他人残弹字段；`SelfAmmoHudPolicy = HIDE_ALL` 在四层实现 `ammo = 0xFFFF`, `b6 = 0`, `b3 = 0`（`RULE_LOCKED` 绝不含空仓），UI 渲染 0 残弹泄漏。
- **防作弊硬护栏**：`eventSeq` 单调递增；`macMode == 0 => mac32 == 0` 强制校验；非零保留字节 (`[18..35]`, `GearLink rsv0`, `flags & 0xFE`) 严格丢帧；`SHOT_FIRED` 立即撤销 3s `SpawnProtection`。

## 4. 光学与电气安全红线 (PASS)
- **光学无频闪**：`TacticalHudScreen.kt` 与 `RedHaloDriver` 动画周期 0 频闪（常亮或 ≤1.0 Hz 正弦呼吸），存活态中央 `±15°`（40%×40%）通透。
- **电气安全**：`esp32s3_hal.cpp` BLE UUID 与 `BleGattGearLinkAdapter.kt` 逐字符一致；双端走原始裸帧（无 COBS 在层内混淆）；USB-CDC 按 VID 分控 DTR（`0x303A=1` / CH343=0）。

## 5. 独立黄金向量交叉验证 (PASS)
- Python 独立复算脚本实测验证 `/home/antigravity/worktrees/glasses/specs/TACTICAL_HUD_40B_GOLDEN.json`（16 valid + 20 invalid，含非 CRC 异常带合法 CRC）与 `/home/antigravity/worktrees/hardware/firmware/mvp0/protocol/golden_vectors.json`（HoloTag×3 + GearLink×11），100% 字节级匹配。

## 6. 审计结论
- **BLOCKER**: 0
- **WARNING**: 0
- **STATUS**: PASS (Fully Compliant with MVP-0 Iron Rules)
