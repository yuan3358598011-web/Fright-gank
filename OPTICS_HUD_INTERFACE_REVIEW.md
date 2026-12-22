# `glasses-lead` 光学路线与 MVP-0→Tier-2 演进接口审查（对标 `ADR-0003` / `GLOSSARY` / `CONTRACTS v3.0`）

> 分支：`lead/smart-glasses-hud` | 严禁写业务代码，仅冻结光学与协议演进护栏。

## 1. 事实勘误（补齐 `PHYSICAL_EYEWEAR_REALITY.md` 与 `PHYSICAL_FACT_AUDIT.md` 遗漏）
- **Rokid Glasses 官方规格**（`global.rokid.com` / `au.rokid.com`）：49 g、TR90+钛铰链、**铰链宽 146.3 mm**（非 ~142 mm，已超过 ESS Profile NVG 140–145 mm 内腔）、腿长 155.5 mm、**IPX4 防泼溅**（原文误写无 IP）、1500 nits / 30° FOV。
- **Even Realities G1 已停产**（由 G2 接替），Tier-2 兼容清单应标 `Rokid RV101 / Even G2`。
- **ESS Crossbow Suppressor**：2.4 mm PC 单层防雾镜片（ANSI Z87.1 / MIL-PRF-32432A）、**超薄 Z-Bend 镜腿 1.6–4.5 mm**（专为 FAST 盔+耳罩零夹痛设计）、铰链宽 139.5 mm / 总宽 150 mm。

## 2. 对 `ADR-0003` 与 `GLOSSARY.md` 的两项硬反驳（同意彻底毙掉 OTG 双层套娃，但反对两项错误替代！）
1. **⛔ 反对 Tier-1「护目镜内框集成 ¥3 阵亡红晕」**（与 `CONTRACTS §3/§5` 冲突）：
   - **供电/走线死穴**：护目镜装灯要么从头盔拉一根悬在眼前的线（擦汗摘镜必扯断），要么给 ¥50 护目镜塞电池+MCU+充电口，直接毁掉轻量、可水洗与 ¥3 成本。
   - **光学眩光死穴**：单层护目镜内表面距角膜仅 12–18 mm，容不下 `2 mm` 磨砂罩 + `6 mm` 防直射唇边，红光打在曲面 PC 内壁形成内反射眩光，直接击穿 Gate 4（中央 `±15°` 通透、室内 `≤5 lux`）。
   - **硬解**：Tier-1 护目镜坚持 **100% 无源可水洗单层开孔防雾战术镜**（ESS Crossbow Suppressor 构型）；¥3 630nm 红晕**锁死在无线 LiFePO4 头盔可拆 `28 mm` 眉檐内沿**（`80×8×6 mm` + `2 mm` 乳白罩 + `6 mm` 唇边；无盔玩法配鸭舌帽檐卡扣），由头盔 `ESP32-C3` 本地 `<10 ms` 驱动。
2. **⛔ 反对 Tier-2「FAST 下拉面罩（Visor）贴合光机」**：
   - **物理不可行**：FAST 下拉 PC 面罩（Ops-Core/FMA）厚 `2–6 mm`、大曲率、距眼 `35–60 mm`、跑动铰链晃动 `±3–8 mm`；衍射波导要求**平面基底 + 10–20 mm 出瞳距 + ±3 mm 垂直 Eyebox**，无法贴合；若把曲面 PC 当反射组合镜，前后表面双反射必生严重重影与像散，跑动立即丢图。
   - **硬解**：删除「下拉面罩贴光机」，Tier-2 锁定两条可物理落地分支：
     - **T2-A（无弹丸单层波导战术化）**：HoloSkirmish 为 **0 发射物纯 940nm IR**，无需防 BB 全封风镜！轻量化平面波导（Rokid RV101 49g/IPX4 + 磁吸战术防风/遮阳前片 + 橡胶防滑头带去书生气）可直接单层裸戴；
     - **T2-B（低成本 DIY 外挂单眼微型棱镜）**：**严禁挂在 FAST 头盔 ARC 导轨支臂上**（跑动头盔相对颅骨移位 `±5–10 mm` 必丢 `±3 mm` Eyebox！）；必须以轻量化刚性卡扣**直夹单层战术护目镜上框（如 ESS Crossbow + 弹性后束带）随脸部同动**（固定 15–20 mm 出瞳距，中央 `±15°` 物理留白）。

