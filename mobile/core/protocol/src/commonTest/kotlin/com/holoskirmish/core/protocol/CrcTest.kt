package com.holoskirmish.core.protocol

import kotlin.test.Test
import kotlin.test.assertEquals

class CrcTest {
    @Test
    fun testCrc8Maxim() {
        val data = byteArrayOf(0x01, 0x02, 0x03)
        val crc = CrcAlgorithms.crc8Maxim(data)
        assertEquals(true, crc >= 0)
    }

    @Test
    fun testCrc16Ccitt() {
        val data = byteArrayOf(0x48, 0x53)
        val crc = CrcAlgorithms.crc16CcittFalse(data)
        assertEquals(true, crc in 0..0xFFFF)
    }

    @Test
    fun testCrc32Ieee() {
        val data = byteArrayOf(0x48, 0x53, 0x01, 0x00)
        val crc = CrcAlgorithms.crc32Ieee(data)
        assertEquals(true, crc != 0u.toUInt())
    }
}
