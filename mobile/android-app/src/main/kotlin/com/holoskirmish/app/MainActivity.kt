package com.holoskirmish.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.holoskirmish.app.gear.BleGearScanner
import com.holoskirmish.app.gear.FakeGearLinkAdapter
import com.holoskirmish.app.gear.SwitchableGearLinkPort
import com.holoskirmish.app.gear.UsbCdcGearLinkAdapter
import com.holoskirmish.app.hud.PhoneTacticalHudAdapter
import com.holoskirmish.app.hud.TacticalHudScreen
import com.holoskirmish.app.lan.AndroidLanDiscovery
import com.holoskirmish.app.lan.AndroidNetworkPreflightProbe
import com.holoskirmish.app.lan.LanJoinUri
import com.holoskirmish.app.service.HostScreenKeepAliveHelper
import com.holoskirmish.app.service.MatchKeepAliveService
import com.holoskirmish.app.ui.MatchLobbyScreen
import com.holoskirmish.app.ui.theme.HoloTheme
import com.holoskirmish.core.data.MatchSessionRepository
import com.holoskirmish.core.ports.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val repository: MatchSessionRepository by inject()
    private val gearLink: SwitchableGearLinkPort by inject()
    private val fakeGear: FakeGearLinkAdapter by inject()
    private val hudAdapter: PhoneTacticalHudAdapter by inject()
    private val preflightProbe: AndroidNetworkPreflightProbe by inject()
    private val lanDiscovery: AndroidLanDiscovery by inject()
    private val bleScanner: BleGearScanner by inject()

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        checkAndRequestPermissions()

        setContent {
            HoloTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val coroutineScope = rememberCoroutineScope()
                    val transportKind by gearLink.transportKind.collectAsState()
                    val decodedHud by hudAdapter.decodedHud.collectAsState()
                    val bleDevices by bleScanner.devices.collectAsState()

                    var selectedAmmoPolicy by remember { mutableStateOf(SelfAmmoHudPolicy.SHOW_COUNT) }
                    var selectedTransportTab by remember { mutableStateOf(GearTransportKind.FAKE_SIMULATOR) }
                    var showHudScreen by remember { mutableStateOf(false) }
                    var isOutdoor by remember { mutableStateOf(false) }
                    var hostedJoinUri by remember { mutableStateOf<String?>(null) }
                    var discoveredHosts by remember { mutableStateOf<List<LanDiscoveredHost>>(emptyList()) }
                    var bleAddressInput by remember { mutableStateOf("") }

                    var preflightReport by remember {
                        mutableStateOf(
                            preflightProbe.probeAndEvaluate(
                                peerCount = 2,
                                isOutdoor = isOutdoor,
                                mvp0SingleBoardMode = true
                            )
                        )
                    }

                    // Collect LAN discovered hosts
                    LaunchedEffect(Unit) {
                        try {
                            lanDiscovery.discoverHosts().collectLatest { hosts ->
                                discoveredHosts = hosts
                            }
                        } catch (_: Exception) {}
                    }

                    val startSoloPracticeAction: () -> Unit = {
                        selectedTransportTab = GearTransportKind.FAKE_SIMULATOR
                        gearLink.switchToFake()
                        HostScreenKeepAliveHelper.keepScreenOnOnly(window)
                        startKeepAliveService()
                        coroutineScope.launch {
                            val rules = MatchRules(
                                matchId = "solo-practice",
                                matchSalt = MatchSalt(1),
                                ammoPolicy = selectedAmmoPolicy,
                                mvp0SingleBoardMode = true
                            )
                            repository.startSoloPractice(
                                rules = rules,
                                selfId = CombatantId(1),
                                callsign = "Solo-1",
                                teamId = TeamId(1)
                            )
                            showHudScreen = true
                        }
                    }

                    if (showHudScreen) {
                        TacticalHudScreen(
                            hudModel = decodedHud,
                            transportKind = transportKind,
                            onExitHud = {
                                HostScreenKeepAliveHelper.clearKeepAlive(window)
                                showHudScreen = false
                            },
                            onStartSoloPractice = startSoloPracticeAction,
                            onSimulateFire = { coroutineScope.launch { fakeGear.simulateShotFired() } },
                            onSimulateHit = { coroutineScope.launch { fakeGear.simulateIncomingHit() } },
                            onSimulateReload = { coroutineScope.launch { fakeGear.simulateReload() } },
                            onSimulateUnplug = { coroutineScope.launch { fakeGear.simulateTamper(1) } },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        MatchLobbyScreen(
                            transportKind = transportKind,
                            selectedTransportTab = selectedTransportTab,
                            ammoPolicy = selectedAmmoPolicy,
                            networkPreflight = preflightReport,
                            isOutdoor = isOutdoor,
                            onToggleOutdoor = { outdoor ->
                                isOutdoor = outdoor
                                preflightReport = preflightProbe.probeAndEvaluate(
                                    peerCount = 2,
                                    isOutdoor = isOutdoor,
                                    mvp0SingleBoardMode = true
                                )
                            },
                            hostedJoinUri = hostedJoinUri,
                            discoveredHosts = discoveredHosts,
                            bleAddressInput = bleAddressInput,
                            onBleAddressChanged = { bleAddressInput = it },
                            discoveredBleDevices = bleDevices.map { it.name to it.address },
                            onScanBle = {
                                try {
                                    bleScanner.startScan()
                                } catch (_: Exception) {}
                            },
                            onSelectBleDevice = { mac ->
                                selectedTransportTab = GearTransportKind.BLE_GATT
                                bleAddressInput = mac
                                gearLink.switchToBle(mac)
                            },
                            onSelectTransport = { kind ->
                                selectedTransportTab = kind
                                when (kind) {
                                    GearTransportKind.FAKE_SIMULATOR -> gearLink.switchToFake()
                                    GearTransportKind.USB_CDC -> handleUsbSelection(null)
                                    GearTransportKind.BLE_GATT -> {
                                        if (bleAddressInput.isNotBlank()) {
                                            gearLink.switchToBle(bleAddressInput.trim())
                                        } else {
                                            try {
                                                bleScanner.startScan()
                                            } catch (_: Exception) {}
                                        }
                                    }
                                    GearTransportKind.DISCONNECTED -> coroutineScope.launch { gearLink.disconnect() }
                                }
                            },
                            onChangeAmmoPolicy = { policy -> selectedAmmoPolicy = policy },
                            onHostMatch = {
                                preflightReport = preflightProbe.probeAndEvaluate(
                                    peerCount = 2,
                                    isOutdoor = isOutdoor,
                                    mvp0SingleBoardMode = true
                                )
                                HostScreenKeepAliveHelper.applyKeepAlive(window)
                                startKeepAliveService()
                                coroutineScope.launch {
                                    val rules = MatchRules(
                                        matchId = "mvp0-local",
                                        matchSalt = MatchSalt(1),
                                        ammoPolicy = selectedAmmoPolicy,
                                        mvp0SingleBoardMode = true
                                    )
                                    val actualPort = repository.startHosting(
                                        matchId = rules.matchId,
                                        hostName = "MVP0-Host",
                                        token = "mvp0-token",
                                        rules = rules,
                                        selfId = CombatantId(1),
                                        callsign = "Alpha-1",
                                        teamId = TeamId(1)
                                    )
                                    val ip = getLocalIpv4Address()
                                    registerNsdService("MVP0-Host", actualPort)
                                    hostedJoinUri = LanJoinUri.encode(
                                        com.holoskirmish.app.lan.LanJoinUriModel(
                                            ip = ip,
                                            port = actualPort,
                                            token = "mvp0-token",
                                            name = "MVP0-Host"
                                        )
                                    )
                                }
                            },
                            onJoinMatch = { rawUri ->
                                val parsed = LanJoinUri.decode(rawUri)
                                if (parsed != null) {
                                    startKeepAliveService()
                                    coroutineScope.launch {
                                        val ok = repository.joinMatch(
                                            address = parsed.ip,
                                            tcpPort = parsed.port,
                                            token = parsed.token,
                                            selfId = CombatantId(2),
                                            callsign = "Bravo-2",
                                            teamId = TeamId(2)
                                        )
                                        if (ok) showHudScreen = true
                                    }
                                }
                            },
                            onStartSoloPractice = startSoloPracticeAction,
                            onSimulateFire = {
                                coroutineScope.launch { fakeGear.simulateShotFired() }
                            },
                            onSimulateHit = {
                                coroutineScope.launch { fakeGear.simulateIncomingHit() }
                            },
                            onSimulateReload = {
                                coroutineScope.launch { fakeGear.simulateReload() }
                            },
                            onSimulateUnplug = {
                                coroutineScope.launch { fakeGear.simulateTamper(1) }
                            },
                            onOpenHud = { showHudScreen = true }
                        )
                    }
                }
            }
        }
    }

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(android.Manifest.permission.BLUETOOTH_SCAN)
            permissions.add(android.Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        if (permissions.isNotEmpty()) {
            requestPermissionsLauncher.launch(permissions.toTypedArray())
        }
    }

    private fun handleUsbSelection(targetPath: String?) {
        val usbManager = getSystemService(Context.USB_SERVICE) as? android.hardware.usb.UsbManager
        val device = usbManager?.deviceList?.values?.firstOrNull { dev ->
            targetPath == null || dev.deviceName == targetPath
        } ?: usbManager?.deviceList?.values?.firstOrNull()

        if (usbManager != null && device != null) {
            if (!usbManager.hasPermission(device)) {
                UsbCdcGearLinkAdapter.requestPermission(this, usbManager, device)
            }
            gearLink.switchToUsb(device.deviceName)
        } else {
            gearLink.switchToUsb(null)
        }
    }

    private fun getLocalIpv4Address(): String {
        try {
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val intf = interfaces.nextElement()
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is java.net.Inet4Address) {
                        return addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
        } catch (_: Exception) {}
        return "127.0.0.1"
    }

    private fun registerNsdService(matchName: String, port: Int) {
        try {
            val nsdManager = getSystemService(Context.NSD_SERVICE) as? android.net.nsd.NsdManager
            val serviceInfo = android.net.nsd.NsdServiceInfo().apply {
                this.serviceName = matchName
                this.serviceType = "_holoskirmish._tcp"
                setPort(port)
            }
            nsdManager?.registerService(serviceInfo, android.net.nsd.NsdManager.PROTOCOL_DNS_SD, object : android.net.nsd.NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: android.net.nsd.NsdServiceInfo) {}
                override fun onRegistrationFailed(serviceInfo: android.net.nsd.NsdServiceInfo, errorCode: Int) {}
                override fun onServiceUnregistered(info: android.net.nsd.NsdServiceInfo) {}
                override fun onUnregistrationFailed(serviceInfo: android.net.nsd.NsdServiceInfo, errorCode: Int) {}
            })
        } catch (_: Exception) {}
    }

    private fun startKeepAliveService() {
        val intent = Intent(this, MatchKeepAliveService::class.java).apply {
            action = MatchKeepAliveService.ACTION_START_KEEP_ALIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }
}
