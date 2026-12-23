package com.holoskirmish.core.protocol

import com.holoskirmish.core.ports.*

const val GEAR_LINK_MAGIC = 0xA5
const val GEAR_LINK_VERSION = 0x01
const val GEAR_LINK_HEADER_SIZE = 8
const val GEAR_LINK_MAC_SIZE = 4
const val GEAR_LINK_CRC_SIZE = 2
const val GEAR_LINK_OVERHEAD = GEAR_LINK_HEADER_SIZE + GEAR_LINK_MAC_SIZE + GEAR_LINK_CRC_SIZE // 14
const val GEAR_LINK_MAX_RAW_SIZE = 64
const val GEAR_LINK_MAX_PAYLOAD_SIZE = GEAR_LINK_MAX_RAW_SIZE - GEAR_LINK_OVERHEAD // 50

object GearLinkFlags {
    const val MAC_MODE = 1
    const val RESERVED_MASK = 0xFE
}

enum class GearLinkMsgType(val wireCode: Int) {
    EVT_HIT(0x01),
    EVT_ELIMINATION(0x02),
    EVT_HEARTBEAT(0x03),
    EVT_RESPAWN_LOCAL(0x04),
    EVT_SHOT_FIRED(0x05),
    EVT_TAMPER_OR_TEST(0x06),
    EVT_ACK(0x07),
    EVT_BIND_GEAR(0x08),
    CMD_MATCH_CFG(0x81),
    CMD_STATE_CTRL(0x82),
    CMD_BIND_SYNC(0x83),
    CMD_ACK(0x84),
    CMD_SELF_TEST(0x85);

    companion object {
        fun fromCode(code: Int): GearLinkMsgType? = entries.find { it.wireCode == code }
    }
}

data class GearLinkFrame(
    val ver: Int = GEAR_LINK_VERSION,
    val msgType: GearLinkMsgType = GearLinkMsgType.EVT_HEARTBEAT,
    val flags: Int = 0,
    val seq: Int = 0,
    val payloadLen: Int = 0,
    val payload: ByteArray = ByteArray(GEAR_LINK_MAX_PAYLOAD_SIZE),
    val mac32: UInt = 0u
)

data class EvtHitPayload(
    val eventSeq: Int = 0,
    val uptimeMs: UInt = 0u,
    val matchSalt: Int = 0,
    val srcId: Int = 0,
    val teamId: Int = 0,
    val damageCode: Int = 0,
    val rollingSeq: Int = 0,
    val zoneMask: Int = 0,
    val localHpAfter: Int = 0
) {
    companion object { const val SIZE = 13 }
}

data class EvtElimPayload(
    val eventSeq: Int = 0,
    val uptimeMs: UInt = 0u,
    val killerSrcId: Int = 0,
    val killerTeamId: Int = 0,
    val zoneMask: Int = 0,
    val lockLatencyUs: Int = 0
) {
    companion object { const val SIZE = 11 }
}

data class EvtHeartbeatPayload(
    val uptimeMs: UInt = 0u,
    val hubState: Int = 0,
    val localHp: Int = 100,
    val maxHp: Int = 100,
    val vestBattMv: Int = 5000,
    val gunBattMv: Int = 5000,
    val onlineMask: Int = 0x01,
    val tamperMask: Int = 0x00,
    val ammoPolicy: SelfAmmoHudPolicy = SelfAmmoHudPolicy.HIDE_ALL,
    val selfAmmo: Int = AMMO_HIDDEN_SENTINEL,
    val magFlags: Int = 0
) {
    companion object { const val SIZE = 17 }
}

data class EvtRespawnLocalPayload(
    val eventSeq: Int = 0,
    val uptimeMs: UInt = 0u,
    val beaconId: Int = 0,
    val teamId: Int = 0,
    val bleRssi: Int = 0,
    val irVerified: Int = 0,
    val respawnReason: Int = 0
) {
    companion object { const val SIZE = 12 }
}

