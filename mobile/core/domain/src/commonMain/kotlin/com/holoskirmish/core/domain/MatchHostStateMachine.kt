package com.holoskirmish.core.domain

import com.holoskirmish.core.ports.*

data class CombatantHostRecord(
    val id: CombatantId,
    val callsign: String,
    val teamId: TeamId,
    val boundBlasterId: String?,
    val boundHitRigId: String?,
    val frequencyMhz: Int?,
    val vpnActive: Boolean,
    val hp: Int,
    val kills: Int,
    val deaths: Int,
    val lastElimUptimeMs: Long = 0L,
    val processedEventSeqs: MutableSet<Int> = mutableSetOf()
)

class MatchHostStateMachine(
    val matchRules: MatchRules
) {
    var phase: MatchPhase = MatchPhase.LOBBY
        private set

    private val combatants = mutableMapOf<CombatantId, CombatantHostRecord>()

    fun transitionTo(newPhase: MatchPhase): Boolean {
        val valid = when (phase) {
            MatchPhase.LOBBY -> newPhase == MatchPhase.READY_CHECK || newPhase == MatchPhase.COUNTDOWN || newPhase == MatchPhase.RUNNING
            MatchPhase.READY_CHECK -> newPhase == MatchPhase.COUNTDOWN || newPhase == MatchPhase.LOBBY
            MatchPhase.COUNTDOWN -> newPhase == MatchPhase.RUNNING || newPhase == MatchPhase.LOBBY
            MatchPhase.RUNNING -> newPhase == MatchPhase.POST_GAME
            MatchPhase.POST_GAME -> newPhase == MatchPhase.LOBBY
        }
        if (valid) {
            phase = newPhase
            return true
        }
        return false
    }

    fun registerOrUpdateCombatant(
        id: CombatantId,
        callsign: String,
        teamId: TeamId,
        blasterId: String?,
        hitRigId: String?,
        frequencyMhz: Int?,
        vpnActive: Boolean
    ): Result<Unit> {
        val existing = combatants[id]

        if (phase == MatchPhase.RUNNING && existing != null) {
            val blasterChanged = existing.boundBlasterId != null && blasterId != null && existing.boundBlasterId != blasterId
            val hitRigChanged = existing.boundHitRigId != null && hitRigId != null && existing.boundHitRigId != hitRigId
            if (blasterChanged || hitRigChanged) {
                return Result.failure(IllegalStateException("ADR-0001: Rebinding Blaster/HitRig is strictly locked during RUNNING phase"))
            }
        }

        if (phase == MatchPhase.RUNNING) {
            for ((otherId, rec) in combatants) {
                if (otherId != id) {
                    if (hitRigId != null && rec.boundHitRigId == hitRigId) {
                        return Result.failure(IllegalStateException("ADR-0001: HitRig $hitRigId already bound to another combatant"))
                    }
                    if (blasterId != null && rec.boundBlasterId == blasterId) {
                        return Result.failure(IllegalStateException("ADR-0001: Blaster $blasterId already bound to another combatant"))
                    }
                }
            }
        }

        combatants[id] = CombatantHostRecord(
            id = id,
            callsign = callsign,
            teamId = teamId,
            boundBlasterId = blasterId ?: existing?.boundBlasterId,
            boundHitRigId = hitRigId ?: existing?.boundHitRigId,
            frequencyMhz = frequencyMhz ?: existing?.frequencyMhz,
            vpnActive = vpnActive,
            hp = existing?.hp ?: matchRules.maxHp,
            kills = existing?.kills ?: 0,
            deaths = existing?.deaths ?: 0,
            lastElimUptimeMs = existing?.lastElimUptimeMs ?: 0L,
            processedEventSeqs = existing?.processedEventSeqs ?: mutableSetOf()
        )
        return Result.success(Unit)
    }

    fun reconcileAuditEvents(combatantId: CombatantId, events: List<GearLinkEvent>): Result<Int> {
        if (!combatants.containsKey(combatantId)) {
            return Result.failure(IllegalArgumentException("Combatant $combatantId not found"))
        }
        var processedCount = 0

        for (ev in events) {
            val cur = combatants[combatantId] ?: break
            val seq = when (ev) {
                is GearLinkEvent.Hit -> ev.eventSeq
                is GearLinkEvent.Elimination -> ev.eventSeq
                is GearLinkEvent.ShotFired -> ev.eventSeq
                is GearLinkEvent.RespawnLocal -> ev.eventSeq
                is GearLinkEvent.Tamper -> ev.eventSeq
                is GearLinkEvent.TestResult -> ev.eventSeq
                is GearLinkEvent.BindConfirmed -> ev.eventSeq
                is GearLinkEvent.Heartbeat -> ev.eventSeq
                else -> continue
            }

            if (cur.processedEventSeqs.contains(seq)) {
                continue
            }
            cur.processedEventSeqs.add(seq)
            processedCount++

            when (ev) {
                is GearLinkEvent.Elimination -> {
                    val newDeaths = if (cur.hp > 0) cur.deaths + 1 else cur.deaths
                    combatants[combatantId] = cur.copy(hp = 0, deaths = newDeaths, lastElimUptimeMs = ev.hitRigUptimeMs)
                    val killerRec = combatants[ev.killerSrcId]
                    if (killerRec != null && ev.killerSrcId != combatantId) {
                        combatants[ev.killerSrcId] = killerRec.copy(kills = killerRec.kills + 1)
                    }
                }
                is GearLinkEvent.Hit -> {
                    val newHp = ev.hpAfter.coerceAtLeast(0)
                    val newDeaths = if (newHp == 0 && cur.hp > 0) cur.deaths + 1 else cur.deaths
                    val lastElim = if (newHp == 0 && cur.hp > 0) ev.hitRigUptimeMs else cur.lastElimUptimeMs
                    combatants[combatantId] = cur.copy(hp = newHp, deaths = newDeaths, lastElimUptimeMs = lastElim)
                }
                is GearLinkEvent.RespawnLocal -> {
                    val minIntervalMs = matchRules.respawnDelayS * 1000L
                    if (ev.hitRigUptimeMs - cur.lastElimUptimeMs >= minIntervalMs) {
                        combatants[combatantId] = cur.copy(hp = ev.newHp)
                    }
                }
                else -> {}
            }
        }
        return Result.success(processedCount)
    }

    data class PublicCombatantSnapshot(
        val id: CombatantId,
        val callsign: String,
        val teamId: TeamId,
        val hp: Int,
        val maxHp: Int,
        val kills: Int,
        val deaths: Int,
        val isAlive: Boolean
    )

    data class PublicMatchSnapshot(
        val matchId: String,
        val phase: MatchPhase,
        val combatants: List<PublicCombatantSnapshot>
    )

    fun buildPublicSnapshot(): PublicMatchSnapshot {
        val list = combatants.values.map { rec ->
            PublicCombatantSnapshot(
                id = rec.id,
                callsign = rec.callsign,
                teamId = rec.teamId,
                hp = rec.hp,
                maxHp = matchRules.maxHp,
                kills = rec.kills,
                deaths = rec.deaths,
                isAlive = rec.hp > 0
            )
        }
        return PublicMatchSnapshot(
            matchId = matchRules.matchId,
            phase = phase,
            combatants = list
        )
    }
}
