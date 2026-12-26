# 眼镜端 M0–M1 计划（glasses-lead，路径 B）

## 1. 范围与铁律
- 战中仅显 4 项：自身血条、自身残弹（受 `SelfAmmoHudPolicy`）、阵亡红晕+返程倒计时、越界 10s 倒计时。
- 帧内**零**他人血量/残弹/坐标/罗盘/地图字段；无眼镜 = Tier 0（手机语音+震动）。
- 本文档不含业务代码；实现由 android-lead 派工兵，眼镜 APK 与 `commonMain` 分文件夹避免撞车。

## 2. HUD 帧（已与 android-lead 冻结 #10/#11）— 固定 40 B，小端，一帧一 BLE 包
- 偏移 0–17：magic(2B)/ver(1B)/frameType(增量·全量·告警抢占·心跳)/seq u16/hpPct/flags(DEAD·OOB·低血·锁枪·Tier0)/`SelfAmmoHudPolicy`/ammo u16/`DeathOverlayState`/respawnCountdownS u16/oobCountdownDs/opticsProfile/brightnessTier/textId（精确逐字节偏移以 android-lead 的 `HudFrameCodec` 规范为准）。
- 18–35 保留必须为 0；**保留字节非 0 即丢帧**，写入 Golden 测试。36–39 CRC32。
- HIDE_ALL：ammo=0xFFFF 且禁 LOW_AMMO 标志；DEAD：oobCountdownDs 强制 0（豁免）。
- 常态增量 ≤2 Hz；抢占 <150 ms；断连 >3 s 手机语音降级；零他人字段，字段白名单自动测试。

## 3. M0（无真机，2 周）
1. 冻结帧结构 + 字段白名单；`HudFrameCodec` 黄金向量（含 HIDE_ALL 时 ammo=0xFFFF）。
2. `HoloHudSimulatorAdapter`：480×640 单绿滤镜 / 全彩 2D 滤镜 / 亮度档 / BLE 劣化注入（丢包 10%、抖动 100ms、断连 3s）。
3. 状态机单测：DEAD 豁免 OOB、HIDE_ALL 零残弹渲染、倒计时归零转移。
4. 渲染预算：亮像素 <15%（常态）、阵亡全彩 ≤20%，字号等效 ≥24pt。
5. 头盔红晕台架（与 hardware-lead）：630nm 照度计验 ≤5 lux 室内/≤25 lux 室外；示波器验呼吸 ≤1.0 Hz、无 3–30 Hz 成分。

## 4. M1（有真机，3–4 周）
- **M1-a** 采购 1 台 Rokid RV101 + 1 备用 BLE 单绿/Even G1 对照；确认侧载（ADB/开发者模式）可行。
- **M1-b** 侧载 HUD APK：BLE GATT 收帧→本地 Canvas 渲染 4 项；不开相机/SLAM。
- **M1-c** 链路指标：受击→HUD P95 <150 ms（Gate 1）；连续 2h 温升/降频（thermal 144→60Hz）与掉电曲线；断连降级验证。
- **M1-d** 户外正午可读性（自动亮度拉满+28mm 帽檐）；失败退路=更粗线框/反白大字。
- **M1-e** 头盔联调：眉檐红晕与阵亡帧同步（<10 ms 本地硬触发，HUD 经 BLE 跟随）。
- 退路：RV101 侧载失败→`CXR-L` 次备→Even G1→Tier 0 仅语音。

## 5. 与 cad3d-lead 的核验项（公差）
- 镜腿避让槽 TPU95A **18.5×22 mm**（≥18×22），公差 ±0.3；鼻梁净空 **≥30 mm**；
- 可拆 28 mm 短帽檐，红光槽 80×8×6 mm，乳白 PC 磨砂罩 2 mm + 6 mm 防直射唇边；
- 头盔重心后移，不压鼻托（波导垂直 Eyebox ±3 mm）；每版戴 RV101 做 eyebox 丢图试戴。

## 6. 安全验收红线（Gate 4 一票否决）
1. 中央 ±15°（目标 ±20°）全通透，无实心红幕。
2. 红晕室内 ≤5 lux / 室外 ≤25 lux；仅常亮或 ≤1.0 Hz 呼吸，严禁 3–30 Hz。
3. 50 lux 暗室、阵亡态、1.5 m/s 穿越 20 m 障碍：0 绊倒，障碍辨识 ≥5 m。
4. HIDE_ALL 时眼镜/App 战中屏/枪身 LED 零残弹视觉；抓包 0 他人字段。
5. DEAD 返程不触发越界锁枪；越界 10 s 统一。
6. 断连 >3 s 必须语音降级；眼镜故障不得影响锁枪（锁枪走背心 <10 ms 本地）。
7. 连续佩戴 2h 镜腿/镜框外表温 ≤41 °C。