data class EvtShotFiredPayload(
    val eventSeq: Int = 0,
    val uptimeMs: UInt = 0u,
    val shotsDelta: Int = 1,
    val selfAmmo: Int = AMMO_HIDDEN_SENTINEL,
    val magFlags: Int = 0,
    val cancelledSpawnProtect: Int = 0
) {
    companion object { const val SIZE = 11 }
}

data class EvtTamperOrTestPayload(
    val eventSeq: Int = 0,
    val uptimeMs: UInt = 0u,
    val kind: Int = 0,
    val tamperMask: Int = 0,
    val testResult: Int = 0,
    val rxCount: Int = 0
) {
    companion object { const val SIZE = 10 }
}

data class EvtBindGearPayload(
    val uptimeMs: UInt = 0u,
    val blasterMac: ByteArray = ByteArray(6),
    val hitRigMac: ByteArray = ByteArray(6),
    val helmetMac: ByteArray = ByteArray(6),
    val hwTier: Int = 0
) {
    companion object { const val SIZE = 23 }
}

data class CmdMatchCfgPayload(
    val matchSalt: Int = 0,
    val playerId: Int = 1,
    val teamId: Int = 1,
    val irPowerTier: EmitterPowerTier = EmitterPowerTier.INDOOR_18MA,
    val ammoPolicy: SelfAmmoHudPolicy = SelfAmmoHudPolicy.HIDE_ALL,
    val reloadMode: Int = 0,
    val respawnPolicy: RespawnPolicy = RespawnPolicy.MVP0_AUTO_TIMER,
    val respawnCountdownS: Int = 10,
    val spawnProtectS: Int = 3,
    val magCapacity: Int = 30,
    val maxHp: Int = 100,
    val browLuxMode: BrightnessTier = BrightnessTier.INDOOR,
    val hostEpochMs: ULong = 0UL
) {
    companion object { const val SIZE = 22 }
}

data class CmdStateCtrlPayload(
    val lockMask: Int = 0,
    val hpSync: Int = 0xFF,
    val redHaloCmd: Int = 0,
    val respawnTrigger: Int = 0
) {
    companion object { const val SIZE = 4 }
}

data class CmdBindSyncPayload(
    val combatantId: Int = 0,
    val blasterMac: ByteArray = ByteArray(6),
    val helmetMac: ByteArray = ByteArray(6),
    val lockForMatch: Int = 0
) {
    companion object { const val SIZE = 14 }
}

data class AckPayload(
    val ackSeq: Int = 0,
    val ackEventSeq: Int = 0,
    val status: Int = 0
) {
    companion object { const val SIZE = 5 }
}

object GearLinkCodec {
    fun encodeRaw(frame: GearLinkFrame, outBuf: ByteArray, outCap: Int): Int {
        if (frame.ver != GEAR_LINK_VERSION) return 0
        if ((frame.flags and GearLinkFlags.RESERVED_MASK) != 0) return 0
        val macMode = (frame.flags and GearLinkFlags.MAC_MODE) != 0
        if (!macMode && frame.mac32 != 0u) return 0
        if (frame.payloadLen > GEAR_LINK_MAX_PAYLOAD_SIZE) return 0
        val totalSize = GEAR_LINK_HEADER_SIZE + frame.payloadLen + GEAR_LINK_MAC_SIZE + GEAR_LINK_CRC_SIZE
        if (outCap < totalSize) return 0

        outBuf[0] = GEAR_LINK_MAGIC.toByte()
        outBuf[1] = frame.ver.toByte()
        outBuf[2] = frame.msgType.wireCode.toByte()
        outBuf[3] = frame.flags.toByte()
        writeU16LE(outBuf, 4, frame.seq)
        outBuf[6] = frame.payloadLen.toByte()
        outBuf[7] = 0x00

        for (i in 0 until frame.payloadLen) {
            outBuf[8 + i] = frame.payload[i]
        }

        val macOffset = 8 + frame.payloadLen
        writeU32LE(outBuf, macOffset, frame.mac32)

        val crcOffset = macOffset + GEAR_LINK_MAC_SIZE
        val crc = CrcAlgorithms.crc16CcittFalse(outBuf, 0, crcOffset)
        writeU16LE(outBuf, crcOffset, crc)

        return totalSize
    }

