package com.holoskirmish.core.protocol

const val LAN_MAGIC_0 = 0x48 // 'H'
const val LAN_MAGIC_1 = 0x4C // 'L'
const val LAN_VERSION = 0x01

enum class LanMsgType(val wireCode: Int) {
    JOIN(0x01),
    JOIN_ACK(0x02),
    CLIENT_WIFI_REPORT(0x03),
    MATCH_SNAPSHOT(0x04),
    RULES_UPDATE(0x05),
    AUDIT_BATCH(0x06),
    PING(0x07),
    PONG(0x08),
    PHASE_CHANGE(0x09);

    companion object {
        fun fromCode(code: Int): LanMsgType? = entries.find { it.wireCode == code }
    }
}

sealed interface LanMessage {
    data class Join(val playerId: Int, val teamId: Int, val callsign: String) : LanMessage
    data class JoinAck(val accepted: Boolean, val assignedId: Int, val matchSalt: Int) : LanMessage
    data class ClientWifiReport(val freqMhz: Int, val vpnActive: Boolean) : LanMessage
    data class MatchSnapshot(
        val matchPhase: Int,
        val salt: Int,
        val players: List<LanPlayerSummary>
    ) : LanMessage {
        // NOTE: Strictly adheres to physical stripping of any other player's ammoRemaining field.
        // LanPlayerSummary contains NO ammoRemaining field.
    }
    data class RulesUpdate(val matchSalt: Int, val maxHp: Int, val magCap: Int) : LanMessage
    data class AuditBatch(val eventsCount: Int, val payload: ByteArray) : LanMessage
    data class Ping(val timestampMs: Long) : LanMessage
    data class Pong(val timestampMs: Long) : LanMessage
    data class PhaseChange(val newPhase: Int) : LanMessage
}

data class LanPlayerSummary(
    val combatantId: Int,
    val teamId: Int,
    val hp: Int,
    val dead: Boolean,
    val oob: Boolean
    // ZERO ammoRemaining field here!
)

object MatchLanCodec {
    fun encode(msgType: LanMsgType, seq: Int, payload: ByteArray): ByteArray {
        val payloadLen = payload.size
        val totalSize = 2 + 1 + 1 + 2 + 2 + payloadLen + 2 // Magic(2) + Ver(1) + Type(1) + Seq(2) + Len(2) + Payload + CRC16(2)
        val buf = ByteArray(totalSize)
        buf[0] = LAN_MAGIC_0.toByte()
        buf[1] = LAN_MAGIC_1.toByte()
        buf[2] = LAN_VERSION.toByte()
        buf[3] = msgType.wireCode.toByte()
        writeU16LE(buf, 4, seq)
        writeU16LE(buf, 6, payloadLen)
        for (i in 0 until payloadLen) {
            buf[8 + i] = payload[i]
        }
        val crc = CrcAlgorithms.crc16CcittFalse(buf, 0, 8 + payloadLen)
        writeU16LE(buf, 8 + payloadLen, crc)
        return buf
    }

    fun decodeHeader(buf: ByteArray): Triple<LanMsgType, Int, Int>? {
        if (buf.size < 8) return null
        if ((buf[0].toInt() and 0xFF) != LAN_MAGIC_0 || (buf[1].toInt() and 0xFF) != LAN_MAGIC_1) return null
        if ((buf[2].toInt() and 0xFF) != LAN_VERSION) return null
        val msgType = LanMsgType.fromCode(buf[3].toInt() and 0xFF) ?: return null
        val seq = readU16LE(buf, 4)
        val len = readU16LE(buf, 6)
        return Triple(msgType, seq, len)
    }

    // Length-prefixed frame reading helper for stream processing: [frameLen: u16 LE][frameBytes]
    fun readLengthPrefixedFrames(stream: ByteArray): List<ByteArray> {
        val frames = mutableListOf<ByteArray>()
        var offset = 0
        while (offset + 2 <= stream.size) {
            val frameLen = readU16LE(stream, offset)
            if (offset + 2 + frameLen > stream.size) break
            val frameBytes = stream.copyOfRange(offset + 2, offset + 2 + frameLen)
            frames.add(frameBytes)
            offset += 2 + frameLen
        }
        return frames
    }

    fun wrapLengthPrefixed(frameBytes: ByteArray): ByteArray {
        val len = frameBytes.size
        val res = ByteArray(2 + len)
        writeU16LE(res, 0, len)
        for (i in 0 until len) {
            res[2 + i] = frameBytes[i]
        }
        return res
    }

    private fun writeU16LE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun readU16LE(buf: ByteArray, offset: Int): Int {
        return (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)
    }
}
