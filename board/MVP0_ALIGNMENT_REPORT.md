# HoloSkirmish MVP-0 开工前跨组颗粒度对齐与反向挑刺终审报告

> **联署起草**：`compliance-lead` & `field-critic` | **全员签认**：`hardware-lead`(#59) · `android-lead`(#58) · `glasses-lead`(#57) · `cad3d-lead`(#60)
> **分支约束**：全程零业务源码、零改 `main`；详尽依据见各组 worktree 文档（`protocol_qa/ADR_COMPLIANCE_AUDIT.md`、`hardware/MVP0_BREADBOARD_SPEC.md`、`android/MVP0_ANDROID_BLUEPRINT.md`、`glasses/OPTICS_HUD_INTERFACE_REVIEW.md`、`cad3d/CAD_MVP0_TIER1_ALIGNMENT.md`）。

---

## 一、全员达成的核心工程共识（已逐项核验消歧）

### 1. Tier-0 MVP-0（`<¥80` 零焊接面包板）首日防翻车硬定型
- **真实 BOM 与物理接线**：2 人 2 套淘宝实付 **`≈¥77`**（2× **已焊排针版** ESP32-S3 + 400 孔面包板 + 母对公杜邦线 + `TSAL6100` + `TSOP4856` + `S8050` + 电阻/电容/微动/有源蜂鸣器/红 LED；插电前必核对 `TSOP4856` 凸面左起 **`1=OUT, 2=GND, 3=VS`** 防反插烧毁）。
  - 纠偏：主流 44-pin ESP32-S3 宽 `25.4 mm` 占满 400 孔板 10 列 → 改**母对公线引出 GPIO 4–9**；
  - 纠偏：淘宝 `HW-517/XY-MOS`（PC817 光耦限 `≤20 kHz`）与 `IRF520`（3.3V 难导通）无法驱动 56 kHz → 锁定 **直插 `S8050` + `470 nF` AC 耦合 `<1 ms` 硬件断光**。
- **首日必避 4 雷（`field-critic` #55）**：
  1. **供电**：改由**安卓手机 USB-C OTG 直供电**（或显式开启充电宝小电流模式，杜绝 `<80 mA` 45 秒自动断电）；
  2. **验发**：用**板 2 蜂鸣器响声 / 可见红 LED**验证发射（手机主摄 IR-cut 滤镜常看不到 22 mA 940 nm）；
  3. **固定**：面包板+9 根散线+6×6 微动**胶带/扎带绑在硬纸板底托上成一体**（防按飞松脱）；
  4. **室内防跳弹**：室内锁定 **`150 Ω`（~22 mA）+ 7 cm 哑黑纸遮光筒**（`22 Ω` 150 mA 仅限走廊/室外），固件强制 **TX 期间 RX 消隐 + 丢弃 `SrcID == SelfID`**。

### 2. 安卓 / KMP 模块隔离与联调闭环
- **零撞文件骨架**：`android-lead` 独占冻结 Gradle + **6 个纯 `commonMain` Ports** + `AppKoinModule`；5 名 `flash` 工兵按独立目录硬隔离并行开发；`MVP-0.5` 地图围栏仅替换 `ArenaLocationPort`/`SpawnZonePort`，核心域 0 改行。
- **三通道 `GearLinkPort` + 极简建房**：同时支持 `BLE` / `USB-CDC (COBS)` / `Fake`；**USB-CDC 必须按 VID 分控 DTR**（Espressif 原生 `0x303A` → `DTR=1, RTS=0`；`CH343/CH9102` → `DTR=0, RTS=0` 防进 Bootloader）。默认同 Wi-Fi NSD/UDP `:17500` 一键进房（0 扫码）。
- **Android 实战暗雷修补**：`READY_CHECK` 必检 **`TRANSPORT_VPN`**（防代理导致 `bindSocket` 抛 `EPERM`）；`MatchHost` 改**低亮度防息屏**（因 `WIFI_MODE_FULL_LOW_LATENCY` 息屏即失效）；禁用单 BLE 连接单例；`HitRig` 本地链直驱 `TacticalHudState`（支撑 `ADR-0004` 30 s 断网不冻屏）。

### 3. 跨端冻结脊柱协议（MVP-0 → Tier-2 零重写）
- **40B `TacticalHudFrame` 终冻位**（小端，18–35B 全 0，**非 0 即丢帧**，36–39B `CRC32`）：
  - `B6 hpPct`：`hp > 0` 时强制 `≥1`（防 1 血显示空条）；
  - `B7 flags`：`b0=DEAD`, `b1=OOB`, `b2=LOW_HP(≤1Hz)`, **`b3=RULE_LOCKED`（严禁含空仓，防 `HIDE_ALL` 泄密）**, `b4=TIER0_SIM`, `b5=GEAR_TAMPER`, **`b6=LOW_AMMO`（仅 policy=2 有效，`HIDE_ALL` 强制 0）**, **`b7=OFFLINE_LOCAL`**；
  - `B11 deathState`：`0=ALIVE`, `1=DYING`, `2=DEAD_OUTSIDE_SPAWN`, `3=RESPAWN_COUNTING`, `4=RESPAWN_PAUSED`, **`5=SPAWN_PROTECTED`**（复用 `B12..13` 剩秒）；
  - `B15 opticsProfile`：`0=PhoneSim`, `1=Tier1AudioBrim`, `2=Tier2MonoPrism`, `3=Tier2WaveguideGreen`, `4=Tier2Color2D`。
- **`ADR-0004` 防“口头审计”硬护栏**：
  - `Blaster -> HitRig` 自 MVP-0 即显式冻结 **`SHOT_FIRED`** 事件（扣扳机立即终止 3 s `SpawnProtection`，防 Tier-1 拆板裂脑）；
  - `HitRig` 硬件维护单调 **`eventSeq(u16)` + 32 条环形缓冲 + `hitRigUptimeMs(u32)` + 显式 `mac32(4B)`**（MVP-0 填 `0x00000000` 占位，Tier-1 启用防改包丢 Outbox）；
  - `HoloBeacon` 离线双因子复活升级为 **`BLE + IR 10 s 滚动校验` + `respawnTs - elimTs ≥ countdownS`**（堵死 4-bit `MatchSalt` 录制重放漏洞）；
  - `CFG` 补 `respawnPolicy (0=MVP0_AUTO_TIMER / 1=SPAWN_ZONE)`、`spawnProtectS`、`uptimeMs`；`BIND_GEAR` 兼容单板/三板原子配对；MVP-0 抽离 `RedHaloDriver`。

### 4. Tier-1 / Tier-2 机电与合规红线收口（防早期走死）
- **发射器尺寸修正**：原 `SPEAR-520` 仅 LOP ~210 mm 不兼容穿甲 LOP `280–310 mm`；升级为 **`SPEAR-570`**（基础 `570 mm` / LOP `285 mm`，加 `+30 mm` 尾垫**最长恰 `600 mm` / LOP `315 mm`**，严守 `COMPLIANCE_BOUNDARY_v3` `≤600 mm` 红线；光机上置、喇叭前移距耳 `≥32 cm`、`0/+10/+20 mm` 快拆托腮配 `49–57 mm` 高镜桥）。
- **电磁铁与头盔安全硬修**：
  - `JF-0826B`（12V/2A=24W，铁框对角 `36.1 mm > Ø34 mm`，长 `57 mm`）改后舱**竖置非轴向矩形仓 `38×30×64 mm`** + **`2 mm` 铝 U 架直锁碳纤方管 + `≥2.5 mm` 气隙**（禁铝贴 PETG 导热）；必须串联 **纯硬件 `≤60 ms` 单稳态限脉或 `70°C KSD9700` 机械热断 + `SS34` 续流管 + `5 A` 主保险丝**（防 MOS 短路熔壳）；
  - 头盔后脑盒由 `45×30×14` 扩至 **`72×44×23 mm`（整盔增重 `≤135 g`）**，选用 **CMIIT 认证贴片 `ESP32-C3-MINI-1`**（禁无核准 SuperMini）；**严禁市售跳线型 `TP5000`**（默认 4.2V/1A 需焊切 3.6V，违零焊且头盔过充极危），改嘉立创 SMT **焊死 3.6V / `≤300 mA` `CN3058E` + 3.65V 专用铁锂保护 IC + `3.3 V` 升降压**；
  - 轻胸挂 `HoloPod` 压薄至 `≤48×38×16 mm` 双模背夹，禁胸前中置手机；枪内主控载板 `≤85×45×22 mm`。

---

## 二、待人类发起人确认的 4 项 ADR 修订与真分歧

| 编号 | 关联 ADR | 全组建议 / 真分歧焦点 | 需人类拍板选项 |
| :--- | :--- | :--- | :--- |
| **D1** | `ADR-0002`（无线频段） | **共识**：① MVP-0 `≤2` 人无 ESP-NOW 允 2.4G 黄灯（`≥3` 人硬拦）；② AOSP `SoftApInfo` 系 `@SystemApi` 房主读不到自身信道，改由**首连客户端回报 `WifiInfo.getFrequency()`**；③ 户外 **Ch 52–64（DFS 雷达段）一律硬拦**。<br>**真分歧**：依《工信部无〔2021〕129号》，`5150–5350 MHz` 仅限室内（不含车内）。 | **A（建议修订 `ADR-0002`）**：户外硬拦 2.4G + DFS Ch 52–64；仅 **Ch 36–48** 允许 `≤30 m` 试玩黄灯+显式免责弹窗（`>30 m`/组织局明文必用 ¥100 5.8G 路由锁 Ch 149–165）。<br>**B（严守 129 号文）**：户外一律硬拦整个 `5150–5350 MHz`（含 Ch 36–48）。 |
| **D2** | `ADR-0003`（光学路线） | **6 组一致推翻原 ADR-0003 两处物理死路**：① 护目镜内框装红晕距眼仅 12–18 mm 无遮光余量且拖线毁水洗 → 必破 Gate 4；② 曲面 FAST 下拉面罩（距眼 35–60 mm、晃 ±5–10 mm）与头盔 ARC 支臂均无法稳定波导/棱镜 `±3 mm` Eyebox。 | **批准修订 `ADR-0003`**：Tier-1 护目镜守 **100% 无源防雾单层镜**，红晕锁死在 **头盔 `28 mm` 眉檐（无盔夏季局可配鸭舌帽檐夹扣）**并保留 `18.5×22` 镜腿槽；Tier-2 删下拉面罩贴光机与盔挂支臂，锁定 **无弹丸单层波导+快拆防风片** 或 **护目镜上框刚性卡座 `0.39"` 单眼棱镜（配后束带随脸同动）**。 |
| **D3** | `ADR-0005`（Tier-1 机电安全） | **6 组一致补强**：消除 `TP5000` 4.2V 误充、24W 电磁铁 MOS 短路熔壳、14500 装不下与 `SPEAR-520` LOP 不足四大硬件硬伤。 | **批准修订 `ADR-0005`**：写入 `SPEAR-570 (≤600 mm)`、`38×30×64 mm` 竖仓+硬件限脉/热断+铝 U 架气隙、`72×44×23 mm / ≤135 g` CMIIT 铁锂头盔（`CN3058E` 焊死 3.6V+升降压）。 |
| **D4** | `ADR-0006` & 基线同步 | **`CERN-OHL-S v2 §2.3` 禁在许可证正文加附加限制**；且当前 `CONTRACTS.md`、`MVP0_GROWTH_SPINE.md` 与 `ADR-0002/0003/0005` 存在多处文字冲突，`GLOSSARY.md` 缺 7 个核心词条。 | **批准开工前基线清洗**：① Apache-2.0 / CERN-OHL-S v2 保持原版，仿枪禁令移入 **`TRADEMARK.md + CONTRIBUTING.md + SAFETY.md`**；② 授权 `coordinator` 刷齐 `CONTRACTS v3.1`、`MVP0_GROWTH_SPINE`（清 OTG/260mm 残留）及 `GLOSSARY`（补 `SelfAmmoHudPolicy`、`OutOfBounds/OobGrace`、`GearTamper`、`HoloTagFrame/MatchSalt`、`EmitterPowerTier`、`AuditEvent/Outbox`、`DeathOverlay/RedHalo`）后再派发 MVP-0 编码工兵。 |

---

## 三、MVP-0 准入放行结论
- **安全与合规裁定**：**`PASS（待 D1–D4 拍板与基线清洗后即刻启动 MVP-0 Day-0 骨架冻结）`**。
- **零浪费路径**：D2/D3 不阻塞 MVP-0 面包板编码；人类确认 D1/D4 后，硬件与安卓即可同步起跑 `<¥80` 2 人双板最小闭环。