    fun decodeRaw(inBuf: ByteArray, inLen: Int = inBuf.size): GearLinkFrame? {
        if (inLen < GEAR_LINK_OVERHEAD || inLen > GEAR_LINK_MAX_RAW_SIZE) return null
        if ((inBuf[0].toInt() and 0xFF) != GEAR_LINK_MAGIC) return null
        if ((inBuf[1].toInt() and 0xFF) != GEAR_LINK_VERSION) return null

        val flags = inBuf[3].toInt() and 0xFF
        if ((flags and GearLinkFlags.RESERVED_MASK) != 0) return null

        val payloadLen = inBuf[6].toInt() and 0xFF
        if (payloadLen > GEAR_LINK_MAX_PAYLOAD_SIZE) return null

        val expectedLen = GEAR_LINK_HEADER_SIZE + payloadLen + GEAR_LINK_MAC_SIZE + GEAR_LINK_CRC_SIZE
        if (inLen != expectedLen) return null

        val rsv0 = inBuf[7].toInt() and 0xFF
        if (rsv0 != 0x00) return null

        val macOffset = 8 + payloadLen
        val mac32 = readU32LE(inBuf, macOffset)
        val macMode = (flags and GearLinkFlags.MAC_MODE) != 0
        if (!macMode && mac32 != 0u) return null

        val crcOffset = macOffset + GEAR_LINK_MAC_SIZE
        val rxCrc = readU16LE(inBuf, crcOffset)
        val calcCrc = CrcAlgorithms.crc16CcittFalse(inBuf, 0, crcOffset)
        if (rxCrc != calcCrc) return null

        val payload = ByteArray(GEAR_LINK_MAX_PAYLOAD_SIZE)
        for (i in 0 until payloadLen) {
            payload[i] = inBuf[8 + i]
        }

        val msgType = GearLinkMsgType.fromCode(inBuf[2].toInt() and 0xFF) ?: return null

        return GearLinkFrame(
            ver = inBuf[1].toInt() and 0xFF,
            msgType = msgType,
            flags = flags,
            seq = readU16LE(inBuf, 4),
            payloadLen = payloadLen,
            payload = payload,
            mac32 = mac32
        )
    }

    fun cobsEncode(inBuf: ByteArray, inLen: Int = inBuf.size, outBuf: ByteArray, outCap: Int): Int {
        var readIndex = 0
        var writeIndex = 1
        var codeIndex = 0
        var code = 1

        while (readIndex < inLen) {
            if (writeIndex >= outCap) return 0
            if (inBuf[readIndex] == 0.toByte()) {
                outBuf[codeIndex] = code.toByte()
                codeIndex = writeIndex++
                code = 1
                readIndex++
            } else {
                outBuf[writeIndex++] = inBuf[readIndex++]
                code++
                if (code == 0xFF) {
                    if (codeIndex >= outCap) return 0
                    outBuf[codeIndex] = code.toByte()
                    codeIndex = writeIndex++
                    code = 1
                }
            }
        }
        if (codeIndex >= outCap) return 0
        outBuf[codeIndex] = code.toByte()
        return writeIndex
    }

    fun cobsDecode(inBuf: ByteArray, inLen: Int = inBuf.size, outBuf: ByteArray, outCap: Int): Int {
        if (inLen == 0) return 0
        var readIndex = 0
        var writeIndex = 0

        while (readIndex < inLen) {
            val code = inBuf[readIndex++].toInt() and 0xFF
            if (code == 0) return 0
            val copyBytes = code - 1
            if (readIndex + copyBytes > inLen) return 0
            if (writeIndex + copyBytes > outCap) return 0

            for (i in 0 until copyBytes) {
                outBuf[writeIndex++] = inBuf[readIndex++]
            }

            if (code < 0xFF && readIndex < inLen) {
                if (writeIndex >= outCap) return 0
                outBuf[writeIndex++] = 0.toByte()
            }
        }
        return writeIndex
    }

