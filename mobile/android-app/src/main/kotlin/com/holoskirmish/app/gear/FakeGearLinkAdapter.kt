package com.holoskirmish.app.gear

import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.*
import kotlinx.coroutines.flow.*

class FakeGearLinkAdapter : GearLinkPort {

    private val _events = MutableSharedFlow<GearLinkEvent>(replay = 0, extraBufferCapacity = 32)
    override val events: SharedFlow<GearLinkEvent> = _events

    private val _transportKind = MutableStateFlow(GearTransportKind.DISCONNECTED)
    override val transportKind: StateFlow<GearTransportKind> = _transportKind

    private var currentHp = 100
    private var maxHp = 100
    private var currentAmmo = 30
    private var magCapacity = 30
    private var currentPolicy = SelfAmmoHudPolicy.SHOW_COUNT
    private var tamperState = 0
    private var internalSeq = 0
    private fun nextSeq() = ++internalSeq

    override suspend fun connect(targetId: String?): Boolean {
        _transportKind.value = GearTransportKind.FAKE_SIMULATOR
        _events.emit(GearLinkEvent.ConnectionChanged(GearTransportKind.FAKE_SIMULATOR, "virtual-breadboard"))
        return true
    }

    override suspend fun disconnect() {
        _transportKind.value = GearTransportKind.DISCONNECTED
        _events.emit(GearLinkEvent.ConnectionChanged(GearTransportKind.DISCONNECTED, null))
    }

    override suspend fun send(command: GearLinkCommand): Boolean {
        when (command) {
            is GearLinkCommand.ConfigureMatch -> {
                maxHp = command.rules.maxHp
                magCapacity = command.rules.magCap
                currentPolicy = command.rules.ammoPolicy
                currentHp = maxHp
                currentAmmo = magCapacity
                tamperState = 0
            }
            is GearLinkCommand.GrantRespawn -> {
                currentHp = command.newHp.coerceIn(1, maxHp)
                currentAmmo = command.newAmmo.coerceIn(0, magCapacity)
            }
            else -> {}
        }
        return true
    }

    suspend fun simulateIncomingHit(srcId: Int = 2, teamId: Int = 1, damageCode: Int = 3) {
        if (currentHp <= 0) {
            currentHp = maxHp
        }
        val damage = HoloTagCodec.damageFromCode(damageCode)
        currentHp = (currentHp - damage).coerceAtLeast(0)
        val seq = nextSeq()
        val payload = EvtHitPayload(
            eventSeq = seq,
            uptimeMs = 12345u,
            matchSalt = 1,
            srcId = srcId,
            teamId = teamId,
            damageCode = damageCode,
            rollingSeq = seq % 8,
            zoneMask = 0,
            localHpAfter = currentHp
        )
        val payloadBuf = ByteArray(EvtHitPayload.SIZE)
        GearLinkCodec.packEvtHit(payload, payloadBuf, payloadBuf.size)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_HIT,
            flags = 0,
            seq = seq,
            payloadLen = EvtHitPayload.SIZE,
            payload = payloadBuf,
            mac32 = 0u
        )

        roundtripAndEmit(frame)

