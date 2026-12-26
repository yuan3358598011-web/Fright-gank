# HoloSkirmish 开工前 ADR 合规、协议安全与术语表审查 (`ADR_COMPLIANCE_AUDIT.md`)

> 审查官：`compliance-lead` | 分支：`lead/protocol-qa-china` | 依据：工信部无〔2021〕129号、公通字〔2008〕8号、ESP32-C3/JF-0826B/TP5000 官方实测规格、Android AOSP `SoftApInfo` 源码、CERN-OHL-S v2 §2.3。

## 1. 对 ADR-0002（户外 Ch 36–64 黄灯不硬拦）的反驳与护栏
- **法规依据**：《工信部无〔2021〕129号》原文规定 `5150–5350 MHz` **“仅限在室内（不包括在汽车内）使用”**，其中 `5250–5350 MHz (Ch 52–64)` 涉及雷达/气象/卫星保护并强制 DFS/TPC。
- **Android API 现实盲区**：AOSP `SoftApInfo.getFrequency()` 标记为 **`@hide @SystemApi`**，普通第三方 App 在开启热点的 `MatchHost` 手机上**根本读不到自身热点信道**！必须改由**首位连入的客户端**通过 `WifiInfo.getFrequency()` 在握手包回报 `MatchHost`。
- **反驳与护栏**：
  1. **反对全段 Ch 36–64 放行**：户外模式对 **2.4 GHz 与 Ch 52–64 (DFS 雷达段) 一律硬拦截**；
  2. 若人类坚持对 **Ch 36–48** 保留 ≤30 m 试玩黄灯放行，必须加**显式风险勾选 + 顶部常驻黄灯条 + `SAFETY.md` 明示 >30 m/组织局必配 ¥100 5.8G 路由锁 Ch 149–165**；
  3. 消除冲突：当前 `CONTRACTS.md` §4 仍写「硬拦 5150–5350」，与 `ADR-0002` 直接打架，须统一口径。

## 2. 对 ADR-0004（HitRig 本地乐观扣血锁枪 + 离线复活 + 复网审计）的安全反驳
不补齐以下 4 条护栏，所谓的“复网审计”就是纯口头审计：
1. **离线复活重放漏洞**：`HoloTag-v2.1` 仅 4-bit `MatchSalt`（16 种值）。若 `HoloBeacon` 发静态 `MatchSalt+TeamID` 红外码，作弊者录制一次即可全场原地无限自复活。**硬护栏**：离线复活须要求 `BLE 近场 + IR` 双因子，且 `HoloBeacon` IR 帧内含**基于 `MatchKey` 的 10 s 滚动时间片短校验（或递增 Epoch）**，并校验 `respawnTs - elimTs ≥ minRespawnS`。
2. **手机 Outbox 篡改/丢弃漏洞**：App 开源 Apache-2.0，恶意改包可静默丢弃 `Hit/Elim` Outbox 或伪造 `CTRL: RESPAWN_GRANT`。**硬护栏**：`HitRig` 硬件端维护**单调递增 `eventSeq` + ≥32 条环形审计队列**，并附基于单局 `SessionKey` 的 32-bit 截断 MAC（至少先在 MVP-0 冻结 `eventSeq` 与 `mac32` 协议字段，防断号逃逸；断号即由 `MatchHost` 标红 `AUDIT_TAMPER` 判零分）。
3. **`SpawnProtection` 跨板裂脑**：`GLOSSARY` 规定「主动开火提前终止 3 s 无敌」。Tier-1 `Blaster` 与 `HitRig` 分体后，若无 `Blaster -> HitRig` 即时 **`SHOT_FIRED`** 信号，开火后 `HitRig` 仍保持 3 s 无敌！**硬护栏**：MVP-0 单板软件解耦时就必须让 `Blaster` 显式发 `SHOT_FIRED` 给 `HitRig` 终止无敌。
4. **MVP-0 单板自射环回**：单板同体收发必须在 `HitRig` 强制 **TX 期间 RX 消隐 + 严格丢弃 `SrcID == SelfID`**。

