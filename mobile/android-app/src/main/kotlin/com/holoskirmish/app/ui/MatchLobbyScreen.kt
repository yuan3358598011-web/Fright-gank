package com.holoskirmish.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.holoskirmish.app.ui.components.*
import com.holoskirmish.app.ui.icons.HoloIcons
import com.holoskirmish.app.ui.theme.HoloColors
import com.holoskirmish.core.ports.*

sealed class PendingAction {
    object Host : PendingAction()
    data class Join(val uri: String) : PendingAction()
    object Solo : PendingAction()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchLobbyScreen(
    transportKind: GearTransportKind,
    selectedTransportTab: GearTransportKind = transportKind,
    ammoPolicy: SelfAmmoHudPolicy,
    networkPreflight: NetworkPreflightReport?,
    isOutdoor: Boolean,
    onToggleOutdoor: (Boolean) -> Unit,
    hostedJoinUri: String?,
    discoveredHosts: List<LanDiscoveredHost>,
    bleAddressInput: String,
    onBleAddressChanged: (String) -> Unit,
    discoveredBleDevices: List<Pair<String, String>>,
    onScanBle: () -> Unit,
    onSelectBleDevice: (String) -> Unit,
    onSelectTransport: (GearTransportKind) -> Unit,
    onChangeAmmoPolicy: (SelfAmmoHudPolicy) -> Unit,
    onHostMatch: () -> Unit,
    onJoinMatch: (String) -> Unit,
    onStartSoloPractice: () -> Unit,
    onSimulateFire: () -> Unit,
    onSimulateHit: () -> Unit,
    onSimulateReload: () -> Unit,
    onSimulateUnplug: () -> Unit,
    onOpenHud: () -> Unit,
    modifier: Modifier = Modifier
) {
    var joinUriInput by remember { mutableStateOf("") }
    var outdoorDisclaimerChecked by remember { mutableStateOf(false) }
    var showComplianceDialog by remember { mutableStateOf(false) }
    var showPiplDialog by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<PendingAction?>(null) }

    val scrollState = rememberScrollState()

    val isBlocked = networkPreflight?.verdict == NetworkPreflightVerdict.BLOCK_24G_MULTIPLAYER ||
            networkPreflight?.verdict == NetworkPreflightVerdict.BLOCK_OUTDOOR_DFS_CH52_64
    val needsDisclaimer = networkPreflight?.verdict == NetworkPreflightVerdict.WARN_OUTDOOR_CH36_48_DISCLAIMER
    val actionEnabled = !isBlocked && (!needsDisclaimer || outdoorDisclaimerChecked)

    if (showComplianceDialog) {
        ClosedVenueComplianceDialog(
            onDismiss = {
                showComplianceDialog = false
                pendingAction = null
            },
            onConfirm = {
                showComplianceDialog = false
                showPiplDialog = true
            }
        )
    }

