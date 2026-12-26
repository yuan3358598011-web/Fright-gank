package com.holoskirmish.core.protocol

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Cross-team byte-for-byte verification against C++ Host Runner output:
 * /home/antigravity/worktrees/hardware/firmware/mvp0/protocol/golden_vectors.json
 */
class HardwareGoldenCrossCheckTest {

    @Test
    fun verifyHardwareCppGoldenVectorsByteForByte() {
        val liveFile = File("/home/antigravity/worktrees/hardware/firmware/mvp0/protocol/golden_vectors.json")
        val json = if (liveFile.exists()) {
            liveFile.readText()
        } else {
            val stream = javaClass.classLoader?.getResourceAsStream("golden/hardware_golden_vectors.json")
            requireNotNull(stream) { "Bundled golden/hardware_golden_vectors.json resource missing" }
            stream.bufferedReader().use { it.readText() }
        }

        // 1. HoloTag-v2.1 28-bit vectors (3 vectors, big-endian 4-byte word)
        val holoHexes = extractFieldValues(json, "holotagV21Vectors", "hex")
        assertEquals(3, holoHexes.size, "Expected 3 HoloTag-v2.1 vectors")
        for (hex in holoHexes) {
            val word = hex.toUInt(16)
            val decoded = HoloTagCodec.decodeWord(word)
            assertNotNull(decoded, "Failed to decode C++ HoloTag vector: $hex")
            val reEncoded = HoloTagCodec.encodeWord(decoded)
            assertEquals(word, reEncoded, "Re-encoded HoloTag word mismatch for $hex")
        }

        // 2. GearLink 11 payload vectors (rawHex + cobsHex + exact payload unpack/repack)
        val rawHexes = extractFieldValues(json, "gearLinkVectors", "rawHex")
        val cobsHexes = extractFieldValues(json, "gearLinkVectors", "cobsHex")
        assertEquals(11, rawHexes.size, "Expected 11 GearLink raw vectors")
        assertEquals(11, cobsHexes.size, "Expected 11 GearLink COBS vectors")

        for (i in rawHexes.indices) {
            val rawBytes = hexToBytes(rawHexes[i])
            val cobsBytes = hexToBytes(cobsHexes[i])

            // Verify COBS decode matches C++ raw bytes
            val decodedFromCobs = ByteArray(GEAR_LINK_MAX_RAW_SIZE)
            val cobsOutLen = GearLinkCodec.cobsDecode(cobsBytes, cobsBytes.size, decodedFromCobs, decodedFromCobs.size)
            assertEquals(rawBytes.size, cobsOutLen, "COBS decoded length mismatch at #$i")
            assertContentEquals(rawBytes, decodedFromCobs.copyOf(cobsOutLen), "COBS decoded bytes mismatch at #$i")

            // Verify COBS re-encode matches C++ cobsHex
            val reCobs = ByteArray(GEAR_LINK_MAX_RAW_SIZE + 4)
            val reCobsLen = GearLinkCodec.cobsEncode(rawBytes, rawBytes.size, reCobs, reCobs.size)
            assertContentEquals(cobsBytes, reCobs.copyOf(reCobsLen), "COBS re-encode mismatch at #$i")

            // Verify GearLink raw decode + re-encode byte-for-byte
            val frame = GearLinkCodec.decodeRaw(rawBytes)
            assertNotNull(frame, "GearLink decodeRaw failed for C++ vector #$i: ${rawHexes[i]}")
            val reRaw = ByteArray(GEAR_LINK_MAX_RAW_SIZE)
            val reRawLen = GearLinkCodec.encodeRaw(frame, reRaw, reRaw.size)
            assertContentEquals(rawBytes, reRaw.copyOf(reRawLen), "GearLink encodeRaw mismatch at #$i")

            // Verify typed payload unpack succeeds for every message type
            val pBytes = frame.payload.copyOf(frame.payloadLen)
            when (frame.msgType) {
                GearLinkMsgType.EVT_HEARTBEAT -> {
                    val hb = GearLinkCodec.unpackEvtHeartbeat(pBytes)
                    assertNotNull(hb, "unpackEvtHeartbeat failed on C++ 17B heartbeat vector")
                    assertEquals(AMMO_HIDDEN_SENTINEL, hb.selfAmmo)
                    assertEquals(0x03, hb.magFlags)
                }
                GearLinkMsgType.EVT_HIT -> assertNotNull(GearLinkCodec.unpackEvtHit(pBytes))
                GearLinkMsgType.EVT_ELIMINATION -> assertNotNull(GearLinkCodec.unpackEvtElim(pBytes))
                GearLinkMsgType.EVT_RESPAWN_LOCAL -> assertNotNull(GearLinkCodec.unpackEvtRespawnLocal(pBytes))
                GearLinkMsgType.EVT_SHOT_FIRED -> assertNotNull(GearLinkCodec.unpackEvtShotFired(pBytes))
                GearLinkMsgType.EVT_TAMPER_OR_TEST -> assertNotNull(GearLinkCodec.unpackEvtTamperOrTest(pBytes))
                GearLinkMsgType.EVT_BIND_GEAR -> assertNotNull(GearLinkCodec.unpackEvtBindGear(pBytes))
                GearLinkMsgType.CMD_MATCH_CFG -> assertNotNull(GearLinkCodec.unpackCmdMatchCfg(pBytes))
                GearLinkMsgType.CMD_STATE_CTRL -> assertNotNull(GearLinkCodec.unpackCmdStateCtrl(pBytes))
                GearLinkMsgType.CMD_BIND_SYNC -> assertNotNull(GearLinkCodec.unpackCmdBindSync(pBytes))
                GearLinkMsgType.CMD_ACK, GearLinkMsgType.EVT_ACK -> assertNotNull(GearLinkCodec.unpackAck(pBytes))
                else -> {}
            }
        }

        // 3. TacticalHud 40B valid vectors exported by C++ runner
        val hudValidHexes = extractFieldValues(json, "tacticalHud40bValidVectors", "hex")
        assertTrue(hudValidHexes.size >= 16, "Expected >=16 HUD valid vectors from C++ runner")
        for (hex in hudValidHexes) {
            val bytes = hexToBytes(hex)
            val res = TacticalHudCodec.decode(bytes)
            assertTrue(res is TacticalHudCodec.HudDecodeResult.Success, "HUD valid vector failed: $hex -> $res")
            assertContentEquals(bytes, TacticalHudCodec.encode(res.model), "HUD re-encode mismatch: $hex")
        }

        // 4. TacticalHud 40B invalid vectors exported by C++ runner
        val hudInvalidHexes = extractFieldValues(json, "tacticalHud40bInvalidVectors", "hex")
        assertTrue(hudInvalidHexes.isNotEmpty(), "Expected HUD invalid vectors from C++ runner")
        for (hex in hudInvalidHexes) {
            val bytes = hexToBytes(hex)
            val res = TacticalHudCodec.decode(bytes)
            assertTrue(res is TacticalHudCodec.HudDecodeResult.Error, "HUD invalid vector unexpectedly accepted: $hex")
        }
    }

    private fun extractFieldValues(json: String, sectionName: String, fieldName: String): List<String> {
        val results = mutableListOf<String>()
        val sectionIdx = json.indexOf("\"$sectionName\"")
        if (sectionIdx == -1) return results
        val startIdx = json.indexOf('[', sectionIdx)
        if (startIdx == -1) return results
        var depth = 0
        var endIdx = -1
        for (i in startIdx until json.length) {
            when (json[i]) {
                '[' -> depth++
                ']' -> {
                    depth--
                    if (depth == 0) {
                        endIdx = i
                        break
                    }
                }
            }
        }
        if (endIdx == -1) return results
        val sub = json.substring(startIdx, endIdx)
        val regex = "\"$fieldName\"\\s*:\\s*\"([0-9a-fA-F]+)\"".toRegex()
        for (m in regex.findAll(sub)) {
            results.add(m.groupValues[1])
        }
        return results
    }

    private fun hexToBytes(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        for (i in hex.indices step 2) {
            out[i / 2] = ((hex[i].digitToInt(16) shl 4) or hex[i + 1].digitToInt(16)).toByte()
        }
        return out
    }
}