## 3. 对 ADR-0005（3S 电磁铁柱塞 + 无颈线 LiFePO4 14500 头盔）的硬安全反驳
1. **`TP5000` 零焊 DIY 过充爆裂陷阱**：实查淘宝标准 `TP5000` 模块**默认 4.2 V（Li-ion）**，切 3.6 V LiFePO4 须焊/拆贴片 `F/SET` 焊盘，违背零焊原则且极易误充至 4.2 V 致头盔旁电芯鼓包泄压；默认 1 A 对 600 mAh 14500 达 **1.67 C 超规**！另 `ESP32-C3-MINI-1` 规格书工作电压 **3.0–3.6 V**，满电 3.65 V 超限、TX 300 mA 压降易触 3.0 V 欠压复位引发 `GEAR_TAMPER`。
   - **硬护栏**：严禁 DIY 裸购跳线型 `TP5000`；Tier-1 头盔须用嘉立创 SMT **焊死 3.6 V / ≤300 mA 铁锂充（如 CN3058E）+ 3.65 V 专用铁锂保护板（禁 4.2 V DW01）+ 3.3 V 升降压稳压 + 抗跌落硬壳**。
2. **3S `JF-0826B`（12 V / 2 A = 24 W）热失控熔壳 + 尺寸超限**：
   - 若 MCU 死机拉高或 MOS 击穿短路，固件热积分与软件 NTC **同时失效**，24 W 持续加热封闭 PETG（软化点 ~75 °C）存在熔壳烫伤与 3S 锂电风险；
   - 实查 `JF-0826B` 铁框 `26×25×22 mm`（对角 **36.1 mm > Ø34 mm**）、总长 **57 mm**，**装不进现契约 `Ø34×58 mm` 仓**！
   - **硬护栏**：强制增加**硬件脉宽单稳态限幅（≤60 ms）或串联 70 °C 常闭热开关（KSD9700）/PPTC + SS34 续流管 + 3S 主保险丝（5 A）**；坚持**垂直/横向非轴向安装**守公通字〔2008〕8号第 2 条。

## 4. 对 ADR-0006（双许可）与基线文档的合规修正
- **许可证不可加行为限制**：`CERN-OHL-S v2 §2.3` 严禁附加限制条款，故 `COMPLIANCE_BOUNDARY_v3` §1.7「开源许可证附加条款禁仿枪」作废；保持 Apache-2.0 / CERN-OHL-S v2 原版，改用 **`TRADEMARK.md`（禁仿枪衍生品用 HoloSkirmish 商标）+ `CONTRIBUTING.md`（拒收仿枪 PR）+ `SAFETY.md`** 实现治理。
- **跨文档矛盾清零清单（开工前必统一）**：
  - `CONTRACTS.md` §1/§3/§4 仍留「2S 首发」「Rokid 主力」「硬拦 5150–5350」，与 `ADR-0002/0003/0005` 冲突；
  - `MVP0_GROWTH_SPINE.md` 仍留「OTG 风镜」「260–290 mm LOP」，与 `ADR-0003` 及第五轮打假冲突。

## 5. `GLOSSARY.md` 缺失的核心领域词条（建议补齐 7 项）
1. **`SelfAmmoHudPolicy`（己方残弹策略）**：赛前锁定的己方残弹可见度模式（`HIDE_ALL`/`SHOW_COUNT`/`SHOW_COUNT_LOW_WARN`），物理杜绝敌方残弹广播。
2. **`OutOfBounds / OobGrace`（越界与宽限）**：离开 `Arena` 后的 10 s 宽限与超时锁枪机制，`Elimination` 返程豁免。
3. **`GearTamper`（装备篡改/脱线告警）**：传感器拔线或无线头盔失联 `≤2 s` 触发的防作弊自动锁枪状态。
4. **`HoloTagFrame / MatchSalt`（编码红外帧与局盐）**：28-bit Fast-56kHz 物理帧及单局隔离随机盐。
5. **`EmitterPowerTier`（发射功率档位）**：`18 / 80 / 800 mA` 三档光学电流与 3 m 白墙自检边界。
6. **`AuditEvent / Outbox`（硬件审计事件与离线队列）**：`HitRig` 端单调递增 `eventSeq` 事件环及复网追平校验对象。
7. **`DeathOverlay / RedHalo`（阵亡红幕/红晕）**：中央 `±15°` 通透、≤5/25 lux、禁 3–30 Hz 频闪的视觉安全边界。
