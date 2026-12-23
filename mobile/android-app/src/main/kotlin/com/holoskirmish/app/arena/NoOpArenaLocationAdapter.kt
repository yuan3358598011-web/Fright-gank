package com.holoskirmish.app.arena

import com.holoskirmish.core.ports.*
import kotlinx.coroutines.flow.*

class NoOpArenaLocationAdapter : ArenaLocationPort {
    override val sourceKind: LocationSourceKind = LocationSourceKind.NONE_MVP0
    override val fixes: Flow<LocationFix> = emptyFlow()
}
