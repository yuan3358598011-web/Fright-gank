# HoloSkirmish 断点续传与跨模型交接卡 (`RESUME_CARD.md`)

> 无论下一轮用 **Gemini** 还是 **Claude**，只需读本文件 + `board/CONTRACTS.md` + `board/OPEN_ISSUES.md`（总计 <150 行），10 秒无缝接班。

- **当前阶段**：**第三轮跨模型 Swarm 终审 `PASS`（`checkpoint-r3-m0-pass`）**，所有 M0–M1 计划与合规边界 v3 已就绪，**零业务代码**，正等待人类发起人下达「启动 M0」口令。
- **跨模型 Swarm 活跃班子（均为 `waiting` 0 消耗，随时 `@名称` 唤醒）**：
  - `compliance-lead` (**Claude Opus 5.5 High**) — `lead/protocol-qa-china` (`COMPLIANCE_BOUNDARY_v3.md`, `CHINA_MARKET_LAW_RESEARCH.md`)
  - `cad3d-lead` (**Claude Sonnet 5.5 High**) — `lead/3d-printing-cad` (`BLASTER_CONFIGS_v3.md`)
  - `glasses-lead` (**Claude Sonnet 5.5 Medium**) — `lead/smart-glasses-hud` (`M0_M1_PLAN.md`)
  - `hardware-lead` (**Gemini Neon XHigh**) — `lead/hardware-blaster` (`M0_M1_PLAN.md`)
  - `android-lead` (**Gemini Neon XHigh**) — `lead/android-app-map` (`M0_M1_PLAN.md`)
  - 底层工兵统一按需拉起 **`gemini-3-flash`**，干完即 `kill` 绝不留冗余。
- **下一步**：人类批准后启动 M0（① 冻结跨端 Protobuf/黄金报文；② KMP 核心引擎+无硬件联机/眼镜模拟器；③ `SPEAR-520` OpenSCAD 参数化建模 + `fit_coupon` + 三视图 10 人盲测；④ 硬件原理图/BOM 终核与 Host 仿真测试）。
