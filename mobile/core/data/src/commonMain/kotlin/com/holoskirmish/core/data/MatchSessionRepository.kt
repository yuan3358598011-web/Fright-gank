package com.holoskirmish.core.data

import com.holoskirmish.core.domain.LocalCombatantEngine
import com.holoskirmish.core.domain.MatchHostStateMachine
import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.TacticalHudCodec
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class MatchSessionUiState(
    val matchPhase: MatchPhase = MatchPhase.LOBBY,
    val selfState: CombatantState? = null,
    val rules: MatchRules? = null,
    val connected: Boolean = false,
    val discoveredHosts: List<LanDiscoveredHost> = emptyList(),
    val spawnZoneState: SpawnZoneState = SpawnZoneState(false),
    val publicSnapshot: MatchHostStateMachine.PublicMatchSnapshot? = null,
    val error: String? = null
)

interface MatchSessionRepository {
    val uiState: StateFlow<MatchSessionUiState>

    suspend fun startHosting(
        matchId: String,
        hostName: String,
        token: String,
        rules: MatchRules,
        selfId: CombatantId,
        callsign: String,
        teamId: TeamId
    ): Int

    suspend fun joinMatch(
        address: String,
        tcpPort: Int,
        token: String,
        selfId: CombatantId,
        callsign: String,
        teamId: TeamId
    ): Boolean

    suspend fun leaveMatch()
    suspend fun setPhase(newPhase: MatchPhase)
    suspend fun processLocalEvent(event: GearLinkEvent)
    suspend fun sendCommandToGear(command: GearLinkCommand): Boolean
}

