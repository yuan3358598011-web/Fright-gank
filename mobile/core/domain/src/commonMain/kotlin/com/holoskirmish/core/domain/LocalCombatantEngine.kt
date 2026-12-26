package com.holoskirmish.core.domain

import com.holoskirmish.core.ports.*

data class OutboxEntry(
    val eventSeq: Int,
    val hitRigUptimeMs: Long,
    val event: GearLinkEvent
)

class LocalCombatantEngine(
    private val clock: MonotonicClock = object : MonotonicClock {
        override fun nowMs(): Long = 0L
    }
) {
    private var state: CombatantState? = null
    private var rules: MatchRules? = null
    private val outbox = mutableListOf<OutboxEntry>()
    private var nextEventSeq = 1

    private var deathTimerRemainingMs: Long = 0L
    private var spawnProtectRemainingMs: Long = 0L
    private var offlineLocalMode: Boolean = false
    private var oobActiveFlag: Boolean = false

    fun startMatch(selfId: CombatantId, callsign: String, teamId: TeamId, rules: MatchRules) {
        this.rules = rules
        this.state = CombatantState(
            id = selfId,
            callsign = callsign,
            teamId = teamId,
            hp = rules.maxHp,
            maxHp = rules.maxHp,
            ammo = if (rules.ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL) null else rules.magCap,
            magCap = if (rules.ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL) null else rules.magCap,
            deathState = DeathOverlayState.ALIVE,
            respawnRemainS = 0,
            spawnProtectRemainS = 0,
            oobRemainDs = 0,
            ruleLocks = emptySet(),
            offlineLocal = offlineLocalMode
        )
        outbox.clear()
        nextEventSeq = 1
        deathTimerRemainingMs = 0L
        spawnProtectRemainingMs = 0L
        oobActiveFlag = false
    }

    fun setOfflineLocal(offline: Boolean) {
        offlineLocalMode = offline
        state = state?.copy(offlineLocal = offline)
    }

    fun ackOutboxUpTo(eventSeq: Int) {
        outbox.removeAll { it.eventSeq <= eventSeq }
    }

    fun getOutbox(): List<OutboxEntry> = outbox.toList()

    fun getCombatantState(): CombatantState? = state
    fun getRules(): MatchRules? = rules

    fun processEvent(event: GearLinkEvent) {
        val currentState = state ?: return
        val currentRules = rules ?: return

        when (event) {
            is GearLinkEvent.ShotFired -> {
                val newAmmo = event.ammoAfter ?: currentState.ammo?.let { (it - 1).coerceAtLeast(0) }
                var newDeathState = currentState.deathState
                var newProtectS = currentState.spawnProtectRemainS
                if (newDeathState == DeathOverlayState.SPAWN_PROTECTED) {
                    newDeathState = DeathOverlayState.ALIVE
                    newProtectS = 0
                    spawnProtectRemainingMs = 0L
                }
                state = currentState.copy(
                    ammo = if (currentRules.ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL) null else newAmmo,
                    deathState = newDeathState,
                    spawnProtectRemainS = newProtectS
                )
                pushOutbox(event.eventSeq, event.hitRigUptimeMs, event)
            }
            is GearLinkEvent.Hit -> {
                if (currentState.deathState == DeathOverlayState.SPAWN_PROTECTED) {
                    return
                }
                val newHp = event.hpAfter.coerceAtMost(currentState.maxHp).coerceAtLeast(0)
                val isDead = newHp <= 0
                var newDeathState = currentState.deathState
                var newLocks = currentState.ruleLocks
                var respawnS = currentState.respawnRemainS

                if (isDead && newDeathState == DeathOverlayState.ALIVE) {
                    newDeathState = if (currentRules.respawnPolicy == RespawnPolicy.SPAWN_ZONE_GNSS_OR_BEACON) {
                        DeathOverlayState.DEAD_OUTSIDE_SPAWN
                    } else {
                        DeathOverlayState.RESPAWN_COUNTING
                    }
                    deathTimerRemainingMs = (currentRules.respawnDelayS * 1000L)
                    respawnS = currentRules.respawnDelayS
                    newLocks = newLocks + RuleLockReason.DEAD
                }

                state = currentState.copy(
                    hp = newHp,
                    deathState = newDeathState,
                    respawnRemainS = respawnS,
                    ruleLocks = newLocks,
                    deaths = if (isDead && currentState.hp > 0) currentState.deaths + 1 else currentState.deaths
                )
                pushOutbox(event.eventSeq, event.hitRigUptimeMs, event)
            }
            is GearLinkEvent.Elimination -> {
                var newLocks = currentState.ruleLocks + RuleLockReason.DEAD
                val initialDeathState = if (currentRules.respawnPolicy == RespawnPolicy.SPAWN_ZONE_GNSS_OR_BEACON) {
                    DeathOverlayState.DEAD_OUTSIDE_SPAWN
                } else {
                    DeathOverlayState.RESPAWN_COUNTING
                }
                state = currentState.copy(
                    hp = 0,
                    deathState = initialDeathState,
                    respawnRemainS = currentRules.respawnDelayS,
                    ruleLocks = newLocks,
                    deaths = currentState.deaths + 1
                )
                pushOutbox(event.eventSeq, event.hitRigUptimeMs, event)
            }
            is GearLinkEvent.RespawnLocal -> {
                val newHp = event.newHp
                val newAmmo = event.newAmmo ?: currentRules.magCap
                deathTimerRemainingMs = 0L
                spawnProtectRemainingMs = (currentRules.spawnProtectS * 1000L)
                oobActiveFlag = false
                val newLocks = currentState.ruleLocks - RuleLockReason.DEAD - RuleLockReason.OOB
                state = currentState.copy(
                    hp = newHp,
                    ammo = if (currentRules.ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL) null else newAmmo,
                    deathState = DeathOverlayState.SPAWN_PROTECTED,
                    respawnRemainS = 0,
                    spawnProtectRemainS = currentRules.spawnProtectS,
                    oobRemainDs = 0,
                    ruleLocks = newLocks
                )
                pushOutbox(event.eventSeq, event.hitRigUptimeMs, event)
            }
            is GearLinkEvent.Tamper -> {
                val hasTamper = event.tamperMask != 0
                val newLocks = if (hasTamper) currentState.ruleLocks + RuleLockReason.GEAR_TAMPER else currentState.ruleLocks - RuleLockReason.GEAR_TAMPER
                state = currentState.copy(ruleLocks = newLocks)
                pushOutbox(event.eventSeq, event.hitRigUptimeMs, event)
            }
            is GearLinkEvent.Heartbeat -> {
                val newHp = event.hp.coerceAtMost(currentState.maxHp).coerceAtLeast(0)
                state = currentState.copy(
                    hp = newHp,
                    ammo = if (currentRules.ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL) null else (event.ammoLocal ?: currentState.ammo)
                )
            }
            else -> {
                val seq = when (event) {
                    is GearLinkEvent.ConnectionChanged -> nextEventSeq++
                    is GearLinkEvent.TestResult -> event.eventSeq
                    is GearLinkEvent.BindConfirmed -> event.eventSeq
                    else -> nextEventSeq
                }
                pushOutbox(seq, 0L, event)
            }
        }
    }

    fun tick(nowMs: Long, spawnZoneState: SpawnZoneState, oobActive: Boolean) {
        val currentState = state ?: return
        val currentRules = rules ?: return

        var newDeathState = currentState.deathState
        var newRespawnRemainS = currentState.respawnRemainS
        var newSpawnProtectRemainS = currentState.spawnProtectRemainS
        var newHp = currentState.hp
        var newAmmo = currentState.ammo
        var newLocks = currentState.ruleLocks
        var newOobRemainDs = currentState.oobRemainDs

        // Handle death / respawn timing
        if (newDeathState == DeathOverlayState.RESPAWN_COUNTING || newDeathState == DeathOverlayState.RESPAWN_PAUSED || newDeathState == DeathOverlayState.DEAD_OUTSIDE_SPAWN || newDeathState == DeathOverlayState.DYING) {
            if (newDeathState == DeathOverlayState.DEAD_OUTSIDE_SPAWN) {
                if (spawnZoneState.inSpawnZone) {
                    newDeathState = DeathOverlayState.RESPAWN_COUNTING
                }
            } else if (currentRules.respawnPolicy == RespawnPolicy.SPAWN_ZONE_GNSS_OR_BEACON && !spawnZoneState.inSpawnZone) {
                newDeathState = DeathOverlayState.RESPAWN_PAUSED
            } else {
                if (newDeathState == DeathOverlayState.RESPAWN_PAUSED) {
                    newDeathState = DeathOverlayState.RESPAWN_COUNTING
                }
                if (newRespawnRemainS > 0) {
                    newRespawnRemainS--
                }
                if (newRespawnRemainS <= 0) {
                    newHp = currentRules.maxHp
                    newAmmo = if (currentRules.ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL) null else currentRules.magCap
                    newDeathState = DeathOverlayState.SPAWN_PROTECTED
                    newSpawnProtectRemainS = currentRules.spawnProtectS
                    spawnProtectRemainingMs = (currentRules.spawnProtectS * 1000L)
                    newLocks = newLocks - RuleLockReason.DEAD - RuleLockReason.OOB
                    oobActiveFlag = false
                    newOobRemainDs = 0
                }
            }
        } else if (newDeathState == DeathOverlayState.SPAWN_PROTECTED) {
            if (newSpawnProtectRemainS > 0) {
                newSpawnProtectRemainS--
            }
            if (newSpawnProtectRemainS <= 0) {
                newDeathState = DeathOverlayState.ALIVE
            }
        }

        // Handle OOB rules & countdown
        val isDeadOrDying = newDeathState != DeathOverlayState.ALIVE && newDeathState != DeathOverlayState.SPAWN_PROTECTED
        if (!oobActive || isDeadOrDying) {
            oobActiveFlag = false
            newOobRemainDs = 0
            newLocks = newLocks - RuleLockReason.OOB
        } else {
            if (!oobActiveFlag) {
                oobActiveFlag = true
                newOobRemainDs = currentRules.oobGraceS * 10
            }
            if (newOobRemainDs > 0) {
                newOobRemainDs--
            }
            if (newOobRemainDs == 0) {
                newLocks = newLocks + RuleLockReason.OOB
            } else {
                newLocks = newLocks - RuleLockReason.OOB
            }
        }

        state = currentState.copy(
            hp = newHp,
            ammo = newAmmo,
            deathState = newDeathState,
            respawnRemainS = newRespawnRemainS,
            spawnProtectRemainS = newSpawnProtectRemainS,
            oobRemainDs = newOobRemainDs,
            ruleLocks = newLocks
        )
    }

    private fun pushOutbox(eventSeq: Int, hitRigUptimeMs: Long, event: GearLinkEvent) {
        outbox.add(OutboxEntry(eventSeq, hitRigUptimeMs, event))
    }

    fun getTacticalHud(): TacticalHudModel {
        val st = state ?: return TacticalHudModel(
            frameType = HudFrameType.FULL,
            seq = 0,
            hp = 100,
            maxHp = 100,
            dead = false,
            oob = false,
            lowHp = false,
            ruleLocked = false,
            tier0Sim = true,
            gearTamper = false,
            lowAmmoWarn = false,
            offlineLocal = offlineLocalMode,
            ammoPolicy = SelfAmmoHudPolicy.SHOW_COUNT,
            ammo = 30,
            deathState = DeathOverlayState.ALIVE,
            respawnOrProtectRemainS = 0,
            oobRemainDs = 0,
            opticsProfile = OpticsProfile.TIER0_PHONE_SIM,
            brightnessTier = BrightnessTier.INDOOR
        )
        val rRules = rules
        val isDead = st.deathState != DeathOverlayState.ALIVE && st.deathState != DeathOverlayState.SPAWN_PROTECTED
        val isOob = !isDead && oobActiveFlag
        val oobRemainDs = if (isOob) st.oobRemainDs else 0
        val lowHp = !isDead && st.hp > 0 && st.hp <= (st.maxHp / 4).coerceAtLeast(1)
        val ruleLocked = st.ruleLocks.isNotEmpty()
        val gearTamper = st.ruleLocks.contains(RuleLockReason.GEAR_TAMPER)
        
        val ammoPolicy = rRules?.ammoPolicy ?: SelfAmmoHudPolicy.SHOW_COUNT
        val ammo = if (ammoPolicy == SelfAmmoHudPolicy.HIDE_ALL) null else st.ammo
        val lowAmmoWarn = if (ammoPolicy == SelfAmmoHudPolicy.SHOW_COUNT_LOW_WARN && ammo != null && rRules?.magCap != null) {
            ammo <= (rRules.magCap / 4).coerceAtLeast(5)
        } else {
            false
        }

        val respawnOrProtectRemain = when (st.deathState) {
            DeathOverlayState.RESPAWN_COUNTING, DeathOverlayState.RESPAWN_PAUSED, DeathOverlayState.DEAD_OUTSIDE_SPAWN -> st.respawnRemainS
            DeathOverlayState.SPAWN_PROTECTED -> st.spawnProtectRemainS
            else -> 0
        }

        return TacticalHudModel(
            frameType = HudFrameType.FULL,
            seq = nextEventSeq,
            hp = st.hp,
            maxHp = st.maxHp,
            dead = isDead,
            oob = isOob,
            lowHp = lowHp,
            ruleLocked = ruleLocked,
            tier0Sim = true,
            gearTamper = gearTamper,
            lowAmmoWarn = lowAmmoWarn,
            offlineLocal = st.offlineLocal,
            ammoPolicy = ammoPolicy,
            ammo = ammo,
            deathState = st.deathState,
            respawnOrProtectRemainS = respawnOrProtectRemain,
            oobRemainDs = oobRemainDs,
            opticsProfile = OpticsProfile.TIER0_PHONE_SIM,
            brightnessTier = rRules?.luxTier ?: BrightnessTier.INDOOR,
            textId = when {
                gearTamper -> HudTextId.GEAR_TAMPER.wireCode
                st.deathState == DeathOverlayState.RESPAWN_PAUSED -> HudTextId.RESPAWN_PAUSED.wireCode
                st.deathState == DeathOverlayState.DEAD_OUTSIDE_SPAWN || st.deathState == DeathOverlayState.DYING -> HudTextId.ELIM_RETURN.wireCode
                st.deathState == DeathOverlayState.RESPAWN_COUNTING -> HudTextId.RESPAWN_HOLD.wireCode
                st.deathState == DeathOverlayState.SPAWN_PROTECTED -> HudTextId.SPAWN_PROTECT.wireCode
                isOob -> HudTextId.OOB_RETURN.wireCode
                st.offlineLocal -> HudTextId.OFFLINE_LOCAL.wireCode
                else -> 0
            }
        )
    }
}
