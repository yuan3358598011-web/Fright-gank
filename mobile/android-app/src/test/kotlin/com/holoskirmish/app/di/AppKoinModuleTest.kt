package com.holoskirmish.app.di

import android.content.Context
import com.holoskirmish.core.data.coreDataModule
import com.holoskirmish.core.ports.ArenaLocationPort
import com.holoskirmish.core.ports.GearLinkPort
import com.holoskirmish.core.ports.MatchTransportPort
import com.holoskirmish.core.ports.MonotonicClock
import com.holoskirmish.core.ports.SpawnZonePort
import com.holoskirmish.core.ports.TacticalHudPort
import org.junit.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.module
import org.koin.test.verify.verify

class AppKoinModuleTest {

    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun verifyAppKoinModulesGraph() {
        val combined = module {
            includes(androidAppModule, coreDataModule)
        }
        combined.verify(
            extraTypes = listOf(
                Context::class,
                Function1::class,
                MonotonicClock::class,
                GearLinkPort::class,
                TacticalHudPort::class,
                MatchTransportPort::class,
                SpawnZonePort::class,
                ArenaLocationPort::class,
            )
        )
    }
}