        if (currentHp == 0) {
            val elimSeq = nextSeq()
            val elimPayload = EvtElimPayload(
                eventSeq = elimSeq,
                uptimeMs = 12400u,
                killerSrcId = srcId,
                killerTeamId = teamId,
                zoneMask = 0,
                lockLatencyUs = 0
            )
            val elimBuf = ByteArray(EvtElimPayload.SIZE)
            GearLinkCodec.packEvtElim(elimPayload, elimBuf, elimBuf.size)
            val elimFrame = GearLinkFrame(
                ver = GEAR_LINK_VERSION,
                msgType = GearLinkMsgType.EVT_ELIMINATION,
                flags = 0,
                seq = elimSeq,
                payloadLen = EvtElimPayload.SIZE,
                payload = elimBuf,
                mac32 = 0u
            )
            roundtripAndEmit(elimFrame)
        }
    }

    suspend fun simulateShotFired() {
        currentAmmo = (currentAmmo - 1).coerceAtLeast(0)
        val seq = nextSeq()
        val payload = EvtShotFiredPayload(
            eventSeq = seq,
            uptimeMs = 13000u,
            shotsDelta = 1,
            selfAmmo = if (currentPolicy == SelfAmmoHudPolicy.HIDE_ALL) AMMO_HIDDEN_SENTINEL else currentAmmo,
            magFlags = 0,
            cancelledSpawnProtect = 0
        )
        val payloadBuf = ByteArray(EvtShotFiredPayload.SIZE)
        GearLinkCodec.packEvtShotFired(payload, payloadBuf, payloadBuf.size)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_SHOT_FIRED,
            flags = 0,
            seq = seq,
            payloadLen = EvtShotFiredPayload.SIZE,
            payload = payloadBuf,
            mac32 = 0u
        )

        roundtripAndEmit(frame)
    }

    suspend fun simulateReload() {
        currentAmmo = magCapacity
        val seq = nextSeq()
        val payload = EvtHeartbeatPayload(
            uptimeMs = 14000u,
            hubState = 0,
            localHp = currentHp,
            maxHp = maxHp,
            vestBattMv = 5000,
            gunBattMv = 5000,
            onlineMask = 1,
            tamperMask = tamperState,
            ammoPolicy = currentPolicy,
            selfAmmo = if (currentPolicy == SelfAmmoHudPolicy.HIDE_ALL) AMMO_HIDDEN_SENTINEL else currentAmmo,
            magFlags = 0
        )
        val payloadBuf = ByteArray(EvtHeartbeatPayload.SIZE)
        GearLinkCodec.packEvtHeartbeat(payload, payloadBuf, payloadBuf.size)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_HEARTBEAT,
            flags = 0,
            seq = seq,
            payloadLen = EvtHeartbeatPayload.SIZE,
            payload = payloadBuf,
            mac32 = 0u
        )

        roundtripAndEmit(frame)
    }

    suspend fun simulateTamper(mask: Int = 1) {
        tamperState = if (tamperState == 0) mask else 0
        val seq = nextSeq()
        val payload = EvtTamperOrTestPayload(
            eventSeq = seq,
            uptimeMs = 15000u,
            kind = 0,
            tamperMask = tamperState,
            testResult = 0,
            rxCount = 0
        )
        val payloadBuf = ByteArray(EvtTamperOrTestPayload.SIZE)
        GearLinkCodec.packEvtTamperOrTest(payload, payloadBuf, payloadBuf.size)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_TAMPER_OR_TEST,
            flags = 0,
            seq = seq,
            payloadLen = EvtTamperOrTestPayload.SIZE,
            payload = payloadBuf,
            mac32 = 0u
        )

        roundtripAndEmit(frame)
    }

    suspend fun simulateSelfTest(pass: Boolean) {
        val seq = nextSeq()
        val payload = EvtTamperOrTestPayload(
            eventSeq = seq,
            uptimeMs = 16000u,
            kind = 1,
            tamperMask = tamperState,
            testResult = if (pass) 1 else 0,
            rxCount = 10
        )
        val payloadBuf = ByteArray(EvtTamperOrTestPayload.SIZE)
        GearLinkCodec.packEvtTamperOrTest(payload, payloadBuf, payloadBuf.size)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_TAMPER_OR_TEST,
            flags = 0,
            seq = seq,
            payloadLen = EvtTamperOrTestPayload.SIZE,
            payload = payloadBuf,
            mac32 = 0u
        )

        roundtripAndEmit(frame)
    }

    private suspend fun roundtripAndEmit(frame: GearLinkFrame) {
        val rawOut = ByteArray(GEAR_LINK_MAX_RAW_SIZE)
        val encodedLen = GearLinkCodec.encodeRaw(frame, rawOut, rawOut.size)
        if (encodedLen <= 0) return

        val decodedFrame = GearLinkCodec.decodeRaw(rawOut, encodedLen) ?: return
        val event = GearLinkProtocolMapper.decodeEvent(decodedFrame) ?: return
        _events.emit(event)
    }
}
