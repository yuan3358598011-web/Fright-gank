package com.holoskirmish.core.domain

import com.holoskirmish.core.ports.NetworkPreflightVerdict
import kotlin.test.Test
import kotlin.test.assertEquals

class NetworkPreflightEvaluatorTest {

    @Test
    fun test24GMultilayerBlock() {
        val report = NetworkPreflightEvaluator.evaluate(
            frequencyMhz = 2412,
            vpnActive = false,
            peerCount = 4,
            isOutdoor = false,
            mvp0SingleBoardMode = true
        )
        assertEquals(NetworkPreflightVerdict.BLOCK_24G_MULTIPLAYER, report.verdict)
    }

    @Test
    fun test24GMvp0Allowed() {
        val report = NetworkPreflightEvaluator.evaluate(
            frequencyMhz = 2412,
            vpnActive = false,
            peerCount = 2,
            isOutdoor = false,
            mvp0SingleBoardMode = true
        )
        assertEquals(NetworkPreflightVerdict.WARN_24G_MVP0_ALLOWED, report.verdict)
    }

    @Test
    fun testOutdoorDfsBlock() {
        val report = NetworkPreflightEvaluator.evaluate(
            frequencyMhz = 5300,
            vpnActive = false,
            peerCount = 2,
            isOutdoor = true,
            mvp0SingleBoardMode = true
        )
        assertEquals(NetworkPreflightVerdict.BLOCK_OUTDOOR_DFS_CH52_64, report.verdict)
    }

    @Test
    fun testVpnConflict() {
        val report = NetworkPreflightEvaluator.evaluate(
            frequencyMhz = 5825,
            vpnActive = true,
            peerCount = 2,
            isOutdoor = false,
            mvp0SingleBoardMode = true
        )
        assertEquals(NetworkPreflightVerdict.WARN_VPN_CONFLICT, report.verdict)
        assertEquals(true, report.vpnActive)
    }

    @Test
    fun testOutdoorCh36_48Disclaimer() {
        val report = NetworkPreflightEvaluator.evaluate(
            frequencyMhz = 5200,
            vpnActive = false,
            peerCount = 2,
            isOutdoor = true,
            mvp0SingleBoardMode = true
        )
        assertEquals(NetworkPreflightVerdict.WARN_OUTDOOR_CH36_48_DISCLAIMER, report.verdict)
    }

    @Test
    fun test58GHzPass() {
        val report = NetworkPreflightEvaluator.evaluate(
            frequencyMhz = 5800,
            vpnActive = false,
            peerCount = 2,
            isOutdoor = false,
            mvp0SingleBoardMode = true
        )
        assertEquals(NetworkPreflightVerdict.PASS, report.verdict)
    }
}
