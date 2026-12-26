package com.holoskirmish.app.gear

import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.*

object GearLinkProtocolMapper {

    fun decodeEvent(frame: GearLinkFrame): GearLinkEvent? {
        val payload = frame.payload
        val len = frame.payloadLen
        return when (frame.msgType) {
            GearLinkMsgType.EVT_HIT -> {
                val p = GearLinkCodec.unpackEvtHit(payload, len) ?: return null
                GearLinkEvent.Hit(
                    eventSeq = p.eventSeq,
                    hitRigUptimeMs = p.uptimeMs.toLong(),
                    srcId = CombatantId(p.srcId),
                    teamId = TeamId(p.teamId),
                    damage = HoloTagCodec.damageFromCode(p.damageCode),
                    hitZone = HitZone.entries.getOrNull(p.zoneMask) ?: HitZone.SINGLE_BOARD_MVP0,
                    hpAfter = p.localHpAfter,
                    irSeq = p.rollingSeq,
                    mac32 = frame.mac32.toLong()
                )
            }
            GearLinkMsgType.EVT_ELIMINATION -> {
                val p = GearLinkCodec.unpackEvtElim(payload, len) ?: return null
                GearLinkEvent.Elimination(
                    eventSeq = p.eventSeq,
                    hitRigUptimeMs = p.uptimeMs.toLong(),
                    killerSrcId = CombatantId(p.killerSrcId),
                    killerTeamId = TeamId(p.killerTeamId),
                    mac32 = frame.mac32.toLong()
                )
            }
            GearLinkMsgType.EVT_HEARTBEAT -> {
                val p = GearLinkCodec.unpackEvtHeartbeat(payload, len) ?: return null
                val ammo = if (p.ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL || p.selfAmmo == 0xFFFF) null else p.selfAmmo
                GearLinkEvent.Heartbeat(
                    eventSeq = frame.seq,
                    hitRigUptimeMs = p.uptimeMs.toLong(),
                    hp = p.localHp,
                    ammoLocal = ammo,
                    lockMask = p.onlineMask,
                    tamperMask = p.tamperMask,
                    batteryMv = p.vestBattMv,
                    reloadState = p.magFlags
                )
            }
            GearLinkMsgType.EVT_RESPAWN_LOCAL -> {
                val p = GearLinkCodec.unpackEvtRespawnLocal(payload, len) ?: return null
                GearLinkEvent.RespawnLocal(
                    eventSeq = p.eventSeq,
                    hitRigUptimeMs = p.uptimeMs.toLong(),
                    beaconId = p.beaconId,
                    newHp = 100,
                    newAmmo = null,
                    mac32 = frame.mac32.toLong()
                )
            }
            GearLinkMsgType.EVT_SHOT_FIRED -> {
                val p = GearLinkCodec.unpackEvtShotFired(payload, len) ?: return null
                val ammo = if (p.selfAmmo == 0xFFFF) null else p.selfAmmo
                GearLinkEvent.ShotFired(
                    eventSeq = p.eventSeq,
                    hitRigUptimeMs = p.uptimeMs.toLong(),
                    ammoAfter = ammo,
                    mac32 = frame.mac32.toLong()
                )
            }
            GearLinkMsgType.EVT_TAMPER_OR_TEST -> {
                val p = GearLinkCodec.unpackEvtTamperOrTest(payload, len) ?: return null
                if (p.kind == 0) {
                    GearLinkEvent.Tamper(
                        eventSeq = p.eventSeq,
                        hitRigUptimeMs = p.uptimeMs.toLong(),
                        tamperMask = p.tamperMask
                    )
                } else {
                    GearLinkEvent.TestResult(
                        eventSeq = p.eventSeq,
                        hitRigUptimeMs = p.uptimeMs.toLong(),
                        rxCount = p.rxCount,
                        passed = p.testResult != 0
                    )
                }
            }
            GearLinkMsgType.EVT_BIND_GEAR -> {
                val p = GearLinkCodec.unpackEvtBindGear(payload, len) ?: return null
                GearLinkEvent.BindConfirmed(
                    eventSeq = frame.seq,
                    hitRigId = p.hitRigMac.joinToString(":") { "%02X".format(it) },
                    blasterId = p.blasterMac.joinToString(":") { "%02X".format(it) }
                )
            }
            else -> null
        }
    }

