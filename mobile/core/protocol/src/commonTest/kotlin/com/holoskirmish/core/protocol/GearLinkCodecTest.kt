package com.holoskirmish.core.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class GearLinkCodecTest {
    @Test
    fun testGearLinkRawRoundtrip() {
        val frame = GearLinkFrame(
            ver = 1,
            msgType = GearLinkMsgType.EVT_HEARTBEAT,
            flags = 0,
            seq = 123,
            payloadLen = 16,
            mac32 = 0u
        )
        val payload = EvtHeartbeatPayload(uptimeMs = 1000u, localHp = 80, maxHp = 100)
        GearLinkCodec.packEvtHeartbeat(payload, frame.payload, GEAR_LINK_MAX_PAYLOAD_SIZE)

        val buf = ByteArray(64)
        val encodedLen = GearLinkCodec.encodeRaw(frame, buf, buf.size)
        assertEquals(true, encodedLen > 0)

        val decoded = GearLinkCodec.decodeRaw(buf, encodedLen)
        assertNotNull(decoded)
        assertEquals(frame.msgType, decoded.msgType)
        assertEquals(frame.seq, decoded.seq)
    }

    @Test
    fun testCobsCodec() {
        val original = byteArrayOf(0x01, 0x00, 0x02, 0x03, 0x00, 0x04)
        val encoded = ByteArray(32)
        val encLen = GearLinkCodec.cobsEncode(original, original.size, encoded, encoded.size)
        assertEquals(true, encLen > 0)

        val decoded = ByteArray(32)
        val decLen = GearLinkCodec.cobsDecode(encoded, encLen, decoded, decoded.size)
        assertEquals(original.size, decLen)
        for (i in original.indices) {
            assertEquals(original[i], decoded[i])
        }
    }

    @Test
    fun testInvalidGearLinkFlagsAndRsv0() {
        val buf = byteArrayOf(
            0xA5.toByte(), 0x01, 0x01, 0x02,
            0x01, 0x00, 0x00, 0x00
        )
        val decoded = GearLinkCodec.decodeRaw(buf, buf.size)
        assertNull(decoded)
    }
}
