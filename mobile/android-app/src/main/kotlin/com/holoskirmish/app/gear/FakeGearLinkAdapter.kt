package com.holoskirmish.app.gear

import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.*
import kotlinx.coroutines.flow.*

class FakeGearLinkAdapter : GearLinkPort {

    private val _events = MutableSharedFlow<GearLinkEvent>(replay = 10)
    override val events: SharedFlow<GearLinkEvent> = _events

    private val _transportKind = MutableStateFlow(GearTransportKind.DISCONNECTED)
    override val transportKind: StateFlow<GearTransportKind> = _transportKind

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
        return true
    }

    suspend fun simulateIncomingHit(srcId: Int = 2, teamId: Int = 1, damageCode: Int = 1) {
        val payload = EvtHitPayload(
            eventSeq = 1,
            uptimeMs = 12345u,
            matchSalt = 1,
            srcId = srcId,
            teamId = teamId,
            damageCode = damageCode,
            rollingSeq = 1,
            zoneMask = 0,
            localHpAfter = 75
        )
        val payloadBuf = ByteArray(EvtHitPayload.SIZE)
        GearLinkCodec.packEvtHit(payload, payloadBuf, payloadBuf.size)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_HIT,
            flags = 0,
            seq = 1,
            payloadLen = EvtHitPayload.SIZE,
            payload = payloadBuf,
            mac32 = 0u
        )

        roundtripAndEmit(frame)
    }

    suspend fun simulateShotFired() {
        val payload = EvtShotFiredPayload(
            eventSeq = 2,
            uptimeMs = 13000u,
            shotsDelta = 1,
            selfAmmo = 29,
            magFlags = 0,
            cancelledSpawnProtect = 0
        )
        val payloadBuf = ByteArray(EvtShotFiredPayload.SIZE)
        GearLinkCodec.packEvtShotFired(payload, payloadBuf, payloadBuf.size)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_SHOT_FIRED,
            flags = 0,
            seq = 2,
            payloadLen = EvtShotFiredPayload.SIZE,
            payload = payloadBuf,
            mac32 = 0u
        )

        roundtripAndEmit(frame)
    }

    suspend fun simulateReload() {
        val payload = EvtHeartbeatPayload(
            uptimeMs = 14000u,
            hubState = 0,
            localHp = 100,
            maxHp = 100,
            vestBattMv = 5000,
            gunBattMv = 5000,
            onlineMask = 1,
            tamperMask = 0,
            ammoPolicy = SelfAmmoHudPolicy.SHOW_COUNT,
            selfAmmo = 30,
            magFlags = 0
        )
        val payloadBuf = ByteArray(EvtHeartbeatPayload.SIZE)
        GearLinkCodec.packEvtHeartbeat(payload, payloadBuf, payloadBuf.size)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_HEARTBEAT,
            flags = 0,
            seq = 3,
            payloadLen = EvtHeartbeatPayload.SIZE,
            payload = payloadBuf,
            mac32 = 0u
        )

        roundtripAndEmit(frame)
    }

    suspend fun simulateTamper(mask: Int = 1) {
        val payload = EvtTamperOrTestPayload(
            eventSeq = 4,
            uptimeMs = 15000u,
            kind = 0, // 0 = TAMPER
            tamperMask = mask,
            testResult = 0,
            rxCount = 0
        )
        val payloadBuf = ByteArray(EvtTamperOrTestPayload.SIZE)
        GearLinkCodec.packEvtTamperOrTest(payload, payloadBuf, payloadBuf.size)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_TAMPER_OR_TEST,
            flags = 0,
            seq = 4,
            payloadLen = EvtTamperOrTestPayload.SIZE,
            payload = payloadBuf,
            mac32 = 0u
        )

        roundtripAndEmit(frame)
    }

    suspend fun simulateSelfTest(pass: Boolean) {
        val payload = EvtTamperOrTestPayload(
            eventSeq = 5,
            uptimeMs = 16000u,
            kind = 1, // 1 = TEST / WHITE_WALL
            tamperMask = 0,
            testResult = if (pass) 1 else 0,
            rxCount = 10
        )
        val payloadBuf = ByteArray(EvtTamperOrTestPayload.SIZE)
        GearLinkCodec.packEvtTamperOrTest(payload, payloadBuf, payloadBuf.size)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_TAMPER_OR_TEST,
            flags = 0,
            seq = 5,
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