    if (showPiplDialog) {
        PiplLocationPrivacyDialog(
            onDismiss = {
                showPiplDialog = false
                pendingAction = null
            },
            onConfirm = {
                showPiplDialog = false
                val act = pendingAction
                pendingAction = null
                when (act) {
                    is PendingAction.Host -> onHostMatch()
                    is PendingAction.Join -> onJoinMatch(act.uri)
                    is PendingAction.Solo -> onStartSoloPractice()
                    null -> {}
                }
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = HoloColors.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(imageVector = HoloIcons.Crosshair, contentDescription = null, tint = HoloColors.TacticalGreen, modifier = Modifier.size(22.dp))
                        Text(text = "HoloSkirmish 战术大厅", color = HoloColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    val statusText = when (transportKind) {
                        GearTransportKind.USB_CDC -> "USB"
                        GearTransportKind.BLE_GATT -> "BLE"
                        GearTransportKind.FAKE_SIMULATOR -> "模拟"
                        GearTransportKind.DISCONNECTED -> "断连"
                    }
                    val statusColor = if (transportKind == GearTransportKind.DISCONNECTED) HoloColors.TextMuted else HoloColors.TacticalGreen
                    TacticalStatusPill(
                        icon = when (transportKind) {
                            GearTransportKind.USB_CDC -> HoloIcons.Usb
                            GearTransportKind.BLE_GATT -> HoloIcons.Bluetooth
                            GearTransportKind.FAKE_SIMULATOR -> HoloIcons.Gamepad
                            GearTransportKind.DISCONNECTED -> HoloIcons.ShieldAlert
                        },
                        text = statusText,
                        color = statusColor,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = HoloColors.SurfaceCard)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // PROMINENT PROMOTION CARD: Solo Quick Practice
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = HoloColors.SurfaceElevated,
                border = BorderStroke(1.dp, HoloColors.TacticalGreen)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TacticalSectionHeader(icon = HoloIcons.Play, title = "单机免建房快速试玩", accentColor = HoloColors.TacticalGreen)
                    Text(text = "无需组网与实体装备，即刻进入全功能战术 HUD 屏进行单人试射与判定演练。", color = HoloColors.TextSecondary, fontSize = 13.sp)
                    Button(
                        onClick = {
                            pendingAction = PendingAction.Solo
                            showComplianceDialog = true
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HoloColors.TacticalGreen, contentColor = HoloColors.BgCanvas)
                    ) {
                        Icon(imageVector = HoloIcons.Play, contentDescription = null, tint = HoloColors.BgCanvas, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "单机极速演练 (Solo Practice)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }

            // VPN Warning Bar if active
            if (networkPreflight?.vpnActive == true) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = HoloColors.SurfaceCard,
                    border = BorderStroke(1.dp, HoloColors.AlertAmber)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(imageVector = HoloIcons.Warning, contentDescription = null, tint = HoloColors.AlertAmber, modifier = Modifier.size(18.dp))
                        Text(text = "检测到 VPN 活动，可能导致局域网对局联机延迟或包路由冲突", color = HoloColors.AlertAmber, fontSize = 12.sp)
                    }
                }
            }

            // 1. Network Preflight Health Card & Indoor/Outdoor Switch
            TacticalCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TacticalSectionHeader(icon = HoloIcons.Wifi, title = "D1-A 频段与网络体检", accentColor = HoloColors.TacticalCyan)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = if (isOutdoor) "环境模式: 户外 (Outdoor)" else "环境模式: 室内 (Indoor)", color = HoloColors.TextPrimary, fontSize = 13.sp)
                        Switch(
                            checked = isOutdoor,
                            onCheckedChange = onToggleOutdoor,
                            colors = SwitchDefaults.colors(checkedThumbColor = HoloColors.TacticalGreen, checkedTrackColor = HoloColors.SurfaceElevated)
                        )
                    }

                    if (networkPreflight != null) {
                        val statusColor = if (isBlocked) HoloColors.DangerCrimson else HoloColors.TacticalGreen
                        Text(text = "状态: ${networkPreflight.verdict}", color = statusColor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(text = networkPreflight.message, color = HoloColors.TextSecondary, fontSize = 12.sp)

                        if (needsDisclaimer) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Checkbox(
                                    checked = outdoorDisclaimerChecked,
                                    onCheckedChange = { outdoorDisclaimerChecked = it },
                                    colors = CheckboxDefaults.colors(checkedColor = HoloColors.TacticalGreen)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = "我已确认户外 36-48 信道免责及合规使用", color = HoloColors.TextPrimary, fontSize = 12.sp)
                            }
                        }
                    } else {
                        Text(text = "正在检测局域网与无线频段...", color = HoloColors.TextMuted, fontSize = 12.sp)
                    }
                }
            }

            // 2. Transport Switcher & Simulator / BLE Controls
            TacticalCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TacticalSectionHeader(icon = HoloIcons.Usb, title = "装备链路适配器 (Gear Link)", accentColor = HoloColors.TacticalCyan)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TacticalSegmentItem(
                            label = "USB-CDC",
                            selected = selectedTransportTab == GearTransportKind.USB_CDC,
                            accentColor = HoloColors.TacticalCyan,
                            icon = HoloIcons.Usb,
                            onClick = { onSelectTransport(GearTransportKind.USB_CDC) },
                            modifier = Modifier.weight(1f)
                        )
                        TacticalSegmentItem(
                            label = "BLE",
                            selected = selectedTransportTab == GearTransportKind.BLE_GATT,
                            accentColor = HoloColors.TacticalCyan,
                            icon = HoloIcons.Bluetooth,
                            onClick = { onSelectTransport(GearTransportKind.BLE_GATT) },
                            modifier = Modifier.weight(1f)
                        )
                        TacticalSegmentItem(
                            label = "模拟",
                            selected = selectedTransportTab == GearTransportKind.FAKE_SIMULATOR,
                            accentColor = HoloColors.TacticalCyan,
                            icon = HoloIcons.Gamepad,
                            onClick = { onSelectTransport(GearTransportKind.FAKE_SIMULATOR) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (selectedTransportTab == GearTransportKind.FAKE_SIMULATOR) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = "模拟发射器快捷调试板", color = HoloColors.AlertAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(onClick = onSimulateFire, modifier = Modifier.weight(1f).height(36.dp), colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.TacticalGreen), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) { Text("开火", fontSize = 12.sp, maxLines = 1) }
                            Button(onClick = onSimulateHit, modifier = Modifier.weight(1f).height(36.dp), colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.DangerCrimson), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) { Text("受击", fontSize = 12.sp, maxLines = 1) }
                            Button(onClick = onSimulateReload, modifier = Modifier.weight(1f).height(36.dp), colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.AlertAmber), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) { Text("换弹", fontSize = 12.sp, maxLines = 1) }
                            Button(onClick = onSimulateUnplug, modifier = Modifier.weight(1f).height(36.dp), colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.TextSecondary), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) { Text("拔线", fontSize = 12.sp, maxLines = 1) }
                        }
                    }

                    if (selectedTransportTab == GearTransportKind.BLE_GATT) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = "BLE 装备连接与扫描", color = HoloColors.TacticalCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        OutlinedTextField(
                            value = bleAddressInput,
                            onValueChange = onBleAddressChanged,
                            label = { Text("BLE 装备 MAC 地址 (AA:BB:CC:DD:EE:FF)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            colors = tacticalTextFieldColors()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Button(
                            onClick = onScanBle,
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.TacticalCyan)
                        ) {
                            Text("扫描附近装备 (Scan Gear)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        if (discoveredBleDevices.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = "发现的 BLE 装备列表:", color = HoloColors.TextSecondary, fontSize = 12.sp)
                            for ((devName, devMac) in discoveredBleDevices) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = "$devName ($devMac)", color = HoloColors.TextPrimary, fontSize = 12.sp)
                                    Button(
                                        onClick = { onSelectBleDevice(devMac) },
                                        colors = ButtonDefaults.buttonColors(containerColor = HoloColors.TacticalGreen, contentColor = HoloColors.BgCanvas),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("选用", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Ammo Policy 3-Tier Switcher
            TacticalCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TacticalSectionHeader(icon = HoloIcons.AmmoBox, title = "自身残弹 HUD 策略", accentColor = HoloColors.TacticalCyan)
                    Text(
                        text = "HIDE_ALL 零残弹显示 | SHOW 仅己见计数 | WARN 低弹高亮",
                        color = HoloColors.TextMuted,
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TacticalSegmentItem(
                            label = "隐藏",
                            selected = ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL,
                            accentColor = HoloColors.TacticalGreen,
                            onClick = { onChangeAmmoPolicy(SelfAmmoHudPolicy.HIDE_ALL) },
                            modifier = Modifier.weight(1f)
                        )
                        TacticalSegmentItem(
                            label = "计数",
                            selected = ammoPolicy == SelfAmmoHudPolicy.SHOW_COUNT,
                            accentColor = HoloColors.TacticalGreen,
                            onClick = { onChangeAmmoPolicy(SelfAmmoHudPolicy.SHOW_COUNT) },
                            modifier = Modifier.weight(1f)
                        )
                        TacticalSegmentItem(
                            label = "低弹警",
                            selected = ammoPolicy == SelfAmmoHudPolicy.SHOW_COUNT_LOW_WARN,
                            accentColor = HoloColors.TacticalGreen,
                            onClick = { onChangeAmmoPolicy(SelfAmmoHudPolicy.SHOW_COUNT_LOW_WARN) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Host & Join Controls with Discovered Hosts
            TacticalCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TacticalSectionHeader(icon = HoloIcons.Users, title = "战局托管与局域网联机", accentColor = HoloColors.TacticalCyan)

                    Button(
                        onClick = {
                            pendingAction = PendingAction.Host
                            showComplianceDialog = true
                        },
                        enabled = actionEnabled,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HoloColors.TacticalCyan, contentColor = HoloColors.BgCanvas)
                    ) {
                        Icon(imageVector = HoloIcons.QrLink, contentDescription = null, tint = HoloColors.BgCanvas, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "一键创建战局 (Host Match)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }

                    if (!hostedJoinUri.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = "房主托管加入 URI (可点击复制):", color = HoloColors.TextSecondary, fontSize = 12.sp)
                        SelectionContainer {
                            Text(text = hostedJoinUri, color = HoloColors.TacticalGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(color = HoloColors.BorderSubtle)

                    if (discoveredHosts.isNotEmpty()) {
                        Text(text = "局域网发现的战局列表:", color = HoloColors.TacticalCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        for (host in discoveredHosts) {
                            val uri = "holo://join?ip=${host.hostAddress}&port=${host.tcpPort}&token=${host.token}"
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = HoloColors.SurfaceElevated,
                                border = BorderStroke(1.dp, HoloColors.BorderSubtle)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(text = host.hostName, color = HoloColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(text = "${host.hostAddress}:${host.tcpPort}", color = HoloColors.TextSecondary, fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = {
                                            pendingAction = PendingAction.Join(uri)
                                            showComplianceDialog = true
                                        },
                                        enabled = actionEnabled,
                                        colors = ButtonDefaults.buttonColors(containerColor = HoloColors.TacticalGreen, contentColor = HoloColors.BgCanvas),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(text = "一键加入", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = HoloColors.BorderSubtle)
                    }

                    OutlinedTextField(
                        value = joinUriInput,
                        onValueChange = { joinUriInput = it },
                        label = { Text("输入加入 URI (holo://join?ip=...)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = tacticalTextFieldColors()
                    )

                    Button(
                        onClick = {
                            if (joinUriInput.isNotBlank()) {
                                pendingAction = PendingAction.Join(joinUriInput)
                                showComplianceDialog = true
                            }
                        },
                        enabled = actionEnabled && joinUriInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HoloColors.TacticalGreen, contentColor = HoloColors.BgCanvas)
                    ) {
                        Text(text = "同 Wi-Fi 一键加入战局 (Join)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }

            // 5. Enter Tactical HUD Screen Button
            Button(
                onClick = onOpenHud,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.DangerCrimson),
                border = BorderStroke(1.dp, HoloColors.DangerCrimson)
            ) {
                Icon(imageVector = HoloIcons.Goggles, contentDescription = null, tint = HoloColors.DangerCrimson, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "进入全屏战术 HUD 屏 (TacticalHudScreen)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