internal class MatchSessionRepositoryImpl(
    private val gearLinkPort: GearLinkPort,
    private val tacticalHudPort: TacticalHudPort,
    private val matchTransportPort: MatchTransportPort,
    private val spawnZonePort: SpawnZonePort,
    private val clock: MonotonicClock
) : MatchSessionRepository {

    private val _uiState = MutableStateFlow(MatchSessionUiState())
    override val uiState: StateFlow<MatchSessionUiState> = _uiState.asStateFlow()

    private val combatantEngine = LocalCombatantEngine(clock)
    private var hostStateMachine: MatchHostStateMachine? = null

    private var linkJob: Job? = null
    private var tickJob: Job? = null
    private var inboundJob: Job? = null
    private var discoveryJob: Job? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        discoveryJob = scope.launch {
            matchTransportPort.discoveredHosts.collect { hosts ->
                _uiState.update { it.copy(discoveredHosts = hosts) }
            }
        }
        scope.launch {
            matchTransportPort.connected.collect { conn ->
                _uiState.update { it.copy(connected = conn) }
            }
        }
        scope.launch {
            spawnZonePort.state.collect { sz ->
                _uiState.update { it.copy(spawnZoneState = sz) }
            }
        }
    }

    override suspend fun startHosting(
        matchId: String,
        hostName: String,
        token: String,
        rules: MatchRules,
        selfId: CombatantId,
        callsign: String,
        teamId: TeamId
    ): Int {
        stopJobs()
        val port = matchTransportPort.startHost(matchId, hostName, token, 0)
        val stateMachine = MatchHostStateMachine(rules)
        stateMachine.registerOrUpdateCombatant(selfId, callsign, teamId, null, null, null, false)
        hostStateMachine = stateMachine

        combatantEngine.startMatch(selfId, callsign, teamId, rules)
        val initialHud = combatantEngine.getTacticalHud()
        tacticalHudPort.pushFrame(TacticalHudCodec.encode(initialHud))

        startGearAndTickLoops(selfId)

        _uiState.update {
            it.copy(
                matchPhase = MatchPhase.LOBBY,
                selfState = combatantEngine.getCombatantState(),
                rules = rules,
                publicSnapshot = stateMachine.buildPublicSnapshot(),
                error = null
            )
        }
        return port
    }

    override suspend fun joinMatch(
        address: String,
        tcpPort: Int,
        token: String,
        selfId: CombatantId,
        callsign: String,
        teamId: TeamId
    ): Boolean {
        stopJobs()
        val success = matchTransportPort.connectToHost(address, tcpPort, token)
        if (success) {
            val defaultRules = MatchRules(matchId = "remote", matchSalt = MatchSalt(1))
            combatantEngine.startMatch(selfId, callsign, teamId, defaultRules)
            val initialHud = combatantEngine.getTacticalHud()
            tacticalHudPort.pushFrame(TacticalHudCodec.encode(initialHud))
            startGearAndTickLoops(selfId)
        }
        _uiState.update { it.copy(connected = success, error = if (!success) "Failed to connect to host" else null) }
        return success
    }

    override suspend fun leaveMatch() {
        withContext(NonCancellable) {
            stopJobs()
            matchTransportPort.disconnect()
            matchTransportPort.stopHost()
            combatantEngine.startMatch(CombatantId(0), "", TeamId(0), MatchRules("", MatchSalt(0)))
            hostStateMachine = null
            tacticalHudPort.clear()
            _uiState.update {
                MatchSessionUiState()
            }
        }
    }

    override suspend fun setPhase(newPhase: MatchPhase) {
        val hsm = hostStateMachine
        if (hsm != null) {
            hsm.transitionTo(newPhase)
            if (newPhase == MatchPhase.POST_GAME) {
                tacticalHudPort.clear()
            }
            _uiState.update {
                it.copy(
                    matchPhase = hsm.phase,
                    publicSnapshot = hsm.buildPublicSnapshot()
                )
            }
        } else {
            _uiState.update { it.copy(matchPhase = newPhase) }
            if (newPhase == MatchPhase.POST_GAME) {
                tacticalHudPort.clear()
            }
        }
    }

    override suspend fun processLocalEvent(event: GearLinkEvent) {
        combatantEngine.processEvent(event)
        val st = combatantEngine.getCombatantState()
        val hud = combatantEngine.getTacticalHud()
        val encoded = TacticalHudCodec.encode(hud)
        tacticalHudPort.pushFrame(encoded)

        val hsm = hostStateMachine
        if (hsm != null && st != null) {
            hsm.reconcileAuditEvents(st.id, listOf(event))
            _uiState.update { it.copy(selfState = st, publicSnapshot = hsm.buildPublicSnapshot()) }
        } else {
            _uiState.update { it.copy(selfState = st) }
        }
    }

    override suspend fun sendCommandToGear(command: GearLinkCommand): Boolean {
        return gearLinkPort.send(command)
    }

    private fun startGearAndTickLoops(selfId: CombatantId) {
        stopJobs()

        linkJob = scope.launch {
            gearLinkPort.events.collect { event ->
                processLocalEvent(event)
            }
        }

        tickJob = scope.launch {
            while (isActive) {
                delay(100L)
                val now = clock.nowMs()
                val sz = spawnZonePort.state.value
                val oobActive = sz.inSpawnZone.not()
                combatantEngine.tick(now, sz, oobActive)
                val newSt = combatantEngine.getCombatantState()
                val hud = combatantEngine.getTacticalHud()
                val encoded = TacticalHudCodec.encode(hud)
                tacticalHudPort.pushFrame(encoded)

                val hsm = hostStateMachine
                if (hsm != null && newSt != null) {
                    _uiState.update { it.copy(selfState = newSt, publicSnapshot = hsm.buildPublicSnapshot()) }
                } else {
                    _uiState.update { it.copy(selfState = newSt) }
                }
            }
        }

        inboundJob = scope.launch {
            matchTransportPort.inboundFrames.collect { _ ->
                // Process inbound frames
            }
        }
    }

    private fun stopJobs() {
        linkJob?.cancel()
        tickJob?.cancel()
        inboundJob?.cancel()
        linkJob = null
        tickJob = null
        inboundJob = null
    }
}
