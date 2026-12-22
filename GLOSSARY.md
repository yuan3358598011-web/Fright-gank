# HoloSkirmish

现实增强模拟枪战系统：通过非致命编码红外脉冲、随身传感中枢、手机本地联机与轻量化战术视觉 HUD，将现实场地转化为可规则化对战的半虚拟战场。

## Language

### 参战主体与装备

**Combatant（参战席位）**:
单场 **Match** 中的一名独立参战玩家实体，持有生命状态、弹药余量与阵营归属。
_Avoid_: PlayerAccount, User, 设备

**Blaster（发射器）**:
由 **Combatant** 持握的非致命编码红外发射设备，单场 **Match** 内与一名 **Combatant** 一对一锁定，局间可自由换绑。
_Avoid_: 枪, 真枪, 仿真枪, Tagger

**HitRig（受击中枢）**:
由 **Combatant** 穿戴的红外传感与本地仲裁中枢（主要为轻胸挂传感中枢，头盔节点为 Tier-1 可选进阶套件），负责接收红外脉冲、执行本地锁枪与驱动阵亡红晕，单场 **Match** 内与一名 **Combatant** 一对一锁定。
_Avoid_: 背心, 接收器, 衣服

**TacticalHud（战术视觉 HUD）**:
面向 **Combatant** 自身的单层极简 2D 信息与阵亡红晕呈现层（Tier-0 为手机虚拟屏，Tier-1 为 100% 无源防雾单层护目镜+盔檐/帽檐红晕，Tier-2 为无弹丸单层平面波导+防风片或护目镜上框 0.39" 单眼棱镜），严禁展示他人信息或地图。
_Avoid_: AR眼镜, 提词镜, 头顶血条

### 对局与空间

**Match（对局）**:
由一台 **MatchHost** 手机主持、6–8 名 **Combatant** 在同一 **Arena** 内按冻结规则进行的本地对战会话。
_Avoid_: Room, Game, 房间

**MatchHost（对局主机）**:
负责建房、同步规则、分发 **Arena** 矢量边界与赛后仲裁结算的权威手机节点。
_Avoid_: Server, 云服务器

**Arena（战场边界）**:
开战前在地图上划定的多边形有效作战区域；**Combatant** 越出后触发手机与 **TacticalHud** 双端倒计时提醒。
_Avoid_: 地图, 电子围栏

**SpawnZone（出生点 / 重生区）**:
**Arena** 内供阵亡 **Combatant** 返回并完成复活倒计时的指定区域（室外为地理圆圈，室内为 **HoloBeacon** 双因子区）；倒计时期间离开 **SpawnZone** 则暂停计时，必须在圈内读完最后 1 秒方可解除红幕并解锁 **Blaster**。
_Avoid_: 复活点, 基地

**HoloBeacon（物理信标）**:
部署于场地关键位置的低成本便携硬件节点，用于在无 GPS 的室内或树荫漂移区提供 **SpawnZone** 双因子复活认证或禁区提示。
_Avoid_: 图腾, 基站

### 战斗事件与保护规则

**Hit（命中）**:
**HitRig** 接收到合法编码红外脉冲并校验通过后在本地即时生效的受击事件，由 **HitRig** 立即扣血并在恢复网络后同步至 **MatchHost** 审计记分。
_Avoid_: 打中, 伤害请求

**Elimination（淘汰 / 阵亡）**:
**Combatant** 生命值归零的状态跃迁，由 **HitRig** 本地即时锁定 **Blaster** 并在 **TacticalHud** 触发阵亡红幕与返程提示，直至返回 **SpawnZone** 完成复活倒计时（返程途中越界豁免）。
_Avoid_: 死亡, 阵亡确认

**SpawnProtection（复活保护）**:
**Combatant** 在 **SpawnZone** 完成复活后获得的 3 秒短暂无敌窗口，用于防止敌方堵点刷分；一旦 **Combatant** 主动扣动 **Blaster** 开火，该保护立即提前终止（触发 `SHOT_FIRED` 事件）。
_Avoid_: 无敌时间, 出生无敌

### 核心架构与合规治理词条

**SelfAmmoHudPolicy（自身残弹显示策略）**:
对局规则控制策略（`HIDE_ALL / SHOW_COUNT / SHOW_COUNT_LOW_WARN`），决定眼镜或 App 是否在战中显示自身残弹（广播协议物理剔除一切他人的残弹字段）。

**OutOfBounds / OobGrace（越界判定与宽限期）**:
**Combatant** 离开 **Arena** 后的合规判定与倒计时宽限（默认 10 秒），宽限耗尽时**触发锁枪（`RULE_LOCKED`）**而非强制淘汰。

**GearTamper（装备篡改 / 拔线报警）**:
当头盔节点、胸挂 Hub 或战术外设遭遇非法拔线、物理开盖或离线超过 2 秒时触发的安全锁枪报警。

**HoloTagFrame / MatchSalt（光电物理帧与对局盐值）**:
遵循 `HoloTag-v2.1` 规范的 28-bit 编码红外脉冲帧，结合每局动态盐值防止录制重放与跨局串扰。

**EmitterPowerTier（发射器功率档位）**:
红外二极管的三档发射功率控制（室内 18 mA / 室内逆光长廊中档 80 mA / 强光远距 800 mA），用于匹配不同场地与防止近距跳弹。

**AuditEvent / Outbox（审计事件与离线缓存箱）**:
**HitRig** 本地维护的单调 `eventSeq(u16)` 环形缓存与 `mac32` 签名离线队列，保障断网重连后的防篡改审计上报。

**DeathOverlay / RedHalo（阵亡遮罩与物理红晕）**:
玩家阵亡时在 **TacticalHud** 显示的阻断性红幕提示与头盔/帽檐专属物理红光指示。
