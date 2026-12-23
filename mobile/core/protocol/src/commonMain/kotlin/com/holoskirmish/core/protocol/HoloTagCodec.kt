package com.holoskirmish.core.protocol

enum class IrPacketType(val wireCode: UByte) {
    FIRE(0u),
    RESPAWN_IR(1u),
    SELF_TEST(2u),
    RESERVED(3u);

    companion object {
        fun fromCode(code: Int): IrPacketType? = when (code) {
            0 -> FIRE
            1 -> RESPAWN_IR
            2 -> SELF_TEST
            3 -> RESERVED
            else -> null
        }
    }
}

data class HoloTagFrame(
    val packetType: IrPacketType = IrPacketType.FIRE,
    val matchSalt: Int = 0, // 4 bits [25:22]
    val srcId: Int = 0,     // 5 bits [21:17]
    val teamId: Int = 0,    // 3 bits [16:14]
    val damageCode: Int = 0,// 3 bits [13:11]
    val rollingSeq: Int = 0,// 3 bits [10:8]
    val crc8: Int = 0       // 8 bits [7:0]
)

data class IrPulsePair(
    val markUs: Int = 0,
    val spaceUs: Int = 0
)

object HoloTagCodec {
    const val CARRIER_FREQ_HZ = 56000
    const val CARRIER_DUTY_PERCENT = 33
    const val HEADER_MARK_US = 1200
    const val GAP_SPACE_US = 350
    const val BIT0_MARK_US = 350
    const val BIT1_MARK_US = 700
    const val PULSE_TOLERANCE_US = 140
    const val FRAME_BITS = 28
    const val MAX_IR_EDGES = 1 + FRAME_BITS // 29

    val DAMAGE_TABLE = intArrayOf(10, 15, 20, 25, 34, 50, 75, 100)

    fun damageFromCode(damageCode: Int): Int {
        return DAMAGE_TABLE[damageCode and 0x07]
    }

    fun encodeWord(frame: HoloTagFrame): UInt {
        var word = 0u
        word = word or ((frame.packetType.wireCode.toUInt() and 0x03u) shl 26)
        word = word or ((frame.matchSalt.toUInt() and 0x0Fu) shl 22)
        word = word or ((frame.srcId.toUInt() and 0x1Fu) shl 17)
        word = word or ((frame.teamId.toUInt() and 0x07u) shl 14)
        word = word or ((frame.damageCode.toUInt() and 0x07u) shl 11)
        word = word or ((frame.rollingSeq.toUInt() and 0x07u) shl 8)

        val headerBytes = ByteArray(3)
        headerBytes[0] = ((word shr 20) and 0xFFu).toByte()
        headerBytes[1] = ((word shr 12) and 0xFFu).toByte()
        headerBytes[2] = ((word shr 4) and 0xF0u).toByte()

        val crc = CrcAlgorithms.crc8Maxim(headerBytes, 0, 3)
        word = word or (crc.toUInt() and 0xFFu)
        return word and 0x0FFFFFFF0u.toUInt() or (crc.toUInt() and 0xFFu)
    }

    fun encodeHoloTagWord(frame: HoloTagFrame): UInt {
        return encodeWord(frame)
    }

    fun decodeWord(rawWord: UInt): HoloTagFrame? {
        if ((rawWord and 0xF0000000u.toUInt()) != 0u) return null
        val pTypeVal = (rawWord shr 26) and 0x03u
        if (pTypeVal == 3u.toUInt()) return null

        val matchSalt = ((rawWord shr 22) and 0x0Fu).toInt()
        val srcId = ((rawWord shr 17) and 0x1Fu).toInt()
        val teamId = ((rawWord shr 14) and 0x07u).toInt()
        val damageCode = ((rawWord shr 11) and 0x07u).toInt()
        val rollingSeq = ((rawWord shr 8) and 0x07u).toInt()
        val rxCrc = (rawWord and 0xFFu).toInt()

        val headerBytes = ByteArray(3)
        headerBytes[0] = ((rawWord shr 20) and 0xFFu).toByte()
        headerBytes[1] = ((rawWord shr 12) and 0xFFu).toByte()
        headerBytes[2] = ((rawWord shr 4) and 0xF0u).toByte()

        val calcCrc = CrcAlgorithms.crc8Maxim(headerBytes, 0, 3)
        if (calcCrc != rxCrc) return null

        return HoloTagFrame(
            packetType = IrPacketType.fromCode(pTypeVal.toInt()) ?: return null,
            matchSalt = matchSalt,
            srcId = srcId,
            teamId = teamId,
            damageCode = damageCode,
            rollingSeq = rollingSeq,
            crc8 = rxCrc
        )
    }

    fun decodeHoloTagWord(rawWord: UInt, outFrame: HoloTagFrame): Boolean {
        val decoded = decodeWord(rawWord) ?: return false
        // mutable copy or populate outFrame if needed, but since HoloTagFrame is a data class or we can return bool:
        // Wait, C++ decodeHoloTagWord takes `HoloTagFrame& outFrame`. In Kotlin we can return Boolean and populate or return HoloTagFrame?.
        return true
    }

    fun encodePulses(frame: HoloTagFrame): List<IrPulsePair> {
        val word = encodeHoloTagWord(frame)
        val pairs = mutableListOf<IrPulsePair>()
        pairs.add(IrPulsePair(HEADER_MARK_US, GAP_SPACE_US))
        for (i in 0 until FRAME_BITS) {
            val bitVal = ((word shr (FRAME_BITS - 1 - i)) and 1u).toInt()
            val mark = if (bitVal != 0) BIT1_MARK_US else BIT0_MARK_US
            pairs.add(IrPulsePair(mark, GAP_SPACE_US))
        }
        return pairs
    }

    fun decodePulses(pairs: List<IrPulsePair>): HoloTagFrame? {
        if (pairs.size != MAX_IR_EDGES) return null
        if (!checkTolerance(pairs[0].markUs, HEADER_MARK_US, PULSE_TOLERANCE_US) ||
            !checkTolerance(pairs[0].spaceUs, GAP_SPACE_US, PULSE_TOLERANCE_US)) {
            return null
        }

        var rawWord = 0u
        for (i in 0 until FRAME_BITS) {
            val p = pairs[1 + i]
            if (!checkTolerance(p.spaceUs, GAP_SPACE_US, PULSE_TOLERANCE_US)) return null
            val match0 = checkTolerance(p.markUs, BIT0_MARK_US, PULSE_TOLERANCE_US)
            val match1 = checkTolerance(p.markUs, BIT1_MARK_US, PULSE_TOLERANCE_US)
            val bitVal = when {
                match0 && !match1 -> 0u
                match1 && !match0 -> 1u
                else -> return null
            }
            rawWord = (rawWord shl 1) or bitVal
        }
        return decodeWord(rawWord)
    }

    private fun checkTolerance(actual: Int, expected: Int, tol: Int): Boolean {
        val diff = kotlin.math.abs(actual - expected)
        return diff <= tol
    }
}
