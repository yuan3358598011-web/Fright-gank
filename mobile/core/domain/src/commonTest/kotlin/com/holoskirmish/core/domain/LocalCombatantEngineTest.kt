package com.holoskirmish.core.domain

import com.holoskirmish.core.ports.*
import kotlin.test.*

class LocalCombatantEngineTest {

    @Test
    fun testHideAllAmmoPolicy() {
        val rules = MatchRules(
            matchId = "test-match",
            matchSalt = MatchSalt(1),
            ammoPolicy = SelfAmmoHudPolicy.HIDE_ALL,
            magCap = 30
        )
        val engine = LocalCombatantEngine()
        engine.startMatch(CombatantId(1), "Alpha", TeamId(1), rules)

        val hud = engine.getTacticalHud()
        assertNull(hud.ammo)
        assertFalse(hud.lowAmmoWarn)
    }

    @Test
    fun testEmptyMagazineNeverRuleLocked() {
        val rules = MatchRules(
            matchId = "test-match",
            matchSalt = MatchSalt(1),
            ammoPolicy = SelfAmmoHudPolicy.SHOW_COUNT,
            magCap = 30
        )
        val engine = LocalCombatantEngine()
        engine.startMatch(CombatantId(1), "Alpha", TeamId(1), rules)

        for (i in 1..30) {
            engine.processEvent(GearLinkEvent.ShotFired(eventSeq = i, hitRigUptimeMs = i * 100L, ammoAfter = 30 - i))
        }

        val hud = engine.getTacticalHud()
        assertEquals(0, hud.ammo)
        assertFalse(hud.ruleLocked)
        assertFalse(hud.dead)
    }

    @Test
    fun testDeathAndRespawnProtection() {
        val rules = MatchRules(
            matchId = "test-match",
            matchSalt = MatchSalt(1),
            respawnDelayS = 2,
            spawnProtectS = 3
        )
        val engine = LocalCombatantEngine()
        engine.startMatch(CombatantId(1), "Alpha", TeamId(1), rules)

        engine.processEvent(GearLinkEvent.Hit(
            eventSeq = 1,
            hitRigUptimeMs = 100L,
            srcId = CombatantId(2),
            teamId = TeamId(2),
            damage = 100,
            hitZone = HitZone.CHEST_FRONT,
            hpAfter = 0,
            irSeq = 1
        ))

        var state = engine.getCombatantState()
        assertNotNull(state)
        assertEquals(DeathOverlayState.RESPAWN_COUNTING, state.deathState)
        assertTrue(state.ruleLocks.contains(RuleLockReason.DEAD))

        val zoneState = SpawnZoneState(inSpawnZone = true)
        engine.tick(2000L, zoneState, false)
        engine.tick(2000L, zoneState, false)

        state = engine.getCombatantState()
        assertNotNull(state)
        assertEquals(DeathOverlayState.SPAWN_PROTECTED, state.deathState)
        assertEquals(3, state.spawnProtectRemainS)

        engine.processEvent(GearLinkEvent.Hit(
            eventSeq = 2,
            hitRigUptimeMs = 200L,
            srcId = CombatantId(2),
            teamId = TeamId(2),
            damage = 50,
            hitZone = HitZone.CHEST_FRONT,
            hpAfter = 50,
            irSeq = 2
        ))
        assertEquals(100, engine.getCombatantState()?.hp)

        engine.processEvent(GearLinkEvent.ShotFired(eventSeq = 3, hitRigUptimeMs = 300L, ammoAfter = 29))
        assertEquals(DeathOverlayState.ALIVE, engine.getCombatantState()?.deathState)
    }

    @Test
    fun testSpawnZoneDeadOutsideSpawnAndTransition() {
        val rules = MatchRules(
            matchId = "test-match",
            matchSalt = MatchSalt(1),
            respawnPolicy = RespawnPolicy.SPAWN_ZONE_GNSS_OR_BEACON,
            respawnDelayS = 5
        )
        val engine = LocalCombatantEngine()
        engine.startMatch(CombatantId(1), "Alpha", TeamId(1), rules)

        engine.processEvent(GearLinkEvent.Hit(
            eventSeq = 1,
            hitRigUptimeMs = 100L,
            srcId = CombatantId(2),
            teamId = TeamId(2),
            damage = 100,
            hitZone = HitZone.CHEST_FRONT,
            hpAfter = 0,
            irSeq = 1
        ))

        assertEquals(DeathOverlayState.DEAD_OUTSIDE_SPAWN, engine.getCombatantState()?.deathState)

        val insideZone = SpawnZoneState(inSpawnZone = true)
        engine.tick(1000L, insideZone, false)
        assertEquals(DeathOverlayState.RESPAWN_COUNTING, engine.getCombatantState()?.deathState)
    }

    @Test
    fun testOutboxQueueAndAck() {
        val rules = MatchRules(matchId = "test-match", matchSalt = MatchSalt(1))
        val engine = LocalCombatantEngine()
        engine.startMatch(CombatantId(1), "Alpha", TeamId(1), rules)

        engine.processEvent(GearLinkEvent.ShotFired(eventSeq = 10, hitRigUptimeMs = 100L, ammoAfter = 29))
        engine.processEvent(GearLinkEvent.ShotFired(eventSeq = 11, hitRigUptimeMs = 200L, ammoAfter = 28))

        assertEquals(2, engine.getOutbox().size)

        engine.ackOutboxUpTo(10)
        val remaining = engine.getOutbox()
        assertEquals(1, remaining.size)
        assertEquals(11, remaining[0].eventSeq)
    }
}
