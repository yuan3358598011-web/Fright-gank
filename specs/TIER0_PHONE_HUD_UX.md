# Tier-0 手机虚拟 HUD 与 UI 规格 (`flash-hud-ui`)

> 目标：指导 `@android-lead` / `flash-hud-ui` 团队落地 Compose Tier-0 手机虚拟 `TacticalHud` 屏幕。
> 规范：精炼无歧义、对标 Gate 4 光学安全与 40B `TacticalHudFrame` 契约。

## 1. 数据流铁律（ADR-0004）
- **严格解码门禁**：Compose UI **仅消费**经 `TacticalHudDecoder` 解码校验通过的 40B `TacticalHudFrame`。校验失败（CRC 错、保留位非零）的帧瞬时丢弃。
- **本地直驱链路**：由 `GearLinkPort` + 本地 OOB 状态机直接驱动，**绝不依赖** `MatchHost` 回轮回包；支持 30s 断网续战本地不冻屏。
- **零信息泄露**：严禁渲染任何非本机的敌友血量、残弹、绝对坐标、地图或罗盘。

## 2. 屏幕布局与 Gate 4 光学安全红线
- **中央核心区（`±15°` / 屏幕中心 40%×40%）**：存活态保持洁净通透，支持单绿波导（480x640）或全彩 2D 模拟器滤镜预览。
- **四角/外周固定 4 项布局**：
  1. **左上**：自身血条（`hpPct` 0–100%）。`LOW_HP`（`b2=1`）时以平滑 `0.8 Hz` 正弦呼吸闪烁（**严禁 3–30 Hz 频闪**）。
  2. **右上**：自身残弹计数。`policy==0 (HIDE_ALL)` 时**完全隐藏组件、0 图标、0 空仓提示、禁止渲染 `RULE_LOCKED` 作为空仓**；`policy==2` 且低弹（`b6=1`）时高亮告警。
  3. **顶部中心**：越界 10.0s 倒计时条（`OOB=1` 且存活态）。`oobDs>0` 醒目倒计时警示（精确至 0.1s）；`oobDs==0` 显示越界超时锁枪提示（`RULE_LOCKED`）。
  4. **底部中心**：极简状态徽章（仅 `OFFLINE_LOCAL`、`GEAR_TAMPER` 或 `SPAWN_PROTECTED` 带剩余保护秒数）。

## 3. 阵亡红幕与状态机渲染表（`deathState` & `textId`）

| `deathState` / 典型 `textId` | 视觉红晕与边框 | 中央文案提示 | 动画与越界约束 |
| :--- | :--- | :--- | :--- |
| **0: ALIVE** (`textId=0/5/6/7/8`) | 正常透传（无红幕） | 仅告警/徽章 | 中央 `±15°` 绝对通透；正常显 OOB |
| **1: DYING** (`textId=1`) | 周边半透红晕淡入 | 已阵亡，请返回重生区 | `≤0.8 Hz` 平滑淡入；豁免并隐藏 OOB |
| **2: DEAD_OUTSIDE_SPAWN** (`textId=1`) | 全屏周边红晕（中央留白） | 已阵亡，请返回重生区 | 常亮或 `0.8 Hz` 呼吸；豁免并隐藏 OOB |
| **3: RESPAWN_COUNTING** (`textId=2`) | 全屏周边红晕（中央留白） | 重生倒计时：`Xs`（`respawnS`） | 读秒刷新；豁免并隐藏 OOB |
| **4: RESPAWN_PAUSED** (`textId=3`) | 全屏周边红晕（中央留白） | 重生暂停：`Xs`，请回重生区 | 静态警示；豁免并隐藏 OOB |
| **5: SPAWN_PROTECTED** (`textId=4`) | 细绿/青外周微框 | 复活保护中：`Xs`（开火即解除） | 读 `respawnS` 倒计时；**存活态，绝不隐藏 OOB** |

## 4. `textId` (0..8) 标准文案映射表（禁止帧内传原始字符串）
- `0`: `NONE`（无附加提示）
- `1`: `ELIM_RETURN`（"已阵亡，请返回重生区"）
- `2`: `RESPAWN_HOLD`（"重生倒计时中，请勿离开"）
- `3`: `RESPAWN_PAUSED`（"已离开重生区，计时暂停"）
- `4`: `SPAWN_PROTECT`（"复活保护中，开火即解除"）
- `5`: `OOB_RETURN`（"已越界，请立即返回战场"）
- `6`: `GEAR_TAMPER`（"装备断连/异常，发射器已锁定"）
- `7`: `OFFLINE_LOCAL`（"断网本地续战中"）
- `8`: `MATCH_PAUSED`（"对局已暂停"）

## 5. Gate 4 亮像素预算、降级与 Debug 验收开关
- **亮像素与字号红线**：常态亮像素占比 `<15%`；全彩阵亡红晕/边框亮像素占比 `≤20%`；核心文字等效视距字号 `≥24pt`；严禁任何 `3–30 Hz` 频闪。
- **断连降级与空仓隔离**：`GearLinkPort` 断连 `>3 s` 触发手机语音 + 短震提醒；`HIDE_ALL` 空仓 0 视觉提示（仅枪端机械音/短震）。
- **MVP-0 Debug 验收开关**（仅 Debug 包）：一键切换 `opticsProfile` 滤镜（手机常态 / 480×640 单绿波导模拟 / 全彩 2D 模拟）及 `SelfAmmoHudPolicy` 三档验证。
