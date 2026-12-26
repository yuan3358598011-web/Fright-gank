package com.holoskirmish.core.ports

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface MonotonicClock {
    fun nowMs(): Long
}

/**
 * Hardware link abstraction (USB-CDC, BLE GATT, or Fake simulator).
 * Must NEVER assume a global BLE singleton so Tier-2 TacticalHudPort can own an independent BLE session.
 */
interface GearLinkPort {
    val events: Flow<GearLinkEvent>
    val transportKind: StateFlow<GearTransportKind>

    suspend fun connect(targetId: String? = null): Boolean
    suspend fun disconnect()
    suspend fun send(command: GearLinkCommand): Boolean
}

/**
 * Self-only TacticalHud output abstraction consuming the exact frozen 40B binary frame.
 */
interface TacticalHudPort {
    val latestFrameBytes: StateFlow<ByteArray?>

    suspend fun pushFrame(encoded40B: ByteArray)
    suspend fun clear()
}

data class LanInboundFrame(
    val peerId: String,
    val payload: ByteArray,
)

/**
 * Local-network transport for MatchHost and Combatant clients (loopback 127.0.0.1 for host player).
 */
interface MatchTransportPort {
    val discoveredHosts: Flow<List<LanDiscoveredHost>>
    val inboundFrames: Flow<LanInboundFrame>
    val connected: StateFlow<Boolean>

    suspend fun startHost(matchId: String, hostName: String, token: String, tcpPort: Int = 17501): Int
    suspend fun stopHost()
    suspend fun connectToHost(address: String, tcpPort: Int, token: String): Boolean
    suspend fun disconnect()
    suspend fun sendToHost(frame: ByteArray): Boolean
    suspend fun sendToPeer(peerId: String, frame: ByteArray): Boolean
    suspend fun broadcastFromHost(frame: ByteArray)
}

interface ArenaLocationPort {
    val sourceKind: LocationSourceKind
    val fixes: Flow<LocationFix>
}

interface SpawnZonePort {
    val state: StateFlow<SpawnZoneState>
    fun setManualOverride(inZone: Boolean)
}
