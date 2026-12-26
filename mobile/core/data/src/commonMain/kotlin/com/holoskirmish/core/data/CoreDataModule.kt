package com.holoskirmish.core.data

import com.holoskirmish.core.ports.*
import org.koin.dsl.module

val coreDataModule = module {
    single<MatchTransportPort> { TcpMatchTransport() }
    single<MatchSessionRepository> {
        MatchSessionRepositoryImpl(
            gearLinkPort = get(),
            tacticalHudPort = get(),
            matchTransportPort = get(),
            spawnZonePort = get(),
            clock = get()
        )
    }
}
