package com.holoskirmish.core.data

import com.holoskirmish.core.domain.LocalCombatantEngine
import com.holoskirmish.core.domain.MatchHostStateMachine
import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.*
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
    val error: String? = null,
    val hostedPort: Int? = null,
    val clientReportedWifiFreqMhz: Int? = null,
    val clientReportedVpnActive: Boolean = false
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
        teamId: TeamId,
        tcpPort: Int = 17501
    ): Int

    suspend fun joinMatch(
        address: String,
        tcpPort: Int,
        token: String,
        selfId: CombatantId,
        callsign: String,
        teamId: TeamId
    ): Boolean

    suspend fun startSoloPractice(
        rules: MatchRules,
        selfId: CombatantId = CombatantId(1),
        callsign: String = "Solo-1",
        teamId: TeamId = TeamId(1)
    )

    suspend fun leaveMatch()
    suspend fun setPhase(newPhase: MatchPhase)
    suspend fun processLocalEvent(event: GearLinkEvent)
    suspend fun sendCommandToGear(command: GearLinkCommand): Boolean
    fun setArenaOob(oob: Boolean)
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

    private var arenaOobActive = false
    private var cmdSeq = 1
    private fun nextCmdSeq() = ++cmdSeq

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

    override fun setArenaOob(oob: Boolean) {
        arenaOobActive = oob
    }

    override suspend fun startHosting(
        matchId: String,
        hostName: String,
        token: String,
        rules: MatchRules,
        selfId: CombatantId,
        callsign: String,
        teamId: TeamId,
        tcpPort: Int
    ): Int {
        stopJobs()
        val port = try {
            matchTransportPort.startHost(matchId, hostName, token, tcpPort)
        } catch (e: Exception) {
            matchTransportPort.startHost(matchId, hostName, token, 0)
        }
        val stateMachine = MatchHostStateMachine(rules)
        stateMachine.registerOrUpdateCombatant(selfId, callsign, teamId, null, null, null, false)
        hostStateMachine = stateMachine

        combatantEngine.startMatch(selfId, callsign, teamId, rules)
        val initialHud = combatantEngine.getTacticalHud()
        tacticalHudPort.pushFrame(TacticalHudCodec.encode(initialHud))

        gearLinkPort.send(GearLinkCommand.ConfigureMatch(nextCmdSeq(), rules.matchSalt, selfId, teamId, rules))

        startGearAndTickLoops(selfId)

        _uiState.update {
            it.copy(
                matchPhase = MatchPhase.LOBBY,
                selfState = combatantEngine.getCombatantState(),
                rules = rules,
                publicSnapshot = stateMachine.buildPublicSnapshot(),
                hostedPort = port,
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

            gearLinkPort.send(GearLinkCommand.ConfigureMatch(nextCmdSeq(), defaultRules.matchSalt, selfId, teamId, defaultRules))

            // Send JOIN and optional CLIENT_WIFI_REPORT
            val joinPayload = encodeJoinPayload(selfId.value, teamId.value, callsign)
            matchTransportPort.sendToHost(MatchLanCodec.encode(LanMsgType.JOIN, nextCmdSeq(), joinPayload))

            val wifiReportPayload = encodeWifiReportPayload(5800, false)
            matchTransportPort.sendToHost(MatchLanCodec.encode(LanMsgType.CLIENT_WIFI_REPORT, nextCmdSeq(), wifiReportPayload))

            startGearAndTickLoops(selfId)
        }
        _uiState.update { it.copy(connected = success, error = if (!success) "Failed to connect to host" else null) }
        return success
    }

    override suspend fun startSoloPractice(
        rules: MatchRules,
        selfId: CombatantId,
        callsign: String,
        teamId: TeamId
    ) {
        stopJobs()
        combatantEngine.startMatch(selfId, callsign, teamId, rules)
        val initialHud = combatantEngine.getTacticalHud()
        tacticalHudPort.pushFrame(TacticalHudCodec.encode(initialHud))

        gearLinkPort.send(GearLinkCommand.ConfigureMatch(nextCmdSeq(), rules.matchSalt, selfId, teamId, rules))
        startGearAndTickLoops(selfId)

        _uiState.update {
            it.copy(
                matchPhase = MatchPhase.RUNNING,
                selfState = combatantEngine.getCombatantState(),
                rules = rules,
                error = null
            )
        }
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
            val phasePayload = byteArrayOf(newPhase.ordinal.toByte())
            matchTransportPort.broadcastFromHost(MatchLanCodec.encode(LanMsgType.PHASE_CHANGE, nextCmdSeq(), phasePayload))
        } else {
            _uiState.update { it.copy(matchPhase = newPhase) }
            if (newPhase == MatchPhase.POST_GAME) {
                tacticalHudPort.clear()
            }
        }
    }

    override suspend fun processLocalEvent(event: GearLinkEvent) {
        val eventSeq = when (event) {
            is GearLinkEvent.Hit -> event.eventSeq
            is GearLinkEvent.Elimination -> event.eventSeq
            is GearLinkEvent.ShotFired -> event.eventSeq
            is GearLinkEvent.RespawnLocal -> event.eventSeq
            is GearLinkEvent.Tamper -> event.eventSeq
            else -> null
        }
        if (eventSeq != null) {
            gearLinkPort.send(GearLinkCommand.Ack(nextCmdSeq(), eventSeq))
        }

        if (event is GearLinkEvent.Hit || event is GearLinkEvent.Elimination || event is GearLinkEvent.RespawnLocal) {
            val batchPayload = encodeAuditBatch(event)
            matchTransportPort.sendToHost(MatchLanCodec.encode(LanMsgType.AUDIT_BATCH, nextCmdSeq(), batchPayload))
        }

        combatantEngine.processEvent(event)
        val st = combatantEngine.getCombatantState()
        val hud = combatantEngine.getTacticalHud()
        val encoded = TacticalHudCodec.encode(hud)
        tacticalHudPort.pushFrame(encoded)

        val hsm = hostStateMachine
        if (hsm != null && st != null) {
            hsm.reconcileAuditEvents(st.id, listOf(event))
            val snapshot = hsm.buildPublicSnapshot()
            _uiState.update { it.copy(selfState = st, publicSnapshot = snapshot) }
            broadcastSnapshot(snapshot)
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
            var accumulatedMs = 0L
            while (isActive) {
                delay(100L)
                accumulatedMs += 100L
                val now = clock.nowMs()
                val sz = spawnZonePort.state.value

                if (accumulatedMs >= 1000L) {
                    accumulatedMs = 0L
                    combatantEngine.tick(now, sz, arenaOobActive)
                    val newSt = combatantEngine.getCombatantState()
                    val hud = combatantEngine.getTacticalHud()
                    val encoded = TacticalHudCodec.encode(hud)
                    tacticalHudPort.pushFrame(encoded)

                    val hsm = hostStateMachine
                    if (hsm != null && newSt != null) {
                        val snapshot = hsm.buildPublicSnapshot()
                        _uiState.update { it.copy(selfState = newSt, publicSnapshot = snapshot) }
                        broadcastSnapshot(snapshot)
                    } else {
                        _uiState.update { it.copy(selfState = newSt) }
                    }
                }
            }
        }

        inboundJob = scope.launch {
            matchTransportPort.inboundFrames.collect { inbound ->
                handleInboundFrame(inbound.peerId, inbound.payload)
            }
        }
    }

    private suspend fun handleInboundFrame(peerId: String, frameBytes: ByteArray) {
        val header = MatchLanCodec.decodeHeader(frameBytes) ?: return
        val (msgType, _, payloadLen) = header
        val payload = if (payloadLen > 0 && frameBytes.size >= 8 + payloadLen) {
            frameBytes.copyOfRange(8, 8 + payloadLen)
        } else {
            ByteArray(0)
        }

        val hsm = hostStateMachine
        if (hsm != null) {
            // Host side handling
            when (msgType) {
                LanMsgType.JOIN -> {
                    val (playerId, teamId, callsign) = decodeJoinPayload(payload)
                    val cId = CombatantId(playerId)
                    val tId = TeamId(teamId)
                    hsm.registerOrUpdateCombatant(cId, callsign, tId, null, null, null, false)
                    // Reply JOIN_ACK + RULES_UPDATE + broadcast MATCH_SNAPSHOT
                    val ackPayload = byteArrayOf(1, playerId.toByte(), hsm.matchRules.matchSalt.value.toByte())
                    matchTransportPort.sendToPeer(peerId, MatchLanCodec.encode(LanMsgType.JOIN_ACK, nextCmdSeq(), ackPayload))

                    val rulesPayload = encodeRulesPayload(hsm.matchRules.matchSalt.value, hsm.matchRules.maxHp, hsm.matchRules.magCap)
                    matchTransportPort.sendToPeer(peerId, MatchLanCodec.encode(LanMsgType.RULES_UPDATE, nextCmdSeq(), rulesPayload))

                    broadcastSnapshot(hsm.buildPublicSnapshot())
                }
                LanMsgType.CLIENT_WIFI_REPORT -> {
                    val (freq, vpn) = decodeWifiReportPayload(payload)
                    _uiState.update { it.copy(clientReportedWifiFreqMhz = freq, clientReportedVpnActive = vpn) }
                }
                LanMsgType.AUDIT_BATCH -> {
                    val events = decodeAuditBatch(payload)
                    if (events.isNotEmpty()) {
                        for (combatant in hsm.buildPublicSnapshot().combatants) {
                            hsm.reconcileAuditEvents(combatant.id, events)
                        }
                        broadcastSnapshot(hsm.buildPublicSnapshot())
                    }
                }
                LanMsgType.PING -> {
                    matchTransportPort.sendToPeer(peerId, MatchLanCodec.encode(LanMsgType.PONG, nextCmdSeq(), payload))
                }
                else -> {}
            }
        } else {
            // Client side handling
            when (msgType) {
                LanMsgType.RULES_UPDATE -> {
                    val (salt, maxHp, magCap) = decodeRulesPayload(payload)
                    val rules = MatchRules(matchId = "remote", matchSalt = MatchSalt(salt), maxHp = maxHp, magCap = magCap)
                    combatantEngine.startMatch(combatantEngine.getCombatantState()?.id ?: CombatantId(1), combatantEngine.getCombatantState()?.callsign ?: "Player", combatantEngine.getCombatantState()?.teamId ?: TeamId(1), rules)
                    gearLinkPort.send(GearLinkCommand.ConfigureMatch(nextCmdSeq(), rules.matchSalt, combatantEngine.getCombatantState()?.id ?: CombatantId(1), combatantEngine.getCombatantState()?.teamId ?: TeamId(1), rules))
                }
                LanMsgType.MATCH_SNAPSHOT -> {
                    val snapshot = decodeMatchSnapshot(payload)
                    _uiState.update { it.copy(publicSnapshot = snapshot) }
                }
                LanMsgType.PHASE_CHANGE -> {
                    val phaseOrd = if (payload.isNotEmpty()) payload[0].toInt() and 0xFF else 0
                    val newPhase = MatchPhase.entries.getOrElse(phaseOrd) { MatchPhase.LOBBY }
                    setPhase(newPhase)
                }
                else -> {}
            }
        }
    }

    private suspend fun broadcastSnapshot(snapshot: MatchHostStateMachine.PublicMatchSnapshot) {
        val payload = encodeMatchSnapshot(snapshot)
        matchTransportPort.broadcastFromHost(MatchLanCodec.encode(LanMsgType.MATCH_SNAPSHOT, nextCmdSeq(), payload))
    }

    private fun stopJobs() {
        linkJob?.cancel()
        tickJob?.cancel()
        inboundJob?.cancel()
        discoveryJob?.cancel()
        linkJob = null
        tickJob = null
        inboundJob = null
        discoveryJob = null
    }

    // Payload serialization helpers
    private fun encodeJoinPayload(playerId: Int, teamId: Int, callsign: String): ByteArray {
        val csBytes = callsign.encodeToByteArray()
        val buf = ByteArray(8 + csBytes.size)
        buf[0] = (playerId and 0xFF).toByte()
        buf[1] = ((playerId ushr 8) and 0xFF).toByte()
        buf[2] = teamId.toByte()
        buf[3] = csBytes.size.toByte()
        for (i in csBytes.indices) {
            buf[4 + i] = csBytes[i]
        }
        return buf
    }

    private fun decodeJoinPayload(buf: ByteArray): Triple<Int, Int, String> {
        if (buf.size < 4) return Triple(1, 1, "Player")
        val playerId = (buf[0].toInt() and 0xFF) or ((buf[1].toInt() and 0xFF) shl 8)
        val teamId = buf[2].toInt() and 0xFF
        val csLen = buf[3].toInt() and 0xFF
        val callsign = if (buf.size >= 4 + csLen) {
            buf.decodeToString(4, 4 + csLen)
        } else {
            "Player"
        }
        return Triple(playerId, teamId, callsign)
    }

    private fun encodeWifiReportPayload(freqMhz: Int, vpnActive: Boolean): ByteArray {
        val buf = ByteArray(5)
        buf[0] = (freqMhz and 0xFF).toByte()
        buf[1] = ((freqMhz ushr 8) and 0xFF).toByte()
        buf[2] = ((freqMhz ushr 16) and 0xFF).toByte()
        buf[3] = ((freqMhz ushr 24) and 0xFF).toByte()
        buf[4] = if (vpnActive) 1 else 0
        return buf
    }

    private fun decodeWifiReportPayload(buf: ByteArray): Pair<Int, Boolean> {
        if (buf.size < 5) return Pair(5800, false)
        val freq = (buf[0].toInt() and 0xFF) or ((buf[1].toInt() and 0xFF) shl 8) or ((buf[2].toInt() and 0xFF) shl 16) or ((buf[3].toInt() and 0xFF) shl 24)
        val vpn = buf[4] != 0.toByte()
        return Pair(freq, vpn)
    }

    private fun encodeRulesPayload(matchSalt: Int, maxHp: Int, magCap: Int): ByteArray {
        val buf = ByteArray(12)
        buf[0] = matchSalt.toByte()
        buf[4] = (maxHp and 0xFF).toByte()
        buf[8] = (magCap and 0xFF).toByte()
        return buf
    }

    private fun decodeRulesPayload(buf: ByteArray): Triple<Int, Int, Int> {
        if (buf.size < 12) return Triple(1, 100, 30)
        val salt = buf[0].toInt() and 0xFF
        val maxHp = (buf[4].toInt() and 0xFF) or ((buf[5].toInt() and 0xFF) shl 8)
        val magCap = (buf[8].toInt() and 0xFF) or ((buf[9].toInt() and 0xFF) shl 8)
        return Triple(salt, maxHp, magCap)
    }

    private fun encodeAuditBatch(event: GearLinkEvent): ByteArray {
        val buf = ByteArray(16)
        when (event) {
            is GearLinkEvent.Hit -> {
                buf[0] = 1
                buf[1] = (event.eventSeq and 0xFF).toByte()
                buf[2] = ((event.eventSeq ushr 8) and 0xFF).toByte()
                writeU32LE(buf, 3, event.hitRigUptimeMs)
                buf[7] = event.srcId.value.toByte()
                buf[8] = event.teamId.value.toByte()
                buf[9] = event.damage.coerceIn(0, 255).toByte()
                buf[10] = event.hpAfter.coerceIn(0, 255).toByte()
                buf[11] = event.hitZone.wireCode.toByte()
                buf[12] = event.irSeq.toByte()
            }
            is GearLinkEvent.Elimination -> {
                buf[0] = 2
                buf[1] = (event.eventSeq and 0xFF).toByte()
                buf[2] = ((event.eventSeq ushr 8) and 0xFF).toByte()
                writeU32LE(buf, 3, event.hitRigUptimeMs)
                buf[7] = event.killerSrcId.value.toByte()
                buf[8] = event.killerTeamId.value.toByte()
            }
            is GearLinkEvent.RespawnLocal -> {
                buf[0] = 3
                buf[1] = (event.eventSeq and 0xFF).toByte()
                buf[2] = ((event.eventSeq ushr 8) and 0xFF).toByte()
                writeU32LE(buf, 3, event.hitRigUptimeMs)
                buf[7] = (event.beaconId and 0xFF).toByte()
                buf[8] = ((event.beaconId ushr 8) and 0xFF).toByte()
                buf[9] = event.newHp.coerceIn(0, 255).toByte()
            }
            else -> buf[0] = 0
        }
        return buf
    }

    private fun decodeAuditBatch(buf: ByteArray): List<GearLinkEvent> {
        if (buf.size < 13) return emptyList()
        val kind = buf[0].toInt() and 0xFF
        val seq = (buf[1].toInt() and 0xFF) or ((buf[2].toInt() and 0xFF) shl 8)
        val uptimeMs = readU32LE(buf, 3)
        return when (kind) {
            1 -> listOf(
                GearLinkEvent.Hit(
                    eventSeq = seq,
                    hitRigUptimeMs = uptimeMs,
                    srcId = CombatantId((buf[7].toInt() and 0x1F)),
                    teamId = TeamId((buf[8].toInt() and 0x07)),
                    damage = buf[9].toInt() and 0xFF,
                    hitZone = HitZone.entries.getOrElse(buf[11].toInt() and 0xFF) { HitZone.SINGLE_BOARD_MVP0 },
                    hpAfter = buf[10].toInt() and 0xFF,
                    irSeq = buf[12].toInt() and 0xFF
                )
            )
            2 -> listOf(
                GearLinkEvent.Elimination(
                    eventSeq = seq,
                    hitRigUptimeMs = uptimeMs,
                    killerSrcId = CombatantId((buf[7].toInt() and 0x1F)),
                    killerTeamId = TeamId((buf[8].toInt() and 0x07))
                )
            )
            3 -> listOf(
                GearLinkEvent.RespawnLocal(
                    eventSeq = seq,
                    hitRigUptimeMs = uptimeMs,
                    beaconId = (buf[7].toInt() and 0xFF) or ((buf[8].toInt() and 0xFF) shl 8),
                    newHp = buf[9].toInt() and 0xFF,
                    newAmmo = null
                )
            )
            else -> emptyList()
        }
    }

    private fun encodeMatchSnapshot(snapshot: MatchHostStateMachine.PublicMatchSnapshot): ByteArray {
        val matchIdBytes = snapshot.matchId.encodeToByteArray().take(32).toByteArray()
        val count = snapshot.combatants.size.coerceAtMost(32)
        val buf = ByteArray(3 + matchIdBytes.size + count * 7)
        buf[0] = snapshot.phase.ordinal.toByte()
        buf[1] = matchIdBytes.size.toByte()
        buf[2] = count.toByte()
        matchIdBytes.copyInto(buf, destinationOffset = 3)
        var offset = 3 + matchIdBytes.size
        for (i in 0 until count) {
            val c = snapshot.combatants[i]
            buf[offset++] = c.id.value.toByte()
            buf[offset++] = c.teamId.value.toByte()
            buf[offset++] = c.hp.coerceIn(0, 255).toByte()
            buf[offset++] = c.maxHp.coerceIn(0, 255).toByte()
            buf[offset++] = c.kills.coerceIn(0, 255).toByte()
            buf[offset++] = c.deaths.coerceIn(0, 255).toByte()
            buf[offset++] = if (c.isAlive) 1 else 0
        }
        return buf
    }

    private fun decodeMatchSnapshot(buf: ByteArray): MatchHostStateMachine.PublicMatchSnapshot {
        if (buf.size < 3) {
            return MatchHostStateMachine.PublicMatchSnapshot(
                matchId = "mvp0",
                phase = MatchPhase.LOBBY,
                combatants = emptyList()
            )
        }
        val phase = MatchPhase.entries.getOrElse(buf[0].toInt() and 0xFF) { MatchPhase.LOBBY }
        val idLen = (buf[1].toInt() and 0xFF).coerceAtMost((buf.size - 3).coerceAtLeast(0))
        val count = buf[2].toInt() and 0xFF
        val matchId = buf.copyOfRange(3, 3 + idLen).decodeToString()
        val combatants = mutableListOf<MatchHostStateMachine.PublicCombatantSnapshot>()
        var offset = 3 + idLen
        for (i in 0 until count) {
            if (offset + 7 > buf.size) break
            val id = CombatantId(buf[offset++].toInt() and 0x1F)
            val teamId = TeamId(buf[offset++].toInt() and 0x07)
            val hp = buf[offset++].toInt() and 0xFF
            val maxHp = (buf[offset++].toInt() and 0xFF).coerceAtLeast(1)
            val kills = buf[offset++].toInt() and 0xFF
            val deaths = buf[offset++].toInt() and 0xFF
            val isAlive = (buf[offset++].toInt() and 0xFF) != 0
            combatants.add(
                MatchHostStateMachine.PublicCombatantSnapshot(
                    id = id,
                    callsign = "P${id.value}",
                    teamId = teamId,
                    hp = hp,
                    maxHp = maxHp,
                    kills = kills,
                    deaths = deaths,
                    isAlive = isAlive
                )
            )
        }
        return MatchHostStateMachine.PublicMatchSnapshot(
            matchId = matchId,
            phase = phase,
            combatants = combatants
        )
    }

    private fun writeU32LE(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun readU32LE(buf: ByteArray, offset: Int): Long {
        return (buf[offset].toLong() and 0xFF) or
            ((buf[offset + 1].toLong() and 0xFF) shl 8) or
            ((buf[offset + 2].toLong() and 0xFF) shl 16) or
            ((buf[offset + 3].toLong() and 0xFF) shl 24)
    }
}
