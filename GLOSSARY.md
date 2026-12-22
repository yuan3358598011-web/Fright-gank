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
由 **Combatant** 穿戴的红外传感与本地仲裁中枢（如胸挂 + 头盔传感节点），负责接收红外脉冲、执行本地锁枪与驱动阵亡红晕，单场 **Match** 内与一名 **Combatant** 一对一锁定。
_Avoid_: 背心, 接收器, 衣服

**TacticalHud（战术视觉 HUD）**:
面向 **Combatant** 自身的单层极简 2D 信息与阵亡红晕呈现层（Tier-0 为手机虚拟屏，Tier-1 为单层防雾战术护目镜+内框红晕，Tier-2 为头盔下拉面罩/单眼微型棱镜），严禁展示他人信息或地图。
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
**Combatant** 生命值归零的状态跃迁，由 **HitRig** 本地即时锁定 **Blaster** 并在 **TacticalHud** 触发阵亡红幕与返程提示，直至返回 **SpawnZone** 完成复活倒计时。
_Avoid_: 死亡, 阵亡确认

**SpawnProtection（复活保护）**:
**Combatant** 在 **SpawnZone** 完成复活后获得的 3 秒短暂无敌窗口，用于防止敌方堵点刷分；一旦 **Combatant** 主动扣动 **Blaster** 开火，该保护立即提前终止。
_Avoid_: 无敌时间, 出生无敌