    fun packEvtHit(p: EvtHitPayload, out: ByteArray, cap: Int): Int {
        if (cap < EvtHitPayload.SIZE) return 0
        writeU16LE(out, 0, p.eventSeq)
        writeU32LE(out, 2, p.uptimeMs)
        out[6] = p.matchSalt.toByte()
        out[7] = p.srcId.toByte()
        out[8] = p.teamId.toByte()
        out[9] = p.damageCode.toByte()
        out[10] = p.rollingSeq.toByte()
        out[11] = p.zoneMask.toByte()
        out[12] = p.localHpAfter.toByte()
        return EvtHitPayload.SIZE
    }

    fun unpackEvtHit(inBuf: ByteArray, len: Int = inBuf.size): EvtHitPayload? {
        if (len != EvtHitPayload.SIZE) return null
        return EvtHitPayload(
            eventSeq = readU16LE(inBuf, 0),
            uptimeMs = readU32LE(inBuf, 2),
            matchSalt = inBuf[6].toInt() and 0xFF,
            srcId = inBuf[7].toInt() and 0xFF,
            teamId = inBuf[8].toInt() and 0xFF,
            damageCode = inBuf[9].toInt() and 0xFF,
            rollingSeq = inBuf[10].toInt() and 0xFF,
            zoneMask = inBuf[11].toInt() and 0xFF,
            localHpAfter = inBuf[12].toInt() and 0xFF
        )
    }

    fun packEvtElim(p: EvtElimPayload, out: ByteArray, cap: Int): Int {
        if (cap < EvtElimPayload.SIZE) return 0
        writeU16LE(out, 0, p.eventSeq)
        writeU32LE(out, 2, p.uptimeMs)
        out[6] = p.killerSrcId.toByte()
        out[7] = p.killerTeamId.toByte()
        out[8] = p.zoneMask.toByte()
        writeU16LE(out, 9, p.lockLatencyUs)
        return EvtElimPayload.SIZE
    }

    fun unpackEvtElim(inBuf: ByteArray, len: Int = inBuf.size): EvtElimPayload? {
        if (len != EvtElimPayload.SIZE) return null
        return EvtElimPayload(
            eventSeq = readU16LE(inBuf, 0),
            uptimeMs = readU32LE(inBuf, 2),
            killerSrcId = inBuf[6].toInt() and 0xFF,
            killerTeamId = inBuf[7].toInt() and 0xFF,
            zoneMask = inBuf[8].toInt() and 0xFF,
            lockLatencyUs = readU16LE(inBuf, 9)
        )
    }

    fun packEvtHeartbeat(p: EvtHeartbeatPayload, out: ByteArray, cap: Int): Int {
        if (cap < EvtHeartbeatPayload.SIZE) return 0
        writeU32LE(out, 0, p.uptimeMs)
        out[4] = p.hubState.toByte()
        out[5] = p.localHp.toByte()
        out[6] = p.maxHp.toByte()
        writeU16LE(out, 7, p.vestBattMv)
        writeU16LE(out, 9, p.gunBattMv)
        out[11] = p.onlineMask.toByte()
        out[12] = p.tamperMask.toByte()
        out[13] = p.ammoPolicy.ordinal.toByte()
        val ammoVal = if (p.ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL) AMMO_HIDDEN_SENTINEL else p.selfAmmo
        writeU16LE(out, 14, ammoVal)
        out[16] = p.magFlags.toByte()
        return EvtHeartbeatPayload.SIZE
    }

