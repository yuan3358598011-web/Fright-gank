package com.holoskirmish.core.protocol

object CrcAlgorithms {
    fun crc8Maxim(data: ByteArray, offset: Int = 0, len: Int = data.size - offset): Int {
        var crc = 0x00
        for (i in 0 until len) {
            crc = crc xor (data[offset + i].toInt() and 0xFF)
            for (j in 0 until 8) {
                crc = if ((crc and 0x01) != 0) {
                    (crc ushr 1) xor 0x8C
                } else {
                    crc ushr 1
                }
            }
        }
        return crc and 0xFF
    }

    fun crc16CcittFalse(data: ByteArray, offset: Int = 0, len: Int = data.size - offset): Int {
        var crc = 0xFFFF
        for (i in 0 until len) {
            crc = crc xor ((data[offset + i].toInt() and 0xFF) shl 8)
            for (j in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc and 0xFFFF
    }

    fun crc32Ieee(data: ByteArray, offset: Int = 0, len: Int = data.size - offset): UInt {
        var crc = 0xFFFFFFFFu
        for (i in 0 until len) {
            val b = (data[offset + i].toUInt() and 0xFFu)
            crc = crc xor b
            for (j in 0 until 8) {
                crc = if ((crc and 1u) != 0u) {
                    (crc shr 1) xor 0xEDB88320u
                } else {
                    crc shr 1
                }
            }
        }
        return crc xor 0xFFFFFFFFu
    }
}
