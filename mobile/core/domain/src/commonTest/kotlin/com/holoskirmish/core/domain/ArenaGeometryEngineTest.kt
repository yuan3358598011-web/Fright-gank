package com.holoskirmish.core.domain

import com.holoskirmish.core.ports.EnuPoint
import com.holoskirmish.core.ports.LocationFix
import com.holoskirmish.core.ports.RuleLockReason
import kotlin.test.*

class ArenaGeometryEngineTest {

    @Test
    fun testMockLocationInterception() {
        val polygon = listOf(
            EnuPoint(0.0, 0.0),
            EnuPoint(100.0, 0.0),
            EnuPoint(100.0, 100.0),
            EnuPoint(0.0, 100.0)
        )
        val engine = ArenaGeometryEngine(polygon)
        val fix = LocationFix(
            point = EnuPoint(50.0, 50.0),
            accuracyM = 5f,
            speedMps = 1f,
            isMock = true,
            monoMs = 1000L
        )

        val locks = engine.evaluateLocation(fix, 1000L)
        assertTrue(locks.contains(RuleLockReason.MOCK_LOCATION))
    }

    @Test
    fun testPointInsidePolygon() {
        val polygon = listOf(
            EnuPoint(0.0, 0.0),
            EnuPoint(100.0, 0.0),
            EnuPoint(100.0, 100.0),
            EnuPoint(0.0, 100.0)
        )
        val engine = ArenaGeometryEngine(polygon)
        val fix = LocationFix(
            point = EnuPoint(50.0, 50.0),
            accuracyM = 3f,
            speedMps = 0f,
            isMock = false,
            monoMs = 1000L
        )

        val locks = engine.evaluateLocation(fix, 1000L)
        assertFalse(locks.contains(RuleLockReason.OOB))
        assertFalse(locks.contains(RuleLockReason.MOCK_LOCATION))
    }
}
