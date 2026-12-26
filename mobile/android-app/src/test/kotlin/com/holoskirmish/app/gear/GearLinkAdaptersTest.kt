package com.holoskirmish.app.gear

import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GearLinkAdaptersTest {

    @Test
    fun testUsbCdcLineControlPolicy() {
        val esp32 = UsbCdcLineControlPolicy.resolve(0x303A)
        assertTrue(esp32.dtr)
        assertFalse(esp32.rts)

        val wch = UsbCdcLineControlPolicy.resolve(0x1A86)
        assertFalse(wch.dtr)
        assertFalse(wch.rts)

        val cp210x = UsbCdcLineControlPolicy.resolve(0x10C4)
        assertFalse(cp210x.dtr)
        assertFalse(cp210x.rts)
    }

    @Test
    fun testUsbCdcLineCodingBytes() {
        // 7 bytes LE 115200 8N1 = 0x00, 0xC2, 0x01, 0x00, 0x00, 0x00, 0x08
        val lineCoding = byteArrayOf(0x00, 0xC2.toByte(), 0x01, 0x00, 0x00, 0x00, 0x08)
        assertEquals(7, lineCoding.size)
        assertEquals(0x00.toByte(), lineCoding[0])
        assertEquals(0xC2.toByte(), lineCoding[1])
        assertEquals(0x01.toByte(), lineCoding[2])
        assertEquals(0x08.toByte(), lineCoding[6])
    }

    @Test
    fun testCobsStreamAccumulator() {
        val decodedFrames = mutableListOf<GearLinkFrame>()
        val accumulator = CobsStreamAccumulator { frame ->
            decodedFrames.add(frame)
        }

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_HEARTBEAT,
            flags = 0,
            seq = 42,
            payloadLen = 0,
            payload = ByteArray(GEAR_LINK_MAX_PAYLOAD_SIZE),
            mac32 = 0u
        )
        val rawBuf = ByteArray(GEAR_LINK_MAX_RAW_SIZE)
        val rawLen = GearLinkCodec.encodeRaw(frame, rawBuf, rawBuf.size)
        assertTrue(rawLen > 0)

        val cobsBuf = ByteArray(128)
        val cobsLen = GearLinkCodec.cobsEncode(rawBuf, rawLen, cobsBuf, cobsBuf.size)
        assertTrue(cobsLen > 0)

        val packet = ByteArray(cobsLen + 1)
        System.arraycopy(cobsBuf, 0, packet, 0, cobsLen)
        packet[cobsLen] = 0x00

        accumulator.feed(packet.copyOfRange(0, 3))
        accumulator.feed(packet.copyOfRange(3, packet.size))

        assertEquals(1, decodedFrames.size)
        assertEquals(42, decodedFrames[0].seq)
        assertEquals(GearLinkMsgType.EVT_HEARTBEAT, decodedFrames[0].msgType)
    }

    @Test
    fun testGearLinkProtocolMapperHeartbeat() {
        val payload = EvtHeartbeatPayload(
            uptimeMs = 5000u,
            hubState = 0,
            localHp = 90,
            maxHp = 100,
            vestBattMv = 4900,
            gunBattMv = 4800,
            onlineMask = 1,
            tamperMask = 0,
            ammoPolicy = SelfAmmoHudPolicy.HIDE_ALL,
            selfAmmo = 0xFFFF,
            magFlags = 0
        )
        assertEquals(17, EvtHeartbeatPayload.SIZE)

        val payloadBuf = ByteArray(EvtHeartbeatPayload.SIZE)
        val packedLen = GearLinkCodec.packEvtHeartbeat(payload, payloadBuf, payloadBuf.size)
        assertEquals(17, packedLen)

        val frame = GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = GearLinkMsgType.EVT_HEARTBEAT,
            flags = 0,
            seq = 10,
            payloadLen = 17,
            payload = payloadBuf,
            mac32 = 0u
        )

        val event = GearLinkProtocolMapper.decodeEvent(frame)
        assertNotNull(event)
        assertTrue(event is GearLinkEvent.Heartbeat)
        val hb = event as GearLinkEvent.Heartbeat
        assertEquals(90, hb.hp)
        assertNull(hb.ammoLocal)
    }

    @Test
    fun testFakeGearLinkAdapterRoundtrip() = runBlocking {
        val adapter = FakeGearLinkAdapter()
        adapter.connect()

        val hitDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            adapter.events.first { it is GearLinkEvent.Hit }
        }
        adapter.simulateIncomingHit(srcId = 3, teamId = 2, damageCode = 2)
        val event = hitDeferred.await()

        assertTrue(event is GearLinkEvent.Hit)
        val hit = event as GearLinkEvent.Hit
        assertEquals(3, hit.srcId.value)
        assertEquals(2, hit.teamId.value)
        assertEquals(20, hit.damage)
        assertEquals(80, hit.hpAfter)

        // Drain remaining HP to 0 (damageCode=7 -> 100 dmg), then next hit must recover from 0 -> 100-25=75
        adapter.simulateIncomingHit(srcId = 3, teamId = 2, damageCode = 7)
        val postRespawnDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            adapter.events.first { it is GearLinkEvent.Hit }
        }
        adapter.simulateIncomingHit(srcId = 3, teamId = 2, damageCode = 3)
        val nextHit = postRespawnDeferred.await() as GearLinkEvent.Hit
        assertEquals(75, nextHit.hpAfter)

        adapter.disconnect()
    }
}
