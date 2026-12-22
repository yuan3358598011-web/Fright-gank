# HoloSkirmish 断点续传与交接卡 (`RESUME_CARD.md`)

> **当前状态：`grill-with-docs` 3 轮 12 题全量清空（`checkpoint-r6-grill-complete`）**。设计树 Frontier 为空，**零未决分歧、零业务代码、`main` 保持纯净**；6 位常驻跨模型组长（Claude + Gemini）全员休眠 0 消耗。

## 已锁定的领域真相与高门槛架构决策（下次复工只读这些，<180 行）
- 规范领域术语表：`coord/dialogue-board:GLOSSARY.md`（12 个核心术语：`Combatant`/`Blaster`/`HitRig`/`TacticalHud`/`Match`/`MatchHost`/`Arena`/`SpawnZone`/`HoloBeacon`/`Hit`/`Elimination`/`SpawnProtection`）
- 6 份不可逆架构决策（`coord/dialogue-board:docs/adr/`）：
  - `0001`: 局间自由换绑装备、单局内一对一锁死
  - `0002`: 2.4 GHz 硬拦截，户外 5 GHz 热点撞 Ch 36–64 黄灯引导切便携路由
  - `0003`: 彻底弃用 OTG 风镜套日常波导镜，锁单层防雾护目镜 → 下拉面罩/微型棱镜
  - `0004`: `Hit` 与 `Elimination` 由 `HitRig` 本地即时生效，`MatchHost` 复网后审计追平
  - `0005`: Tier-1 优先台架验证 3S 封闭非轴向电磁铁柱塞（+¥23），不达标再退回兜底
  - `0006`: 软件 Apache-2.0 + 硬件 CERN-OHL-S v2 + 根目录 `SAFETY.md`

## 下一步开工入口（等待人类确认共识并下令）
- **第一枪（Tier-0 MVP-0）**：纯面包板零焊接、**单人单板 ESP32-S3（2 人总计 2 块板 ≈¥75，软件按 `Blaster`/`HitRig` 解耦）** + 2 台安卓手机，先跑通「28-bit 编码开枪 → 扣血 → 残弹开关 → 阵亡红屏红灯锁枪 → 倒计时复活」，随后 MVP-0.5 接地图围栏。
