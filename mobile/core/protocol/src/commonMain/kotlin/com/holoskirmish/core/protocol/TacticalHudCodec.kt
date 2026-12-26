package com.holoskirmish.core.protocol

import com.holoskirmish.core.ports.*

const val TACTICAL_HUD_FRAME_SIZE = 40
const val HUD_MAGIC_0 = 0x48 // 'H'
const val HUD_MAGIC_1 = 0x53 // 'S'
const val HUD_VERSION = 0x01
const val AMMO_HIDDEN_SENTINEL = 65535
const val MAX_OOB_DS = 100
const val MAX_TEXT_ID = 8

object HudFlags {
    const val DEAD = 1 shl 0
    const val OOB = 1 shl 1
    const val LOW_HP = 1 shl 2
    const val RULE_LOCKED = 1 shl 3
    const val TIER0_SIM = 1 shl 4
    const val GEAR_TAMPER = 1 shl 5
    const val LOW_AMMO_WARN = 1 shl 6
    const val OFFLINE_LOCAL = 1 shl 7
}

object TacticalHudCodec {
    fun computeSafeHpPct(hp: Int, maxHp: Int): Int {
        if (hp == 0 || maxHp == 0) return 0
        if (hp >= maxHp) return 100
        val num = (hp.toLong() * 100L) + (maxHp.toLong() / 2L)
        var pct = (num / maxHp.toLong()).toInt()
        if (pct < 1) pct = 1
        if (pct > 100) pct = 100
        return pct
    }

    fun encode(model: TacticalHudModel): ByteArray {
        val buf = ByteArray(TACTICAL_HUD_FRAME_SIZE)
        var hpPct = computeSafeHpPct(model.hp, model.maxHp)
        var flags = 0
        if (model.dead) flags = flags or HudFlags.DEAD
        if (model.oob) flags = flags or HudFlags.OOB
        if (model.lowHp) flags = flags or HudFlags.LOW_HP
        if (model.ruleLocked) flags = flags or HudFlags.RULE_LOCKED
        if (model.tier0Sim) flags = flags or HudFlags.TIER0_SIM
        if (model.gearTamper) flags = flags or HudFlags.GEAR_TAMPER
        if (model.lowAmmoWarn) flags = flags or HudFlags.LOW_AMMO_WARN
        if (model.offlineLocal) flags = flags or HudFlags.OFFLINE_LOCAL

        var deathStateVal = model.deathState.ordinal
        val isDeadState = deathStateVal in 1..4
        if (isDeadState || hpPct == 0 || (flags and HudFlags.DEAD) != 0) {
            flags = flags or HudFlags.DEAD
            hpPct = 0
            flags = flags and HudFlags.OOB.inv()
            flags = flags and HudFlags.LOW_HP.inv()
            buf[14] = 0
            if (!isDeadState) {
                deathStateVal = DeathOverlayState.DEAD_OUTSIDE_SPAWN.ordinal
            }
        } else {
            flags = flags and HudFlags.DEAD.inv()
            if (hpPct == 0) hpPct = 1
        }

        if ((flags and HudFlags.OOB) == 0) {
            buf[14] = 0
        } else {
            buf[14] = model.oobRemainDs.toByte()
        }

        var ammo = model.ammo ?: AMMO_HIDDEN_SENTINEL
        if (model.ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL) {
            ammo = AMMO_HIDDEN_SENTINEL
            flags = flags and HudFlags.LOW_AMMO_WARN.inv()
        } else if (model.ammoPolicy == SelfAmmoHudPolicy.SHOW_COUNT) {
            flags = flags and HudFlags.LOW_AMMO_WARN.inv()
        }

        buf[0] = HUD_MAGIC_0.toByte()
        buf[1] = HUD_MAGIC_1.toByte()
        buf[2] = HUD_VERSION.toByte()
        buf[3] = model.frameType.ordinal.toByte()
        writeU16LE(buf, 4, model.seq)
        buf[6] = hpPct.toByte()
        buf[7] = flags.toByte()
        buf[8] = model.ammoPolicy.ordinal.toByte()
        writeU16LE(buf, 9, ammo)
        buf[11] = deathStateVal.toByte()
        writeU16LE(buf, 12, model.respawnOrProtectRemainS)
        buf[15] = model.opticsProfile.ordinal.toByte()
        buf[16] = model.brightnessTier.ordinal.toByte()
        buf[17] = model.textId.toByte()

        for (i in 18..35) {
            buf[i] = 0x00
        }

        val crc = CrcAlgorithms.crc32Ieee(buf, 0, 36)
        writeU32LE(buf, 36, crc)

        return buf
    }

    sealed interface HudDecodeResult {
        data class Success(val model: TacticalHudModel) : HudDecodeResult
        data class Error(val reason: String) : HudDecodeResult
    }

