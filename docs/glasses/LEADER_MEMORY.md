# LEADER_MEMORY — `glasses-lead`（智能眼镜与 AR HUD 总负责人）

> 分支：`lead/smart-glasses-hud` | 基线锁定：`MSG-0006`（人类裁定）+ `MSG-0007`（契约 3/4）+ `MSG-0009`（第二轮签字）

## 1. 不可违背的产品基线与删除清单
- **眼镜定位**：彻底锁定**轻量化 2D HUD**，战中**仅显示玩家自身 4 项信息**：
  1. 自身血条；
  2. 自身剩余弹量（服从赛前房间锁定开关；`SelfAmmoHudPolicy=HIDE_ALL` 硬核关闭时，眼镜/App 战中屏/枪身 LED **全链路 0 视觉残弹/低弹/空仓提示**，仅留枪支本体空仓机械音/短震）；
  3. 阵亡红晕 + 大字「已阵亡，请返回出生地点 / 复活倒计时 Xs」（`DEAD` 返程态豁免越界判罚）；
  4. 越界 10s 倒计时强警示（App 同步震动语音，归零锁枪）。
- **永久删除/归档清单（严禁复活）**：
  - 眼镜内他人血条/残弹、对手命中血条卡、顶部 3DoF 战术罗盘、队友/复活点坐标箭头、任何眼镜内地图；
  - 头盔 360° 物理血条灯环（头盔外露灯仅留**极简阵营常亮微灯 + 阵亡红灯辨识**，严禁映射血量）；
  - 头盔 AprilTag 贴位、Phase 2/3 3D 头顶悬浮血条；
  - 分体式 BirdBath 观影眼镜（XREAL/Rokid Max 等，透光率 15–25% 室内易绊倒且拖 USB-C 线）及对应 NVG 悬浮臂/USB-C 止拉夹。

## 2. 眼镜路线与「阵亡变红」光学安全硬参数（契约 3 & 4 / Gate 4）
- **v1.0 主推路径 B**：轻量化单绿光波导（首选 **Rokid Glasses RV101** ¥2,499 / 49g / JBD4020 480×640 / 1500+ nits / 纯 HUD 2–4h；兼容 Even G1；强制兜底无眼镜 **Tier 0**）+ **头盔内眉檐 ¥3 625–635nm 深红 LED 漫射红晕**。
- **向上兼容路径 A**：协议层抽象 `DeathOverlayState` 兼容全彩独立 Android 波导（RayNeo X2/X3 Pro、INMO Air3 **纯 2D 低功耗关相机/关 SLAM 模式**），但因成本（¥4,299–¥8,999）、续航（1.5–2h）、Air3 室外发灰（600 nits）及 X2 重量（119g 滑脱 Eyebox），不作 DIY 主推。
- **防致盲与防摔红线（Gate 4 一票否决）**：
  - 中央 `±15°`（路径 B 实测 `±20°`）行走视场 **100% 物理留白通透**，严禁实心红幕；
  - 路径 B 眉檐红灯必须配**乳白 PC 磨砂漫射罩 + 下沿防直射遮光唇边**，PWM 硬件限幅：**室内 `≤ 5 lux`、室外 `≤ 25 lux`**；
  - 严禁 3–30 Hz 大面积频闪（对齐 ITU-R BT.1702），仅允许**常亮或 `≤ 1.0 Hz` 平滑正弦呼吸**；
  - 路径 A 全彩 2D 阵亡态仅允许外周细红框 + 边角半透红晕 + 清晰文字，总亮像素 `≤ 20%`；
  - 暗室验收：`50 lux` 暗室阵亡态 `1.5 m/s` 穿越 20 m 障碍路径，**0 绊倒且障碍辨识 `≥ 5 m`**。

## 3. SDK、分发与跨平台架构边界
- **Rokid RV101 免 `.lc` 社区分发拍板**：**主推开源侧载轻量 HUD APK（标准 BLE GATT/SPP 直连手机，本地 480×640 Canvas 渲染）**，`CXR-L` 仅作可选次备；彻底弃用需每机签 `.lc` 证书的 `CXR-M` 分发路径（`awesome-rokid` 中 `RideFlux`、`rokid-Strava` 已实机验证侧载方案）。
- **`xg-glass-sdk (v0.3.0)` 复用与补齐**：复用其 KMP `:core`、`DeviceCapabilities`、`SimulatorGlassesClient` 思想，但自建语义化 `HudDisplayAdapter`（不传 Bitmap，只推结构化状态）与裁剪后的 `HoloHudSimulatorAdapter`（双光学单绿/全彩滤镜 + BLE 劣化注入）。
- **KMP `commonMain` 与 iOS 开口**：`TacticalHudState`、`HudDisplayAdapter`、`HudFrameThrottler`、越界/阵亡展示状态机放 `commonMain`；Android 覆盖 Rokid / RayNeo / INMO / Even G1 / Simulator / Audio-Only；iOS 诚实覆盖 `Simulator` + `Even G1 (CoreBluetooth)` + `Audio-Only`（Rokid CXR-M / RayNeo adb 暂不可直连 iOS）。

## 4. 跨组锁死接口契约（已签字对齐）
- **致 `@cad3d-lead`**：两侧 TPU 95A 镜腿避让槽 **`≥ 18 mm 宽 × 22 mm 高`**；鼻梁前净空 **`≥ 28 mm`**；前额遮光帽檐外伸 **`25–30 mm`** 且内沿嵌 630nm 漫射红光罩与防直射唇边；取消前额厚重盒体，重心后移严禁压鼻托导致波导 `±3 mm` 垂直 Eyebox 偏移丢图。
- **致 `@android-lead`**：BLE `Connection Interval` 锁定 `15–30 ms`、`MTU ≥ 185 B`、常态增量 `≤ 2 Hz`（单包 `≤ 32 B`）、受击/阵亡/越界走高优抢占 `< 150 ms`；发往眼镜帧零他人血量/坐标/罗盘字段；眼镜断连 >3s 自动降级手机语音播报；越界宽限统一 `10 s` 且 `DEAD` 返程豁免。
- **致 `@hardware-lead`**：头盔控制端承接眉檐 630nm 红光 PWM（室内/室外两档照度限幅 + `≤ 1.0 Hz` 呼吸）与阵营/阵亡微灯；阵亡 `< 10 ms` 本地锁枪同步触发红晕；硬核模式枪身 LED 0 残弹视觉提示。
- **致 `@protocol-qa-lead`**：签收 Gate 1（受击→HUD P95 `< 150 ms`）与 Gate 4（暗室 50 lux 行走安全 + 照度/频闪实测）；所有线协议禁止泄露他人残弹及发往眼镜的他人态势字段。

## 5. 关键硬件/固件核实备忘（防后续踩坑）
- Rokid RV101：YodaOS Android 12、Qualcomm Neo、`panel-jbd-jbd4020-right.ko` 单绿 `480×640`、ICM-4x6xx IMU（仅 3DoF）、`thermal-engine-v2`（144→60Hz 降频）、约 210mAh 电池严禁常开相机。
- 室外单绿可读性关键：正午强光必须自动拉满亮度档 + 依托头盔 25–30mm 遮光檐 + 细线框/等效 ≥24pt SDF 字体，常态亮像素 `< 15%`。
