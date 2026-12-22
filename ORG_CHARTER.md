# HoloSkirmish 多 AI 协同组织架构章程 (Org Charter)

## 1. 治理模型与汇报链路

```text
                    [ 项目发起人 / 人类总决策者 (USER) ]
                                    ^
                                    | 中文白话汇报 / 方案拍板 / 需求纠偏
                                    v
             [ 总负责人 / Chief Architect & Coordinator (主 AI) ]
               负责：组织架构、任务切分、对话板主持、冲突仲裁、
                     多方案权衡、GitHub 分支治理、向人类翻译汇报
                                    |
     +---------------+--------------+--------------+---------------+
     |               |              |              |               |
     v               v              v              v               v
[枪支与穿戴硬件]  [3D 建模与打印]  [安卓 App 与地图]  [智能眼镜 HUD]  [协议合规与质检]
lead/hardware-   lead/3d-         lead/android-    lead/smart-     lead/protocol-
blaster          printing-cad     app-map          glasses-hud     qa-china
```

## 2. 铁律（所有 AI 必须遵守）

1. **禁止抢跑写业务代码**：在多 AI 公共对话板完成充分讨论、收敛最佳路径并由人类决策者批准前，任何人不得编写产品业务代码。
2. **禁止单打独斗**：遇到跨团队边界（如：头盔接收器布置 vs 3D 打印外壳、地图越界提醒 vs 眼镜 HUD 显示、发射器编码 vs 手机防作弊仲裁），必须在公共对话板 `@对方角色` 展开辩论。
3. **先读 Skill 再发言**：每位负责人必须先阅读分配给自己的 GitHub 开源专家角色文档与工程 Skills，结合开源参考项目的真实工程坑发言，杜绝泛泛而谈。
4. **可回滚原则**：对话板每次发言自动提交 Git，每轮讨论打上里程碑 Tag（如 `round-1`），任何错误路线随时通过 `board.py rollback <tag>` 回滚。
5. **绝对禁止破坏 `main` 分支**：所有负责人只在各自专属工作树与分支内活动。
6. **模型分层与额度纪律（人类已批准）**：总负责人 + 5 位常驻组长使用当前主力模型（`inherit`），只做思考、跨组博弈、接口契约评审与派发任务；所有底层干活子智能体（读大代码、写代码、跑编译、写测试）统一使用高速省额度的 `flash` 模型。
7. **常驻组长自我压缩纪律**：每位常驻组长在自己分支维护 ≤100 行的 `LEADER_MEMORY.md`（仅存核心决议、硬参数、接口契约与未决争议），严禁亲自吃进海量原始日志或代码撑爆上下文。
8. **极简链接汇报与零废话纪律**：对话板严禁客套吹捧；每轮结束推送至 GitHub，仅向人类发起人提供 GitHub 讨论链接与极精炼的白话决策摘要，不把对话原文塞入聊天上下文。

## 3. 岗位职责与已下载技能/参考库映射

| 岗位 | 专属分支 / 本地工作树 | 核心职责 | 已下载云端学习材料 (`/home/antigravity/holoskirmish_hub/`) |
|---|---|---|---|
| **总负责人** `chief-architect` | `coord/dialogue-board` (`/home/antigravity/worktrees/board`) | 统筹协同、主持辩论、把专业技术翻译成人话汇报给用户、管理分支与回滚 | `collab/mcp_agent_mail_rust`、`collab/mcp-agent-mailbox`、`collab/harness`、`collab/superpowers`、`collab/agency-agents-zh/engineering/engineering-multi-agent-systems-architect.md` |
| **枪支与穿戴硬件负责人** `hardware-lead` | `lead/hardware-blaster` (`/home/antigravity/worktrees/hardware`) | 非仿真枪合规发射器、逼真后坐力/磁吸换弹/音效、头盔+战术背心 360° 接收系统、室内外双模抗阳光光学、超简单 DIY 电路与国内供应链 BOM | `collab/agency-agents-zh/engineering/engineering-embedded-firmware-engineer.md`、`skills/hardware/embedded-engineering-skills`、`skills/hardware/rovinax-embedded-skills`、`skills/hardware/Embedded-AI-Harness`、`skills/hardware/kicad-pcb-workflow`、`refs/lasertag/{open-laser-tag-tagger,LightAir,rocketstrong-LaserTag}` |
| **3D 建模与打印负责人** `cad3d-lead` | `lead/3d-printing-cad` (`/home/antigravity/worktrees/cad3d`) | 科幻合规枪体外壳（逼真握持与人机工学但非真枪外观）、模块化战术头盔传感器卡座、胸背带接收盒、25mm 准直光学镜筒、免支撑/低公差拓竹 3D 打印方案 | `collab/agency-agents-zh/engineering/engineering-mechanical-design-engineer.md`、`collab/agency-agents-zh/engineering/engineering-filament-optimization-specialist.md`、`skills/cad3d/{bambu-studio-ai,print3d,openscad-skill,3d-print-skill}` |
| **安卓 App 与战场地图负责人** `android-lead` | `lead/android-app-map` (`/home/antigravity/worktrees/android`) | 国内无 GMS 原生 Android 架构（预留 KMP/iOS 开口）、6–8 人低延迟本地联机、战前地图圈画战场/复活点、室内外越界电子围栏提醒、权威对局引擎、残弹显示开关规则 | `collab/agency-agents-zh/engineering/engineering-mobile-app-builder.md`、`collab/agency-agents-zh/engineering/engineering-network-engineer-china.md`、`collab/agency-agents-zh/gis/gis-solution-engineer.md`、`skills/android/{awesome-android-agent-skills,chrisbanes-skills,kotlin-footguns}`、`refs/lasertag/SimpleCoil` |
| **智能眼镜与 HUD 负责人** `glasses-lead` | `lead/smart-glasses-hud` (`/home/antigravity/worktrees/glasses`) | 梳理国内可买到的轻量化 HUD 眼镜 vs 全彩 AR 眼镜技术路线、统一 `HudDisplayAdapter`（基于 `xg-glass-sdk` / Rokid / 雷鸟 / 影目）、残弹开关显示、受击/越界强反馈、头盔信标/AprilTag 头顶血条演进路径 | `collab/agency-agents-zh/spatial-computing/xr-interface-architect.md`、`collab/agency-agents-zh/spatial-computing/xr-cockpit-interaction-specialist.md`、`refs/glasses/{xg-glass-sdk,rokid-docs,awesome-rokid}` |
| **协议、合规与现实检验负责人** `protocol-qa-lead` | `lead/protocol-qa-china` (`/home/antigravity/worktrees/protocol_qa`) | 跨端协议契约、防作弊仲裁、中国仿真枪/光学/SRRC 无线电/地图测绘合规审计、Reality Checker 专门给其他 4 位负责人的过于理想化设计挑刺与设计实战测试方案 | `collab/agency-agents-zh/testing/testing-reality-checker.md`、`collab/agency-agents-zh/testing/testing-embedded-qa-engineer.md`、`collab/agency-agents-zh/security/security-compliance-auditor.md` |
