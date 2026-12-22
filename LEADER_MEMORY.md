# LEADER_MEMORY — android-lead (`lead/android-app-map`)

> 状态：Round 2 架构收敛完成（对齐 `MSG-0006` 人类裁定 + `MSG-0007` 6 条硬契约）；当前仍处文档/契约冻结阶段，**严禁编写业务源码或改动 `main`**。

## 1. 不可动摇的红线与合规基线
- **零 GMS**：严禁 `com.google.android.gms.*`（定位用原生 `LocationManager` 北斗+GPS / 高德 SDK；扫码用 CameraX + ZXing；联机用原生 Socket + `NsdManager`）。
- **零瓦片重分发**：严禁截取/打包高德瓦片经局域网分发；严禁 GCJ-02 逆向解密至 WGS-84；各机由官方高德/天地图 SDK 自加载在线/离线底图，无底图时自动切纯白米制网格底板。
- **场地合规弹窗**：App 启动页与建房前强制弹出《合法封闭场地使用与拆箱运输须知》。
- **眼镜极简隐私红线（`MSG-0006`）**：严禁向眼镜发送他人血量、残弹、队友/复活点位置、罗盘、地图、对手命中卡；广播协议物理剔除 `ammoRemaining`。

## 2. 已锁定的核心软件与协议参数
- **组网与发现**：
  - 拓扑：权威星型统一环回架构（房主玩家经 `127.0.0.1` 连本机 `MatchServer` 或专用裁判机，Server 0 分支）；**否决 Wi-Fi Direct**。
  - 频段：**强制 5 GHz 热点（中小场地）或 5 GHz 随身路由（50–120 m 大场地）**；`READY_CHECK` 检测到 2.4 GHz 直接红灯禁开局。
  - 路由与发现：`ConnectivityManager.requestNetwork(TRANSPORT_WIFI)` + `network.bindSocket(socket)` 防无公网切蜂窝；发现采用 `NsdManager` + 定向子网 UDP 17500 Beacon + 双码合一二维码（SSID/密码 + 房间 Token）。
  - 可靠传输（吸收 `SimpleCoil` 教训）：TCP `TCP_NODELAY=true`；单线程权威 Dispatcher；每连接独立 256 帧有界写队列；独立读线程 + `SO_TIMEOUT=100ms` + 增量 `FrameReader`（1s/2s Ping，3.5s 掉线）；`PlayerRecord` 与 `Connection` 解耦；本地可靠 Outbox（`seq + gameId`）+ 重连 `pending` 原子对账；进程内 `SharedFlow` `EventBus`（零 System Broadcast）。
- **BLE 空中占空比与硬件联动**：
  - 单 BLE 连背心 Hub；BLE `CI = 15–30 ms`、`MTU ≥ 185 B`、常态心跳/推送 `≤ 2 Hz`；受击/阵亡/越界高优抢占；1 英寸枪身 QR 码配对防串枪。
  - 阵亡秒锁由背心 Hub 本地 `< 10 ms` 直发枪支 `LOCK_TRIGGER(DEAD)`，App 同步状态不抢权；拔线断链 `> 2 s` 接收 `GEAR_TAMPER` 锁枪。
- **眼镜 `GlassesHudFrame`（≤ 48 B 极简自身状态帧）**：
  - 仅 4 项：① 自身血量；② 受赛前开关控制的自身残弹（`HIDE_ALL` 时协议置 `null`，眼镜+手机战中屏双端 0 视觉残弹/低弹提示）；③ `DeathOverlayState`（兼容路径 B 单绿+眉檐红晕与路径 A 全彩波导，含复活倒计时/归位态）；④ 越界告警与倒计时。
- **地图、越界与双因子防作弊复活**：
  - 内部唯一坐标真源：**局部 ENU 米制多边形**（局域网仅传 ENU 顶点、锚点与复活区参数）。
  - 越界：室外双圈迟滞防抖（建议边长 ≥ 30 m，弃 `accuracy > 15 m` 及 > 9 m/s 瞬跳，出界 > `max(3m, 0.5*acc)` 持续 2.5 s 报警，回场 ≥ 2 m 解警）；室内靠边界出口 `HoloBeacon` BLE 禁区信标（RSSI 滤波）；**越界锁枪统一 10 s**（`LOCK_TRIGGER(OOB)`），**`DEAD` 阵亡返程态豁免越界惩罚**。
  - 复活：**室外** = GNSS 复活圈 **`≥ 8 m`**（`accuracy ≤ 15 m`）**或** `HoloBeacon` 1.5–2 m `RESPAWN_IR` 兜底；**室内** = 严禁单靠 RSSI，强制 **`HoloBeacon` BLE/ESP-NOW + 短距 `RESPAWN_IR`/NFC 双因子同时命中**。
  - 反定位作弊：每次定位回调必检 `Location.isMock()` / `isFromMockProvider()`，命中立即锁枪+广播作弊告警。
- **国产 ROM 锁屏保活（Gate 3：60 min 0 杀进程）**：
  - `foregroundServiceType="connectedDevice|location|mediaPlayback"`，局间严禁停 FGS（`fgs-state-ended-trap`）。
  - 仅 `RUNNING` 阶段持有 `PARTIAL_WAKE_LOCK`（60 min 超时）+ `WIFI_MODE_FULL_LOW_LATENCY`。
  - 战前透明体检卡引导忽略电池优化与 HyperOS/ColorOS/OriginOS/HarmonyOS 后台白名单。

## 3. KMP 跨平台边界（预留 iOS 开口）
- **去 Hilt**：采用 **KMP + Koin**（强制 `verify()` 单测，禁 `createdAtStart` 中 `runBlocking`）。
- **共享模块**：
  - `:core:protocol`（线协议编解码 + 跨语言 Golden Wire Fixtures 校验 + 隐私裁剪）
  - `:core:domain`（权威状态机 `LOBBY→READY_CHECK→COUNTDOWN→RUNNING→POST_GAME`、ENU 围栏引擎、单调时钟同步、可靠 Outbox；CI `grep` 保 0 `android.*`/`androidx.*` 导入）
  - `:core:data`（所有 `*RepositoryImpl` 均为 `internal`，单一真源）
- **5 个纯领域 Port**：`GearLinkPort`、`GlassesHudPort`、`LanTransportPort`、`LocationSourcePort`（预留 `UWB` 枚举）、`MonotonicClock`。
- **薄壳**：`:android-app`（Jetpack Compose UDF + 原生服务/地图/BLE/Socket）；未来 iOS 仅实现 `iosMain` 5 Port + SwiftUI 壳。
- **协程防坑纪律**：单事件单次原子 `update {}`（防 StateFlow conflation 反转）；每循环独立 `var xJob: Job?` 且 launch 前 cancel、teardown 用 `NonCancellable`；建房/重连必电平触发全量快照。

## 4. 下阶段协作待办（进入协议冻结与验证）
1. 与 `@protocol-qa-lead`、`@hardware-lead`、`@glasses-lead` 联合冻结 Wire Protocol v1（LAN / BLE / ≤48B HUD 字节布局）与 Golden Wire Fixtures。
2. 验收对齐 Gate 1（36 节点射频，P95 受击→HUD `<150 ms`）与 Gate 3（Mock 定位 100% 拦截、隔墙复活 0%、国产机锁屏 60 min 0 杀进程）。
