package com.holoskirmish.core.domain

import com.holoskirmish.core.ports.NetworkPreflightReport
import com.holoskirmish.core.ports.NetworkPreflightVerdict

object NetworkPreflightEvaluator {
    fun evaluate(
        frequencyMhz: Int?,
        vpnActive: Boolean,
        peerCount: Int,
        isOutdoor: Boolean,
        mvp0SingleBoardMode: Boolean
    ): NetworkPreflightReport {
        // Priority 1: 2.4GHz (2400..2500) with >=3 peers OR non-MVP0 single board mode -> BLOCK_24G_MULTIPLAYER
        if (frequencyMhz != null && frequencyMhz in 2400..2500) {
            if (peerCount >= 3 || !mvp0SingleBoardMode) {
                return NetworkPreflightReport(
                    verdict = NetworkPreflightVerdict.BLOCK_24G_MULTIPLAYER,
                    frequencyMhz = frequencyMhz,
                    vpnActive = vpnActive,
                    message = "2.4GHz congested for multiplayer (>=3 players or non-MVP0 mode)"
                )
            }
        }

        // Priority 2: Outdoor DFS radar channels (5250..5350 MHz) && isOutdoor -> BLOCK_OUTDOOR_DFS_CH52_64
        if (frequencyMhz != null && frequencyMhz in 5250..5350 && isOutdoor) {
            return NetworkPreflightReport(
                verdict = NetworkPreflightVerdict.BLOCK_OUTDOOR_DFS_CH52_64,
                frequencyMhz = frequencyMhz,
                vpnActive = vpnActive,
                message = "Outdoor DFS radar channel Ch 52-64 (5250-5350 MHz) blocked"
            )
        }

        // Priority 3: VPN active -> WARN_VPN_CONFLICT
        if (vpnActive) {
            return NetworkPreflightReport(
                verdict = NetworkPreflightVerdict.WARN_VPN_CONFLICT,
                frequencyMhz = frequencyMhz,
                vpnActive = true,
                message = "VPN is active, potential routing conflict or latency penalty"
            )
        }

        // Priority 4: MVP0 <=2 players single board mode 2.4GHz -> WARN_24G_MVP0_ALLOWED
        if (frequencyMhz != null && frequencyMhz in 2400..2500) {
            return NetworkPreflightReport(
                verdict = NetworkPreflightVerdict.WARN_24G_MVP0_ALLOWED,
                frequencyMhz = frequencyMhz,
                vpnActive = vpnActive,
                message = "2.4GHz allowed in MVP-0 single board mode (<=2 players)"
            )
        }

        // Priority 5: Outdoor Ch 36-48 (5150..5250 MHz) && isOutdoor -> WARN_OUTDOOR_CH36_48_DISCLAIMER
        if (frequencyMhz != null && frequencyMhz in 5150..5250 && isOutdoor) {
            return NetworkPreflightReport(
                verdict = NetworkPreflightVerdict.WARN_OUTDOOR_CH36_48_DISCLAIMER,
                frequencyMhz = frequencyMhz,
                vpnActive = vpnActive,
                message = "Outdoor Ch 36-48 (5150-5250 MHz) requires regulatory disclaimer acceptance"
            )
        }

        // Priority 6: 5.8GHz Ch 149-165 (5725..5850 MHz) or indoor 5GHz -> PASS
        return NetworkPreflightReport(
            verdict = NetworkPreflightVerdict.PASS,
            frequencyMhz = frequencyMhz,
            vpnActive = vpnActive,
            message = "Network preflight passed"
        )
    }
}