    fun unpackEvtHeartbeat(inBuf: ByteArray, len: Int = inBuf.size): EvtHeartbeatPayload? {
        if (len != EvtHeartbeatPayload.SIZE) return null
        val policyVal = inBuf[13].toInt() and 0xFF
        val policy = SelfAmmoHudPolicy.entries.getOrNull(policyVal) ?: return null
        return EvtHeartbeatPayload(
            uptimeMs = readU32LE(inBuf, 0),
            hubState = inBuf[4].toInt() and 0xFF,
            localHp = inBuf[5].toInt() and 0xFF,
            maxHp = inBuf[6].toInt() and 0xFF,
            vestBattMv = readU16LE(inBuf, 7),
            gunBattMv = readU16LE(inBuf, 9),
            onlineMask = inBuf[11].toInt() and 0xFF,
            tamperMask = inBuf[12].toInt() and 0xFF,
            ammoPolicy = policy,
            selfAmmo = readU16LE(inBuf, 14),
            magFlags = inBuf[16].toInt() and 0xFF
        )
    }

    fun packEvtRespawnLocal(p: EvtRespawnLocalPayload, out: ByteArray, cap: Int): Int {
        if (cap < EvtRespawnLocalPayload.SIZE) return 0
        writeU16LE(out, 0, p.eventSeq)
        writeU32LE(out, 2, p.uptimeMs)
        writeU16LE(out, 6, p.beaconId)
        out[8] = p.teamId.toByte()
        out[9] = p.bleRssi.toByte()
        out[10] = p.irVerified.toByte()
        out[11] = p.respawnReason.toByte()
        return EvtRespawnLocalPayload.SIZE
    }

    fun unpackEvtRespawnLocal(inBuf: ByteArray, len: Int = inBuf.size): EvtRespawnLocalPayload? {
        if (len != EvtRespawnLocalPayload.SIZE) return null
        return EvtRespawnLocalPayload(
            eventSeq = readU16LE(inBuf, 0),
            uptimeMs = readU32LE(inBuf, 2),
            beaconId = readU16LE(inBuf, 6),
            teamId = inBuf[8].toInt() and 0xFF,
            bleRssi = inBuf[9].toInt().let { if (it > 127) it - 256 else it },
            irVerified = inBuf[10].toInt() and 0xFF,
            respawnReason = inBuf[11].toInt() and 0xFF
        )
    }

    fun packEvtShotFired(p: EvtShotFiredPayload, out: ByteArray, cap: Int): Int {
        if (cap < EvtShotFiredPayload.SIZE) return 0
        writeU16LE(out, 0, p.eventSeq)
        writeU32LE(out, 2, p.uptimeMs)
        out[6] = p.shotsDelta.toByte()
        writeU16LE(out, 7, p.selfAmmo)
        out[9] = p.magFlags.toByte()
        out[10] = p.cancelledSpawnProtect.toByte()
        return EvtShotFiredPayload.SIZE
    }

    fun unpackEvtShotFired(inBuf: ByteArray, len: Int = inBuf.size): EvtShotFiredPayload? {
        if (len != EvtShotFiredPayload.SIZE) return null
        return EvtShotFiredPayload(
            eventSeq = readU16LE(inBuf, 0),
            uptimeMs = readU32LE(inBuf, 2),
            shotsDelta = inBuf[6].toInt() and 0xFF,
            selfAmmo = readU16LE(inBuf, 7),
            magFlags = inBuf[9].toInt() and 0xFF,
            cancelledSpawnProtect = inBuf[10].toInt() and 0xFF
        )
    }

    fun packEvtTamperOrTest(p: EvtTamperOrTestPayload, out: ByteArray, cap: Int): Int {
        if (cap < EvtTamperOrTestPayload.SIZE) return 0
        writeU16LE(out, 0, p.eventSeq)
        writeU32LE(out, 2, p.uptimeMs)
        out[6] = p.kind.toByte()
        out[7] = p.tamperMask.toByte()
        out[8] = p.testResult.toByte()
        out[9] = p.rxCount.toByte()
        return EvtTamperOrTestPayload.SIZE
    }

    fun unpackEvtTamperOrTest(inBuf: ByteArray, len: Int = inBuf.size): EvtTamperOrTestPayload? {
        if (len != EvtTamperOrTestPayload.SIZE) return null
        return EvtTamperOrTestPayload(
            eventSeq = readU16LE(inBuf, 0),
            uptimeMs = readU32LE(inBuf, 2),
            kind = inBuf[6].toInt() and 0xFF,
            tamperMask = inBuf[7].toInt() and 0xFF,
            testResult = inBuf[8].toInt() and 0xFF,
            rxCount = inBuf[9].toInt() and 0xFF
        )
    }

