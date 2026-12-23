package com.holoskirmish.core.domain

import com.holoskirmish.core.ports.EnuPoint
import com.holoskirmish.core.ports.LocationFix
import com.holoskirmish.core.ports.RuleLockReason

class ArenaGeometryEngine(
    private val polygon: List<EnuPoint>
) {
    private var outOfBoundsStartTimeMs: Long? = null
    private var isOutOfBoundsWarned: Boolean = false

    fun evaluateLocation(fix: LocationFix, nowMs: Long): Set<RuleLockReason> {
        val locks = mutableSetOf<RuleLockReason>()

        if (fix.isMock) {
            locks.add(RuleLockReason.MOCK_LOCATION)
            return locks
        }

        if (fix.accuracyM > 15f || fix.speedMps > 9f) {
            if (isOutOfBoundsWarned) {
                locks.add(RuleLockReason.OOB)
            }
            return locks
        }

        val inside = isPointInPolygon(fix.point, polygon)
        val distanceOutside = if (inside) 0.0 else computeMinDistanceToPolygon(fix.point, polygon)
        val oobThreshold = Math.max(3.0, 0.5 * fix.accuracyM.toDouble())

        if (!inside && distanceOutside > oobThreshold) {
            if (outOfBoundsStartTimeMs == null) {
                outOfBoundsStartTimeMs = nowMs
            } else if (nowMs - outOfBoundsStartTimeMs!! >= 2500L) {
                isOutOfBoundsWarned = true
            }
        } else if (inside || distanceOutside < 2.0) {
            if (inside && distanceOutside == 0.0) {
                outOfBoundsStartTimeMs = null
                isOutOfBoundsWarned = false
            }
        }

        if (isOutOfBoundsWarned) {
            locks.add(RuleLockReason.OOB)
        }

        return locks
    }

    private fun isPointInPolygon(pt: EnuPoint, poly: List<EnuPoint>): Boolean {
        if (poly.size < 3) return false
        var intersectCount = 0
        val x = pt.eastM
        val y = pt.northM

        for (i in poly.indices) {
            val p1 = poly[i]
            val p2 = poly[(i + 1) % poly.size]
            val y1 = p1.northM
            val y2 = p2.northM
            val x1 = p1.eastM
            val x2 = p2.eastM

            if (y > Math.min(y1, y2) && y <= Math.max(y1, y2) && x <= Math.max(x1, x2) && y1 != y2) {
                val xIntersection = (y - y1) * (x2 - x1) / (y2 - y1) + x1
                if (x1 == x2 || x <= xIntersection) {
                    intersectCount++
                }
            }
        }
        return (intersectCount % 2 != 0)
    }

    private fun computeMinDistanceToPolygon(pt: EnuPoint, poly: List<EnuPoint>): Double {
        if (poly.isEmpty()) return 0.0
        var minDist = Double.MAX_VALUE
        for (i in poly.indices) {
            val p1 = poly[i]
            val p2 = poly[(i + 1) % poly.size]
            val dist = pointToSegmentDistance(pt, p1, p2)
            if (dist < minDist) {
                minDist = dist
            }
        }
        return minDist
    }

    private fun pointToSegmentDistance(p: EnuPoint, a: EnuPoint, b: EnuPoint): Double {
        val l2 = (b.eastM - a.eastM) * (b.eastM - a.eastM) + (b.northM - a.northM) * (b.northM - a.northM)
        if (l2 == 0.0) return distance(p, a)
        var t = ((p.eastM - a.eastM) * (b.eastM - a.eastM) + (p.northM - a.northM) * (b.northM - a.northM)) / l2
        t = Math.max(0.0, Math.min(1.0, t))
        val projection = EnuPoint(a.eastM + t * (b.eastM - a.eastM), a.northM + t * (b.northM - a.northM))
        return distance(p, projection)
    }

    private fun distance(p1: EnuPoint, p2: EnuPoint): Double {
        val dx = p1.eastM - p2.eastM
        val dy = p1.northM - p2.northM
        return Math.sqrt(dx * dx + dy * dy)
    }
}