    fun encodeCommand(cmd: GearLinkCommand, seq: Int): GearLinkFrame {
        val payloadBuf = ByteArray(GEAR_LINK_MAX_PAYLOAD_SIZE)
        var payloadLen = 0
        val msgType = when (cmd) {
            is GearLinkCommand.ConfigureMatch -> {
                payloadLen = GearLinkCodec.packCmdMatchCfg(
                    CmdMatchCfgPayload(
                        matchSalt = cmd.matchSalt.value,
                        playerId = cmd.combatantId.value,
                        teamId = cmd.teamId.value,
                        irPowerTier = cmd.rules.powerTier,
                        ammoPolicy = cmd.rules.ammoPolicy,
                        respawnPolicy = cmd.rules.respawnPolicy,
                        respawnCountdownS = cmd.rules.respawnDelayS,
                        spawnProtectS = cmd.rules.spawnProtectS,
                        magCapacity = cmd.rules.magCap,
                        maxHp = cmd.rules.maxHp,
                        browLuxMode = cmd.rules.luxTier
                    ),
                    payloadBuf,
                    payloadBuf.size
                )
                GearLinkMsgType.CMD_MATCH_CFG
            }
            is GearLinkCommand.ControlLock -> {
                payloadLen = GearLinkCodec.packCmdStateCtrl(
                    CmdStateCtrlPayload(
                        lockMask = cmd.lockMask,
                        hpSync = 0xFF,
                        redHaloCmd = if (cmd.enable) 1 else 0,
                        respawnTrigger = 0
                    ),
                    payloadBuf,
                    payloadBuf.size
                )
                GearLinkMsgType.CMD_STATE_CTRL
            }
            is GearLinkCommand.GrantRespawn -> {
                payloadLen = GearLinkCodec.packCmdStateCtrl(
                    CmdStateCtrlPayload(
                        lockMask = 0,
                        hpSync = cmd.newHp,
                        redHaloCmd = 0,
                        respawnTrigger = 1
                    ),
                    payloadBuf,
                    payloadBuf.size
                )
                GearLinkMsgType.CMD_STATE_CTRL
            }
            is GearLinkCommand.SyncRedHalo -> {
                val haloCmd = (if (cmd.active) 1 else 0) or (if (cmd.breathe) 2 else 0)
                payloadLen = GearLinkCodec.packCmdStateCtrl(
                    CmdStateCtrlPayload(
                        lockMask = 0,
                        hpSync = 0xFF,
                        redHaloCmd = haloCmd,
                        respawnTrigger = 0
                    ),
                    payloadBuf,
                    payloadBuf.size
                )
                GearLinkMsgType.CMD_STATE_CTRL
            }
            is GearLinkCommand.TriggerSelfTest -> {
                GearLinkMsgType.CMD_SELF_TEST
            }
            is GearLinkCommand.BindGear -> {
                payloadLen = GearLinkCodec.packCmdBindSync(
                    CmdBindSyncPayload(
                        combatantId = cmd.combatantId.value
                    ),
                    payloadBuf,
                    payloadBuf.size
                )
                GearLinkMsgType.CMD_BIND_SYNC
            }
            is GearLinkCommand.Ack -> {
                payloadLen = GearLinkCodec.packAck(
                    AckPayload(
                        ackSeq = cmd.ackedSeq,
                        status = cmd.status
                    ),
                    payloadBuf,
                    payloadBuf.size
                )
                GearLinkMsgType.CMD_ACK
            }
        }

        return GearLinkFrame(
            ver = GEAR_LINK_VERSION,
            msgType = msgType,
            flags = 0,
            seq = seq,
            payloadLen = payloadLen,
            payload = payloadBuf,
            mac32 = 0u
        )
    }
}
