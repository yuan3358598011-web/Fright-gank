package com.holoskirmish.app.arena

import com.holoskirmish.core.ports.*
import kotlinx.coroutines.flow.*

class MockSpawnZoneAdapter(
    initialInZone: Boolean = true
) : SpawnZonePort {

    private val _state = MutableStateFlow(SpawnZoneState(inSpawnZone = initialInZone, beaconId = 1, doubleFactorVerified = true))
    override val state: StateFlow<SpawnZoneState> = _state

    override fun setManualOverride(inZone: Boolean) {
        _state.value = SpawnZoneState(inSpawnZone = inZone, beaconId = 1, doubleFactorVerified = inZone)
    }
}