    fun packEvtBindGear(p: EvtBindGearPayload, out: ByteArray, cap: Int): Int {
        if (cap < EvtBindGearPayload.SIZE) return 0
        writeU32LE(out, 0, p.uptimeMs)
        for (i in 0 until 6) out[4 + i] = p.blasterMac[i]
        for (i in 0 until 6) out[10 + i] = p.hitRigMac[i]
        for (i in 0 until 6) out[16 + i] = p.helmetMac[i]
        out[22] = p.hwTier.toByte()
        return EvtBindGearPayload.SIZE
    }

    fun unpackEvtBindGear(inBuf: ByteArray, len: Int = inBuf.size): EvtBindGearPayload? {
        if (len != EvtBindGearPayload.SIZE) return null
        val blaster = ByteArray(6)
        val hitRig = ByteArray(6)
        val helmet = ByteArray(6)
        for (i in 0 until 6) blaster[i] = inBuf[4 + i]
        for (i in 0 until 6) hitRig[i] = inBuf[10 + i]
        for (i in 0 until 6) helmet[i] = inBuf[16 + i]
        return EvtBindGearPayload(
            uptimeMs = readU32LE(inBuf, 0),
            blasterMac = blaster,
            hitRigMac = hitRig,
            helmetMac = helmet,
            hwTier = inBuf[22].toInt() and 0xFF
        )
    }

    fun packCmdMatchCfg(p: CmdMatchCfgPayload, out: ByteArray, cap: Int): Int {
        if (cap < CmdMatchCfgPayload.SIZE) return 0
        out[0] = p.matchSalt.toByte()
        out[1] = p.playerId.toByte()
        out[2] = p.teamId.toByte()
        out[3] = p.irPowerTier.ordinal.toByte()
        out[4] = p.ammoPolicy.ordinal.toByte()
        out[5] = p.reloadMode.toByte()
        out[6] = p.respawnPolicy.ordinal.toByte()
        writeU16LE(out, 7, p.respawnCountdownS)
        out[9] = p.spawnProtectS.toByte()
        writeU16LE(out, 10, p.magCapacity)
        out[12] = p.maxHp.toByte()
        out[13] = p.browLuxMode.ordinal.toByte()
        var epoch = p.hostEpochMs
        for (i in 0 until 8) {
            out[14 + i] = ((epoch shr (8 * i)) and 0xFFuL).toByte()
        }
        return CmdMatchCfgPayload.SIZE
    }

    fun unpackCmdMatchCfg(inBuf: ByteArray, len: Int = inBuf.size): CmdMatchCfgPayload? {
        if (len != CmdMatchCfgPayload.SIZE) return null
        val powerTier = EmitterPowerTier.entries.getOrNull(inBuf[3].toInt() and 0xFF) ?: return null
        val policy = SelfAmmoHudPolicy.entries.getOrNull(inBuf[4].toInt() and 0xFF) ?: return null
        val respawnPolicy = RespawnPolicy.entries.getOrNull(inBuf[6].toInt() and 0xFF) ?: return null
        val luxMode = BrightnessTier.entries.getOrNull(inBuf[13].toInt() and 0xFF) ?: return null
        var epoch = 0UL
        for (i in 0 until 8) {
            epoch = epoch or ((inBuf[14 + i].toULong() and 0xFFuL) shl (8 * i))
        }
        return CmdMatchCfgPayload(
            matchSalt = inBuf[0].toInt() and 0xFF,
            playerId = inBuf[1].toInt() and 0xFF,
            teamId = inBuf[2].toInt() and 0xFF,
            irPowerTier = powerTier,
            ammoPolicy = policy,
            reloadMode = inBuf[5].toInt() and 0xFF,
            respawnPolicy = respawnPolicy,
            respawnCountdownS = readU16LE(inBuf, 7),
            spawnProtectS = inBuf[9].toInt() and 0xFF,
            magCapacity = readU16LE(inBuf, 10),
            maxHp = inBuf[12].toInt() and 0xFF,
            browLuxMode = luxMode,
            hostEpochMs = epoch
        )
    }

