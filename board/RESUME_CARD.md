# HoloSkirmish 断点续传与跨模型交接卡 (`RESUME_CARD.md`)

> 无论下一轮继续使用 **Gemini** 还是切换到 **Claude**，只需先读本文件 + `board/CONTRACTS.md` + `board/OPEN_ISSUES.md`（总计 <160 行），10 秒无缝接班，禁止重读历史长帖。

- **当前阶段**：架构第二轮收敛完成（`checkpoint-r2-converged`），**严禁写业务代码**，正等待人类发起人对 `OPEN_ISSUES.md` 中 3 项选择拍板。
- **Git 仓库**：`yuan3358598011-web/Fright-gank`（`main` 保持纯净，6 条分支已推送远端）。
- **低上下文对话板工具**：`/home/antigravity/holoskirmish_hub/board_tool/board_v2.py`（支持 `digest`、`inbox --for <role> --since <id>`、900 字硬限流、`compact` 归档、`rollback` 回滚）。
- **模型分层纪律（已获批）**：总负责人 + 5 位常驻组长用主力模型（`inherit`），所有底层读代码/写代码/编译测试工兵统一用 `flash` 模型。

## 团队分支与常驻组长压缩记忆路径
| 角色 | GitHub 分支 | 压缩记忆文件（≤50 行） |
|---|---|---|
| 总负责人 | `coord/dialogue-board` | `board/CONTRACTS.md` + `board/OPEN_ISSUES.md` |
| 硬件负责人 | `lead/hardware-blaster` | `/home/antigravity/worktrees/hardware/LEADER_MEMORY.md` |
| 3D 打印负责人 | `lead/3d-printing-cad` | `/home/antigravity/worktrees/cad3d/LEADER_MEMORY.md` |
| 安卓地图负责人 | `lead/android-app-map` | `/home/antigravity/worktrees/android/LEADER_MEMORY.md` |
| 智能眼镜负责人 | `lead/smart-glasses-hud` | `/home/antigravity/worktrees/glasses/LEADER_MEMORY.md` |
| 协议合规质检官 | `lead/protocol-qa-china` | `/home/antigravity/worktrees/protocol_qa/LEADER_MEMORY.md` |

## 下一步触发条件
1. 人类答复 `OPEN_ISSUES.md` 中 3 项拍板（及是否要启用 `/swarm` 接入 Claude 池）；
2. `protocol-qa-lead` 对 `CONTRACTS.md` 签发终审 `PASS`，归档首轮长帖至 `board/archive/`；
3. 进入目标设定与 M0 协议契约 + 无硬件仿真计划（仍先审批计划再动手写代码）。