## 3. 40B `GlassesHudFrame` 与 `MVP-0 → Tier-2` 演进接口最终冻结（对标 #50–#55，不破 18–35B 全零铁律）
1. **⛔ 堵死 `HIDE_ALL` 视觉泄密漏洞**：`flags.b3 (RULE_LOCKED)` **严禁包含空仓锁枪**（仅限 `DEAD`/`OOB`/`GEAR_TAMPER`/`MATCH_PAUSED`）；`flags.b6 (LOW_AMMO)` 仅 `policy==2` 允许置 1，`HIDE_ALL(0)`/`SHOW_COUNT(1)` 强制为 0（写入 Golden 测试）。
2. **⊕ 最终位段冻结（零新增字节）**：
   - `hpPct (B6)`：`hp > 0` 强制 `max(1, round(hp*100/maxHp))`，`0 <=> DEAD`；
   - `flags (B7)`：`b0=DEAD, b1=OOB(DEAD强制0), b2=LOW_HP(≤1Hz), b3=RULE_LOCKED(禁空仓), b4=TIER0_SIM, b5=GEAR_TAMPER, b6=LOW_AMMO(非policy=2强制0), b7=OFFLINE_LOCAL(ADR-0004)`；
   - `deathState (B11)`：`0=ALIVE, 1=DYING, 2=DEAD_OUTSIDE_SPAWN, 3=RESPAWN_COUNTING, 4=RESPAWN_PAUSED, 5=SPAWN_PROTECTED`（`B12..13 respawnS` 在 `5` 态复用显示 3s 保护剩余秒数）；
   - `opticsProfile (B15)` 五档：`0=TIER0_PHONE_SIM, 1=TIER1_AUDIO_BRIM_ONLY, 2=TIER2_MONO_PRISM, 3=TIER2_WAVEGUIDE_GREEN, 4=TIER2_FULLCOLOR_2D`。
3. **⛔ `ADR-0004` 断网单真相源 + 双 BLE 并发开口（致 `@android-lead`）**：
   - MVP-0 起手机内 `TacticalHudState` 必须由 **`HitRig` 本地链 + 本机 OOB 状态机**直驱，禁止强依赖 `MatchHost` 回包，否则 30s 断网时 HUD 冻屏；
   - 严禁因「单 Hub」把 Android BLE 写成单连接单例，须解耦 `GearLinkPort` 与 `TacticalHudPort`（Tier-0 虚拟屏 / Tier-2 第二条 BLE GATT 眼镜链 / 音频降级），MVP-0 虚拟 HUD 直接消费 40B `GlassesHudFrame` 编码管线。
4. **⛨ 单板→拆板红晕解耦 & 结构留口（致 `@hardware-lead` / `@cad3d-lead`）**：
   - MVP-0 单板红灯须抽为 `RedHaloDriver(EliminationState, AmbientTier)`（硬限室内 `≤5 lux`/室外 `≤25 lux`、常亮/0.8Hz，禁 3–30Hz），Tier-1 拆出无线 LiFePO4 头盔仅替换传输层为 ESP-NOW，业务零改；
   - 头盔保留 `18.5×22 mm` TPU 镜腿避让槽、`≥30 mm` 鼻梁净空与 `28 mm` 红晕眉檐；接受后脑盒 `72×44×23 mm` / 增重 `≤135 g`（后置配重利于稳定 Eyebox）；力挺 `49–57 mm`（1.93"/2.26"）高镜桥 + `285/315 mm` LOP。