    fun packCmdStateCtrl(p: CmdStateCtrlPayload, out: ByteArray, cap: Int): Int {
        if (cap < CmdStateCtrlPayload.SIZE) return 0
        out[0] = p.lockMask.toByte()
        out[1] = p.hpSync.toByte()
        out[2] = p.redHaloCmd.toByte()
        out[3] = p.respawnTrigger.toByte()
        return CmdStateCtrlPayload.SIZE
    }

    fun unpackCmdStateCtrl(inBuf: ByteArray, len: Int = inBuf.size): CmdStateCtrlPayload? {
        if (len != CmdStateCtrlPayload.SIZE) return null
        return CmdStateCtrlPayload(
            lockMask = inBuf[0].toInt() and 0xFF,
            hpSync = inBuf[1].toInt() and 0xFF,
            redHaloCmd = inBuf[2].toInt() and 0xFF,
            respawnTrigger = inBuf[3].toInt() and 0xFF
        )
    }

    fun packCmdBindSync(p: CmdBindSyncPayload, out: ByteArray, cap: Int): Int {
        if (cap < CmdBindSyncPayload.SIZE) return 0
        out[0] = p.combatantId.toByte()
        for (i in 0 until 6) out[1 + i] = p.blasterMac[i]
        for (i in 0 until 6) out[7 + i] = p.helmetMac[i]
        out[13] = p.lockForMatch.toByte()
        return CmdBindSyncPayload.SIZE
    }

    fun unpackCmdBindSync(inBuf: ByteArray, len: Int = inBuf.size): CmdBindSyncPayload? {
        if (len != CmdBindSyncPayload.SIZE) return null
        val blaster = ByteArray(6)
        val helmet = ByteArray(6)
        for (i in 0 until 6) blaster[i] = inBuf[1 + i]
        for (i in 0 until 6) helmet[i] = inBuf[7 + i]
        return CmdBindSyncPayload(
            combatantId = inBuf[0].toInt() and 0xFF,
            blasterMac = blaster,
            helmetMac = helmet,
            lockForMatch = inBuf[13].toInt() and 0xFF
        )
    }

    fun packAck(p: AckPayload, out: ByteArray, cap: Int): Int {
        if (cap < AckPayload.SIZE) return 0
        writeU16LE(out, 0, p.ackSeq)
        writeU16LE(out, 2, p.ackEventSeq)
        out[4] = p.status.toByte()
        return AckPayload.SIZE
    }

    fun unpackAck(inBuf: ByteArray, len: Int = inBuf.size): AckPayload? {
        if (len != AckPayload.SIZE) return null
        return AckPayload(
            ackSeq = readU16LE(inBuf, 0),
            ackEventSeq = readU16LE(inBuf, 2),
            status = inBuf[4].toInt() and 0xFF
        )
    }

    private fun writeU16LE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun writeU32LE(buf: ByteArray, offset: Int, value: UInt) {
        buf[offset] = (value and 0xFFu).toByte()
        buf[offset + 1] = ((value shr 8) and 0xFFu).toByte()
        buf[offset + 2] = ((value shr 16) and 0xFFu).toByte()
        buf[offset + 3] = ((value shr 24) and 0xFFu).toByte()
    }

    private fun readU16LE(buf: ByteArray, offset: Int): Int {
        return (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readU32LE(buf: ByteArray, offset: Int): UInt {
        return (buf[offset].toUInt() and 0xFFu) or
                ((buf[offset + 1].toUInt() and 0xFFu) shl 8) or
                ((buf[offset + 2].toUInt() and 0xFFu) shl 16) or
                ((buf[offset + 3].toUInt() and 0xFFu) shl 24)
    }
}
