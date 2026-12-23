package com.holoskirmish.core.data

import com.holoskirmish.core.ports.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.test.KoinTest
import org.koin.test.get
import kotlin.test.*

class MatchSessionRepositoryTest : KoinTest {

    class FakeGearLinkPort : GearLinkPort {
        private val _events = MutableSharedFlow<GearLinkEvent>(extraBufferCapacity = 10)
        override val events = _events
        override val transportKind = MutableStateFlow(GearTransportKind.FAKE_SIMULATOR).asStateFlow()
        override suspend fun connect(targetId: String?) = true
        override suspend fun disconnect() {}
        override suspend fun send(command: GearLinkCommand) = true
        suspend fun emitEvent(ev: GearLinkEvent) = _events.emit(ev)
    }

    class FakeTacticalHudPort : TacticalHudPort {
        private val _latest = MutableStateFlow<ByteArray?>(null)
        override val latestFrameBytes: StateFlow<ByteArray?> = _latest.asStateFlow()
        override suspend fun pushFrame(encoded40B: ByteArray) {
            _latest.value = encoded40B
        }
        override suspend fun clear() {
            _latest.value = null
        }
    }

    class FakeSpawnZonePort : SpawnZonePort {
        override val state = MutableStateFlow(SpawnZoneState(true)).asStateFlow()
        override fun setManualOverride(inZone: Boolean) {}
    }

    class FakeClock : MonotonicClock {
        override fun nowMs() = 1000L
    }

    @BeforeTest
    fun setup() {
        startKoin {
            modules(
                coreDataModule,
                module {
                    single<GearLinkPort> { FakeGearLinkPort() }
                    single<TacticalHudPort> { FakeTacticalHudPort() }
                    single<SpawnZonePort> { FakeSpawnZonePort() }
                    single<MonotonicClock> { FakeClock() }
                }
            )
        }
    }

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun testRepositoryKoinResolution() {
        val repo = get<MatchSessionRepository>()
        assertNotNull(repo)
    }

    @Test
    fun testLocalHitDrivingTacticalHudClosedLoop() = runBlocking {
        val repo = get<MatchSessionRepository>()
        val gearPort = get<GearLinkPort>() as FakeGearLinkPort
        val hudPort = get<TacticalHudPort>() as FakeTacticalHudPort

        val rules = MatchRules(matchId = "test-match", matchSalt = MatchSalt(1), maxHp = 100, magCap = 30, ammoPolicy = SelfAmmoHudPolicy.SHOW_COUNT)
        repo.startHosting("test-match", "Host", "token", rules, CombatantId(1), "Alpha", TeamId(1))

        val hitEvent = GearLinkEvent.Hit(
            eventSeq = 1,
            hitRigUptimeMs = 500L,
            srcId = CombatantId(2),
            teamId = TeamId(2),
            damage = 25,
            hitZone = HitZone.CHEST_FRONT,
            hpAfter = 75,
            irSeq = 1
        )

        gearPort.emitEvent(hitEvent)
        kotlinx.coroutines.delay(50)

        val frame = hudPort.latestFrameBytes.value
        assertNotNull(frame)
        assertEquals(40, frame.size)

        repo.leaveMatch()
    }

    @Test
    fun testHideAllZeroLeak() = runBlocking {
        val repo = get<MatchSessionRepository>()
        val gearPort = get<GearLinkPort>() as FakeGearLinkPort
        val hudPort = get<TacticalHudPort>() as FakeTacticalHudPort

        val rules = MatchRules(matchId = "test-match", matchSalt = MatchSalt(1), maxHp = 100, magCap = 30, ammoPolicy = SelfAmmoHudPolicy.HIDE_ALL)
        repo.startHosting("test-match", "Host", "token", rules, CombatantId(1), "Alpha", TeamId(1))

        val frame = hudPort.latestFrameBytes.value
        assertNotNull(frame)
        val decoded = com.holoskirmish.core.protocol.TacticalHudCodec.decode(frame)
        assertTrue(decoded is com.holoskirmish.core.protocol.TacticalHudCodec.HudDecodeResult.Success)
        assertNull((decoded as com.holoskirmish.core.protocol.TacticalHudCodec.HudDecodeResult.Success).model.ammo)

        repo.leaveMatch()
    }
}
