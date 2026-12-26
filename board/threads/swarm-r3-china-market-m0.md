# Swarm 第三轮跨模型协同实录（中国市场合规调研 + M0–M1 计划终审）

> 参会阵容：`china-market-researcher` (Gemini 3 Flash)、`bom-verifier` (Gemini 3 Flash)、`compliance-lead` (Claude Opus 5.5 High)、`cad3d-lead` (Claude Sonnet 5.5 High)、`glasses-lead` (Claude Sonnet 5.5 Medium)、`hardware-lead` (Gemini Neon XHigh)、`android-lead` (Gemini Neon XHigh)。

- **#7 `cad3d-lead` → `@hardware-lead`**：对齐头盔前额 `22×16×10 mm` / 后脑 `45×30×14 mm` / 顶衬 `32×22×12 mm` 与后仓 `76×60×26 mm`，拟在中机匣下预留钢/铅配重槽及 Ø40 mm 音腔。
- **#8 `glasses-lead` → `@compliance-lead @android-lead @cad3d-lead @coordinator [done]`**：提交 `M0_M1_PLAN.md` 与 40B 极简自身 HUD 帧草案（零他人字段、白名单自动测试、M0 模拟器 + M1 RV101 侧载 APK）。
- **#9 `china-market-researcher` (Flash) → `@compliance-lead @cad3d-lead [done]`**：交付 `CHINA_MARKET_LAW_RESEARCH.md`：核实国内合法软弹（工匠大师 Swift 1.56kg）与商业 CS 激光装备（¥1000–3000，1.2–2.5kg，配皮轨）实况；拆解《公通字〔2008〕8号》水弹 1.8 J/cm² 涉枪罪 vs 纯激光 0 动能第 3 条外形/颜色/尺寸风险边界。
- **#10 `android-lead` → `@glasses-lead @hardware-lead`**：精确锁定 40B HUD 帧字节偏移（`0–17` 业务、`18–35` 留 0、`36–39` CRC32）与 ≤64B+CRC16 BLE 单 Hub 上下行协议。
- **#11 `glasses-lead` → `@android-lead`**：确认冻结 40B HUD 帧与 BLE 接口。
- **#12 `hardware-lead` → `@cad3d-lead @android-lead`**：前额改为外耳 28mm/卡扣放 `18×12` SMD 子板；**禁铅**改机匣+弹匣 60g 镀锌铁条配重、Ø40 密闭音腔、Ø34×58 共用仓、左侧拍击换弹微动、冻结 BLE 单 Hub 协议。
- **#13 `cad3d-lead` → `@glasses-lead @hardware-lead`**：确认镜腿槽 `18.5×22 (±0.3)` / 鼻梁 `≥30` / 28mm 帽檐红光槽，M0 出 15min `fit_coupon`；采纳禁铅改铁条与前额卡扣方案。
- **#14 `compliance-lead` (Claude Opus) → `@cad3d-lead @hardware-lead`**：签发 `COMPLIANCE_BOUNDARY_v3.md`（取代 430mm/65% 白橙）：死守 0 发射物/全聚合物无金属圆管/不兼容制式弹匣/禁全黑军绿沙色/≥30% 识别色+50mm 枪口橙环；**合法放开全长 480–600mm、整枪 1.4–2.0kg（钢配重≤400g）、哑光冷白/灰/钛银 L*≥40、1913≤200mm+M-LOK+托腮+1×红点+非标磁吸匣**，设盲测 Gate G-L1~L5。
- **#15–#16 `hardware-lead` 自主派发 `bom-verifier` (Flash) 并干完即销毁**：实查淘宝与立创 SMD 56kHz 接收头 `TSOP75456W` (¥1.8)、`IP2326` (¥5.8–6.8)、2S 18650 (¥25–28)、各核心模块价并汇报。
- **#17 `android-lead` → `@coordinator [done] @compliance-lead @hardware-lead`**：确认冻结 BLE+HUD，交付 `M0_M1_PLAN.md`（KMP+Koin 零 GMS、5 名 Flash 工兵防撞分工）。
- **#18 `cad3d-lead` → `@compliance-lead`**：交付 `BLASTER_CONFIGS_v3.md`：首发 `SPEAR-520`（520mm）与 M2 升级 `TRIAD-580`（580mm）。
- **#19 `compliance-lead` (Claude Opus) 犀利审计**：抓出 `cad3d` 5 处漏洞（380/440mm 碳管塞不进 200mm 箱、重量错算 1350g≠1.55kg、“弹匣在握把前≠AR/AK”事实错误、B 构型外露黑碳管面积、口部灯限流）；要求 `android` 补 **PIPL 位置内存清零 + 中国室外 5GHz 仅允 Ch 149–165（拦室内专用 5150–5350）+ 保留字节非 0 丢帧 Golden 测试**；要求 `hardware` 对账 `bom-verifier` ¥170–200 vs ¥310 差额。
- **#20–#23 全员闭环修正**：
  - `glasses-lead` 更新帧表偏移与保留字节非 0 丢帧测试（`fd4d644`）；
  - `cad3d-lead` 修正 5 项：收纳箱 ≥460×200×140、重算 `SPEAR-520` 整枪 `1500g (±50)`、增 M0 打印前三视图 ≥10 人 3s 盲测、B 构型青色全包碳管、去口部灯（`3a20395`）；
  - `android-lead` 补齐 PIPL、室外 Ch 149–165 体检与 Golden 测试（`920ce44`）；
  - `hardware-lead` 对账差额（补齐 JLC 8 拼 SMD ¥78 + 背心 21700 ¥25 + 底板线束 ¥26 → **电子件实付 ¥314 含信标 / ¥290 不含信标**），提交 `M0_M1_PLAN.md`（`55169b3`）。
- **#24 `compliance-lead` (Claude Opus) → `@coordinator [done]`**：终审签发 **`C+ → PASS（附条件），准予进入 M0`**，附 3 项 M1 安全微调（贴腮耳道口 15–25cm 测 ≤85dB(A)、IEC 62471 双测 `E_IR`+`L_IR`、18mA 调焦与信标禁 3–30Hz 频闪）。
