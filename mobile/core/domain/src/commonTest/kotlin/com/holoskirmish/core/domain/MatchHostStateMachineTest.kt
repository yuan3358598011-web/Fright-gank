package com.holoskirmish.core.domain

import com.holoskirmish.core.ports.*
import kotlin.test.*

class MatchHostStateMachineTest {

    @Test
    fun testPhaseTransitions() {
        val rules = MatchRules(matchId = "match-1", matchSalt = MatchSalt(1))
        val host = MatchHostStateMachine(rules)

        assertEquals(MatchPhase.LOBBY, host.phase)
        assertTrue(host.transitionTo(MatchPhase.READY_CHECK))
        assertTrue(host.transitionTo(MatchPhase.COUNTDOWN))
        assertTrue(host.transitionTo(MatchPhase.RUNNING))
        assertTrue(host.transitionTo(MatchPhase.POST_GAME))
        assertTrue(host.transitionTo(MatchPhase.LOBBY))
    }

    @Test
    fun testAdr0001BindingLockInRunning() {
        val rules = MatchRules(matchId = "match-1", matchSalt = MatchSalt(1))
        val host = MatchHostStateMachine(rules)

        val id = CombatantId(1)
        val reg1 = host.registerOrUpdateCombatant(id, "Alpha", TeamId(1), "blaster-A", "rig-A", 5800, false)
        assertTrue(reg1.isSuccess)

        host.transitionTo(MatchPhase.RUNNING)

        val reg2 = host.registerOrUpdateCombatant(id, "Alpha", TeamId(1), "blaster-B", "rig-A", 5800, false)
        assertTrue(reg2.isFailure)
    }

    @Test
    fun testAdr0004AuditReconciliationIdempotency() {
        val rules = MatchRules(matchId = "match-1", matchSalt = MatchSalt(1))
        val host = MatchHostStateMachine(rules)

        val id1 = CombatantId(1)
        val id2 = CombatantId(2)
        host.registerOrUpdateCombatant(id1, "Alpha", TeamId(1), "b1", "r1", 5800, false)
        host.registerOrUpdateCombatant(id2, "Bravo", TeamId(1), "b2", "r2", 5800, false)

        val events = listOf(
            GearLinkEvent.Elimination(eventSeq = 1, hitRigUptimeMs = 100L, killerSrcId = id2, killerTeamId = TeamId(1))
        )

        val res1 = host.reconcileAuditEvents(id1, events)
        assertTrue(res1.isSuccess)
        assertEquals(1, res1.getOrNull())

        val res2 = host.reconcileAuditEvents(id1, events)
        assertTrue(res2.isSuccess)
        assertEquals(0, res2.getOrNull())

        val snapshot = host.buildPublicSnapshot()
        val c1 = snapshot.combatants.find { it.id == id1 }
        val c2 = snapshot.combatants.find { it.id == id2 }
        assertEquals(1, c1?.deaths)
        assertEquals(1, c2?.kills)
    }

    @Test
    fun testPublicSnapshotContainsZeroAmmo() {
        val rules = MatchRules(matchId = "match-1", matchSalt = MatchSalt(1))
        val host = MatchHostStateMachine(rules)
        val id1 = CombatantId(1)
        host.registerOrUpdateCombatant(id1, "Alpha", TeamId(1), "b1", "r1", 5800, false)

        val snapshot = host.buildPublicSnapshot()
        val combatant = snapshot.combatants.first()
        assertEquals(100, combatant.hp)
        assertEquals(100, combatant.maxHp)
    }
}
