package com.holoskirmish.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.holoskirmish.core.ports.*

sealed class PendingAction {
    object Host : PendingAction()
    data class Join(val uri: String) : PendingAction()
}

@Composable
fun MatchLobbyScreen(
    transportKind: GearTransportKind,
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
                    null -> {}
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF121218))
            .verticalScroll(scrollState)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Text(
            text = "HoloSkirmish MVP-0 战术大厅",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        // VPN Conflict Warning Bar if active
        if (networkPreflight?.vpnActive == true) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF332B00)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "⚠️ 检测到 VPN 活动，可能导致局域网对局联机延迟或包路由冲突", color = Color.Yellow, fontSize = 13.sp)
                }
            }
        }

        // 1. Network Preflight Health Card & Indoor/Outdoor Switch
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E28)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "📡 D1-A 频段与网络体检", color = Color.Cyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = if (isOutdoor) "环境模式: 户外 (Outdoor)" else "环境模式: 室内 (Indoor)", color = Color.White, fontSize = 13.sp)
                    Switch(
                        checked = isOutdoor,
                        onCheckedChange = onToggleOutdoor
                    )
                }

                if (networkPreflight != null) {
                    val statusColor = if (isBlocked) Color.Red else Color.Green
                    Text(text = "状态: ${networkPreflight.verdict}", color = statusColor, fontWeight = FontWeight.SemiBold)
                    Text(text = networkPreflight.message, color = Color.LightGray, fontSize = 13.sp)

                    if (needsDisclaimer) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Checkbox(
                                checked = outdoorDisclaimerChecked,
                                onCheckedChange = { outdoorDisclaimerChecked = it }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "我已确认户外 36-48 信道免责及合规使用", color = Color.White, fontSize = 13.sp)
                        }
                    }
                } else {
                    Text(text = "正在检测局域网与无线频段...", color = Color.Gray, fontSize = 13.sp)
                }
            }
        }

        // 2. Transport Switcher & Simulator / BLE Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E28)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = "🔗 装备链路适配器 (Gear Link)", color = Color.Cyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TransportButton("USB-CDC", transportKind == GearTransportKind.USB_CDC) {
                        onSelectTransport(GearTransportKind.USB_CDC)
                    }
                    TransportButton("BLE", transportKind == GearTransportKind.BLE_GATT) {
                        onSelectTransport(GearTransportKind.BLE_GATT)
                    }
                    TransportButton("Fake 模拟", transportKind == GearTransportKind.FAKE_SIMULATOR) {
                        onSelectTransport(GearTransportKind.FAKE_SIMULATOR)
                    }
                }

                if (transportKind == GearTransportKind.FAKE_SIMULATOR) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "🎮 模拟发射器快捷调试板 (Fake Blaster)", color = Color.Yellow, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(onClick = onSimulateFire, modifier = Modifier.weight(1.0f)) { Text("开火") }
                        Button(onClick = onSimulateHit, modifier = Modifier.weight(1.0f)) { Text("受击") }
                        Button(onClick = onSimulateReload, modifier = Modifier.weight(1.0f)) { Text("换弹") }
                        Button(onClick = onSimulateUnplug, modifier = Modifier.weight(1.0f)) { Text("拔线") }
                    }
                }

                if (transportKind == GearTransportKind.BLE_GATT) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "🦷 BLE 装备连接与扫描", color = Color.Cyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedTextField(
                        value = bleAddressInput,
                        onValueChange = onBleAddressChanged,
                        label = { Text("BLE 装备 MAC 地址 (如 AA:BB:CC:DD:EE:FF)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onScanBle,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3F51B5))
                    ) {
                        Text("扫描附近装备 (Scan Gear)")
                    }
                    if (discoveredBleDevices.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = "发现的 BLE 装备列表:", color = Color.LightGray, fontSize = 12.sp)
                        for ((devName, devMac) in discoveredBleDevices) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "$devName ($devMac)", color = Color.White, fontSize = 12.sp)
                                Button(
                                    onClick = { onSelectBleDevice(devMac) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF009688))
                                ) {
                                    Text("选用", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Ammo Policy 3-Tier Switcher
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E28)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "🎯 自身残弹 HUD 策略 (SelfAmmoHudPolicy)", color = Color.Cyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PolicyButton("HIDE_ALL", ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL) {
                        onChangeAmmoPolicy(SelfAmmoHudPolicy.HIDE_ALL)
                    }
                    PolicyButton("SHOW_COUNT", ammoPolicy == SelfAmmoHudPolicy.SHOW_COUNT) {
                        onChangeAmmoPolicy(SelfAmmoHudPolicy.SHOW_COUNT)
                    }
                    PolicyButton("WARN", ammoPolicy == SelfAmmoHudPolicy.SHOW_COUNT_LOW_WARN) {
                        onChangeAmmoPolicy(SelfAmmoHudPolicy.SHOW_COUNT_LOW_WARN)
                    }
                }
            }
        }

        // 4. Host & Join Controls with Discovered Hosts
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E28)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text = "🏠 战局托管与加入", color = Color.Cyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)

                Button(
                    onClick = {
                        pendingAction = PendingAction.Host
                        showComplianceDialog = true
                    },
                    enabled = actionEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B0FF))
                ) {
                    Text("一键创建战局 (Host Match)", fontWeight = FontWeight.Bold)
                }

                if (!hostedJoinUri.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = "房主托管加入 URI (可点击复制):", color = Color.LightGray, fontSize = 12.sp)
                    SelectionContainer {
                        Text(text = hostedJoinUri, color = Color.Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = Color.DarkGray)

                if (discoveredHosts.isNotEmpty()) {
                    Text(text = "📡 局域网发现的战局列表:", color = Color.Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    for (host in discoveredHosts) {
                        val uri = "holo://join?ip=${host.hostAddress}&port=${host.tcpPort}&token=${host.token}"
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A38)),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(text = host.hostName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(text = "${host.hostAddress}:${host.tcpPort}", color = Color.Gray, fontSize = 12.sp)
                                }
                                Button(
                                    onClick = {
                                        pendingAction = PendingAction.Join(uri)
                                        showComplianceDialog = true
                                    },
                                    enabled = actionEnabled,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                                ) {
                                    Text("一键加入", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = Color.DarkGray)
                }

                OutlinedTextField(
                    value = joinUriInput,
                    onValueChange = { joinUriInput = it },
                    label = { Text("输入加入 URI (如 holo://join?ip=192.168.1.10&port=17501&token=mvp0-token)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Button(
                    onClick = {
                        if (joinUriInput.isNotBlank()) {
                            pendingAction = PendingAction.Join(joinUriInput)
                            showComplianceDialog = true
                        }
                    },
                    enabled = actionEnabled && joinUriInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                ) {
                    Text("同 Wi-Fi 一键加入战局 (Join)", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 5. Enter Tactical HUD Screen Button
        Button(
            onClick = onOpenHud,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252))
        ) {
            Text("进入全屏战术 HUD 屏 (TacticalHudScreen)", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TransportButton(text: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.height(36.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Color.Cyan else Color.DarkGray,
            contentColor = if (selected) Color.Black else Color.White
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PolicyButton(text: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.height(36.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Color.Magenta else Color.DarkGray,
            contentColor = if (selected) Color.White else Color.LightGray
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text = text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
