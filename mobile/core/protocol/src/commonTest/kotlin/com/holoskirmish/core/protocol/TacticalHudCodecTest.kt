package com.holoskirmish.core.protocol

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TacticalHudCodecTest {
    @Test
    fun testGoldenJsonVectors() {
        val liveFile = File("/home/antigravity/worktrees/glasses/specs/TACTICAL_HUD_40B_GOLDEN.json")
        val content = if (liveFile.exists()) {
            liveFile.readText()
        } else {
            val stream = javaClass.classLoader?.getResourceAsStream("golden/TACTICAL_HUD_40B_GOLDEN.json")
            requireNotNull(stream) { "Bundled golden/TACTICAL_HUD_40B_GOLDEN.json resource missing" }
            stream.bufferedReader().use { it.readText() }
        }

        // Test HP Rounding vectors
        assertEquals(1, TacticalHudCodec.computeSafeHpPct(1, 200))
        assertEquals(0, TacticalHudCodec.computeSafeHpPct(0, 100))
        assertEquals(33, TacticalHudCodec.computeSafeHpPct(1, 3))
        assertEquals(67, TacticalHudCodec.computeSafeHpPct(2, 3))
        assertEquals(50, TacticalHudCodec.computeSafeHpPct(50, 100))
        assertEquals(100, TacticalHudCodec.computeSafeHpPct(199, 200))

        val validHexes = extractHexVectors(content, "validVectors")
        assertEquals(16, validHexes.size)
        for (hex in validHexes) {
            val bytes = hexToBytes(hex)
            assertEquals(40, bytes.size)
            val result = TacticalHudCodec.decode(bytes)
            assertTrue(result is TacticalHudCodec.HudDecodeResult.Success, "Valid vector failed: $hex, result: $result")
            // Verify roundtrip consistency byte-by-byte
            val reEncoded = TacticalHudCodec.encode(result.model)
            assertTrue(reEncoded.contentEquals(bytes), "Roundtrip re-encode mismatch for valid vector: $hex")
        }

        val invalidHexes = extractHexVectors(content, "invalidVectors")
        assertEquals(20, invalidHexes.size)
        for (hex in invalidHexes) {
            val bytes = hexToBytes(hex)
            val result = TacticalHudCodec.decode(bytes)
            assertTrue(result is TacticalHudCodec.HudDecodeResult.Error, "Invalid vector expected error but succeeded: $hex")
        }
    }

    private fun extractHexVectors(json: String, sectionName: String): List<String> {
        val results = mutableListOf<String>()
        val sectionIndex = json.indexOf("\"$sectionName\"")
        if (sectionIndex == -1) return results
        val startIndex = json.indexOf('[', sectionIndex)
        if (startIndex == -1) return results

        var depth = 0
        var endIndex = -1
        for (i in startIndex until json.length) {
            when (json[i]) {
                '[' -> depth++
                ']' -> {
                    depth--
                    if (depth == 0) {
                        endIndex = i
                        break
                    }
                }
            }
        }
        if (endIndex == -1) return results
        val sub = json.substring(startIndex, endIndex)
        val regex = "\"hex\"\\s*:\\s*\"([0-9a-fA-F]+)\"".toRegex()
        for (match in regex.findAll(sub)) {
            results.add(match.groupValues[1])
        }
        return results
    }

    private fun hexToBytes(hex: String): ByteArray {
        val len = hex.length
        val data = ByteArray(len / 2)
        for (i in 0 until len step 2) {
            data[i / 2] = ((hex[i].digitToInt(16) shl 4) + hex[i + 1].digitToInt(16)).toByte()
        }
        return data
    }
}
