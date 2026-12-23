package com.holoskirmish.app.gear

import com.holoskirmish.core.protocol.GearLinkCodec
import com.holoskirmish.core.protocol.GearLinkFrame
import com.holoskirmish.core.protocol.GEAR_LINK_MAX_RAW_SIZE

class CobsStreamAccumulator(
    private val onFrameDecoded: (GearLinkFrame) -> Unit
) {
    private val buffer = ByteArray(256)
    private var writePos = 0

    fun feed(data: ByteArray, length: Int = data.size) {
        for (i in 0 until length) {
            val b = data[i]
            if (b == 0.toByte()) {
                if (writePos > 0) {
                    processPacket(buffer, writePos)
                    writePos = 0
                }
            } else {
                if (writePos < buffer.size) {
                    buffer[writePos++] = b
                } else {
                    writePos = 0
                }
            }
        }
    }

    private fun processPacket(packetBuf: ByteArray, length: Int) {
        val decodedBuf = ByteArray(GEAR_LINK_MAX_RAW_SIZE)
        val decodedLen = GearLinkCodec.cobsDecode(packetBuf, length, decodedBuf, decodedBuf.size)
        if (decodedLen <= 0) return
        val frame = GearLinkCodec.decodeRaw(decodedBuf, decodedLen) ?: return
        onFrameDecoded(frame)
    }

    fun reset() {
        writePos = 0
    }
}
