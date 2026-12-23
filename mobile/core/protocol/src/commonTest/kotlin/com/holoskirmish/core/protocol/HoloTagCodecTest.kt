package com.holoskirmish.core.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class HoloTagCodecTest {
    @Test
    fun testHoloTagRoundtrip() {
        val frame = HoloTagFrame(
            packetType = IrPacketType.FIRE,
            matchSalt = 5,
            srcId = 12,
            teamId = 2,
            damageCode = 3,
            rollingSeq = 4
        )
        val word = HoloTagCodec.encodeHoloTagWord(frame)
        val decoded = HoloTagCodec.decodeWord(word)
        assertNotNull(decoded)
        assertEquals(frame.packetType, decoded.packetType)
        assertEquals(frame.matchSalt, decoded.matchSalt)
        assertEquals(frame.srcId, decoded.srcId)
        assertEquals(frame.teamId, decoded.teamId)
        assertEquals(frame.damageCode, decoded.damageCode)
        assertEquals(frame.rollingSeq, decoded.rollingSeq)
    }

    @Test
    fun testReservedPacketRejected() {
        val badWord = (3u shl 26) or 0u
        val decoded = HoloTagCodec.decodeWord(badWord)
        assertNull(decoded)
    }

    @Test
    fun testPulsesRoundtrip() {
        val frame = HoloTagFrame(packetType = IrPacketType.SELF_TEST, srcId = 1)
        val pulses = HoloTagCodec.encodePulses(frame)
        assertEquals(29, pulses.size)
        val decoded = HoloTagCodec.decodePulses(pulses)
        assertNotNull(decoded)
        assertEquals(frame.packetType, decoded.packetType)
    }
}
