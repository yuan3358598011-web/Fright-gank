package com.holoskirmish.core.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class MatchLanCodecTest {
    @Test
    fun testMatchLanFraming() {
        val payload = byteArrayOf(0x01, 0x02, 0x03)
        val encoded = MatchLanCodec.encode(LanMsgType.JOIN, 10, payload)
        val header = MatchLanCodec.decodeHeader(encoded)
        assertNotNull(header)
        assertEquals(LanMsgType.JOIN, header.first)
        assertEquals(10, header.second)
        assertEquals(3, header.third)
    }

    @Test
    fun testLengthPrefixedFrames() {
        val p1 = MatchLanCodec.encode(LanMsgType.PING, 1, byteArrayOf(1))
        val p2 = MatchLanCodec.encode(LanMsgType.PONG, 2, byteArrayOf(2))
        val w1 = MatchLanCodec.wrapLengthPrefixed(p1)
        val w2 = MatchLanCodec.wrapLengthPrefixed(p2)
        val stream = w1 + w2

        val frames = MatchLanCodec.readLengthPrefixedFrames(stream)
        assertEquals(2, frames.size)
        assertEquals(p1.size, frames[0].size)
        assertEquals(p2.size, frames[1].size)
    }
}
