package com.holoskirmish.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.holoskirmish.app.gear.FakeGearLinkAdapter
import com.holoskirmish.app.gear.SwitchableGearLinkPort
import com.holoskirmish.app.hud.PhoneTacticalHudAdapter
import com.holoskirmish.app.hud.TacticalHudScreen
import com.holoskirmish.app.lan.AndroidNetworkPreflightProbe
import com.holoskirmish.app.lan.LanJoinUri
import com.holoskirmish.app.service.HostScreenKeepAliveHelper
import com.holoskirmish.app.service.MatchKeepAliveService
import com.holoskirmish.app.ui.MatchLobbyScreen
import com.holoskirmish.core.data.MatchSessionRepository
import com.holoskirmish.core.ports.CombatantId
import com.holoskirmish.core.ports.GearTransportKind
import com.holoskirmish.core.ports.MatchRules
import com.holoskirmish.core.ports.MatchSalt
import com.holoskirmish.core.ports.SelfAmmoHudPolicy
import com.holoskirmish.core.ports.TeamId
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val repository: MatchSessionRepository by inject()
    private val gearLink: SwitchableGearLinkPort by inject()
    private val fakeGear: FakeGearLinkAdapter by inject()
    private val hudAdapter: PhoneTacticalHudAdapter by inject()
    private val preflightProbe: AndroidNetworkPreflightProbe by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val coroutineScope = rememberCoroutineScope()
                    val transportKind by gearLink.transportKind.collectAsState()
                    val decodedHud by hudAdapter.decodedHud.collectAsState()

                    var selectedAmmoPolicy by remember { mutableStateOf(SelfAmmoHudPolicy.SHOW_COUNT) }
                    var showHudScreen by remember { mutableStateOf(false) }
                    var preflightReport by remember {
                        mutableStateOf(
                            preflightProbe.probeAndEvaluate(
                                peerCount = 2,
                                isOutdoor = false,
                                mvp0SingleBoardMode = true
                            )
                        )
                    }

                    if (showHudScreen) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            TacticalHudScreen(
                                hudModel = decodedHud,
                                modifier = Modifier.fillMaxSize()
                            )
                            Button(
                                onClick = { showHudScreen = false },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(16.dp)
                            ) {
                                Text("返回大厅")
                            }
                        }
                    } else {
                        MatchLobbyScreen(
                            transportKind = transportKind,
                            ammoPolicy = selectedAmmoPolicy,
                            networkPreflight = preflightReport,
                            onSelectTransport = { kind ->
                                when (kind) {
                                    GearTransportKind.FAKE_SIMULATOR -> gearLink.switchToFake()
                                    GearTransportKind.USB_CDC -> gearLink.switchToUsb(null)
                                    GearTransportKind.BLE_GATT -> gearLink.switchToBle("00:00:00:00:00:00")
                                    GearTransportKind.DISCONNECTED -> coroutineScope.launch { gearLink.disconnect() }
                                }
                            },
                            onChangeAmmoPolicy = { policy -> selectedAmmoPolicy = policy },
                            onHostMatch = {
                                preflightReport = preflightProbe.probeAndEvaluate(
                                    peerCount = 2,
                                    isOutdoor = false,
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
                                    repository.startHosting(
                                        matchId = rules.matchId,
                                        hostName = "MVP0-Host",
                                        token = "mvp0-token",
                                        rules = rules,
                                        selfId = CombatantId(1),
                                        callsign = "Alpha-1",
                                        teamId = TeamId(1)
                                    )
                                    showHudScreen = true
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