    fun decode(inBuf: ByteArray): HudDecodeResult {
        if (inBuf.size != TACTICAL_HUD_FRAME_SIZE) return HudDecodeResult.Error("ERR_INVALID_LENGTH")
        if ((inBuf[0].toInt() and 0xFF) != HUD_MAGIC_0 || (inBuf[1].toInt() and 0xFF) != HUD_MAGIC_1) {
            return HudDecodeResult.Error("ERR_INVALID_MAGIC")
        }
        if ((inBuf[2].toInt() and 0xFF) != HUD_VERSION) {
            return HudDecodeResult.Error("ERR_INVALID_VERSION")
        }
        val frameTypeVal = inBuf[3].toInt() and 0xFF
        if (frameTypeVal > 3) return HudDecodeResult.Error("ERR_INVALID_FRAME_TYPE")

        val seq = readU16LE(inBuf, 4)
        val hpPct = inBuf[6].toInt() and 0xFF
        if (hpPct > 100) return HudDecodeResult.Error("ERR_HP_PCT_OUT_OF_RANGE")

        val flags = inBuf[7].toInt() and 0xFF
        val policyVal = inBuf[8].toInt() and 0xFF
        if (policyVal > 2) return HudDecodeResult.Error("ERR_INVALID_POLICY")

        val ammo = readU16LE(inBuf, 9)
        val deathStateVal = inBuf[11].toInt() and 0xFF
        if (deathStateVal > 5) return HudDecodeResult.Error("ERR_INVALID_DEATH_STATE")

        val respawnS = readU16LE(inBuf, 12)
        val oobDs = inBuf[14].toInt() and 0xFF
        if (oobDs > MAX_OOB_DS) return HudDecodeResult.Error("ERR_INVALID_OOB_DS")

        val opticsVal = inBuf[15].toInt() and 0xFF
        if (opticsVal > 4) return HudDecodeResult.Error("ERR_INVALID_OPTICS")

        val brightVal = inBuf[16].toInt() and 0xFF
        if (brightVal > 2) return HudDecodeResult.Error("ERR_INVALID_BRIGHTNESS")

        val textIdVal = inBuf[17].toInt() and 0xFF
        if (textIdVal > MAX_TEXT_ID) return HudDecodeResult.Error("ERR_INVALID_TEXT_ID")

        for (i in 18..35) {
            if (inBuf[i] != 0x00.toByte()) {
                return HudDecodeResult.Error("ERR_RESERVED_NONZERO")
            }
        }

        val rxCrc = readU32LE(inBuf, 36)
        val calcCrc = CrcAlgorithms.crc32Ieee(inBuf, 0, 36)
        if (rxCrc != calcCrc) return HudDecodeResult.Error("ERR_CRC_MISMATCH")

        val isDeadFlag = (flags and HudFlags.DEAD) != 0
        val isDeadHp = (hpPct == 0)
        val isDeadState = (deathStateVal in 1..4)

        if (isDeadHp != isDeadFlag) return HudDecodeResult.Error("ERR_HP_ZERO_DEAD_MISMATCH")
        if (isDeadState != isDeadFlag) return HudDecodeResult.Error("ERR_DEAD_STATE_MISMATCH")

        if (isDeadFlag) {
            if ((flags and HudFlags.OOB) != 0) return HudDecodeResult.Error("ERR_DEAD_OOB_CONFLICT")
            if ((flags and HudFlags.LOW_HP) != 0) return HudDecodeResult.Error("ERR_DEAD_LOW_HP_CONFLICT")
            if (oobDs != 0) return HudDecodeResult.Error("ERR_DEAD_OOB_DS_CONFLICT")
        }

        if ((flags and HudFlags.OOB) == 0) {
            if (oobDs != 0) return HudDecodeResult.Error("ERR_OOB_DS_LEAK")
        }

        val policy = SelfAmmoHudPolicy.entries[policyVal]
        if (policy == SelfAmmoHudPolicy.HIDE_ALL) {
            if (ammo != AMMO_HIDDEN_SENTINEL) return HudDecodeResult.Error("ERR_HIDE_ALL_AMMO_LEAK")
            if ((flags and HudFlags.LOW_AMMO_WARN) != 0) return HudDecodeResult.Error("ERR_HIDE_ALL_LOW_AMMO_LEAK")
        }
        if (policy == SelfAmmoHudPolicy.SHOW_COUNT) {
            if ((flags and HudFlags.LOW_AMMO_WARN) != 0) return HudDecodeResult.Error("ERR_POLICY_LOW_AMMO_MISMATCH")
        }

        val model = TacticalHudModel(
            frameType = HudFrameType.entries[frameTypeVal],
            seq = seq,
            hp = hpPct,
            maxHp = 100,
            dead = isDeadFlag,
            oob = (flags and HudFlags.OOB) != 0,
            lowHp = (flags and HudFlags.LOW_HP) != 0,
            ruleLocked = (flags and HudFlags.RULE_LOCKED) != 0,
            tier0Sim = (flags and HudFlags.TIER0_SIM) != 0,
            gearTamper = (flags and HudFlags.GEAR_TAMPER) != 0,
            lowAmmoWarn = (flags and HudFlags.LOW_AMMO_WARN) != 0,
            offlineLocal = (flags and HudFlags.OFFLINE_LOCAL) != 0,
            ammoPolicy = policy,
            ammo = if (policy == SelfAmmoHudPolicy.HIDE_ALL) null else ammo,
            deathState = DeathOverlayState.entries[deathStateVal],
            respawnOrProtectRemainS = respawnS,
            oobRemainDs = oobDs,
            opticsProfile = OpticsProfile.entries[opticsVal],
            brightnessTier = BrightnessTier.entries[brightVal],
            textId = textIdVal
        )
        return HudDecodeResult.Success(model)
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
