package com.holoskirmish.core.data

import com.holoskirmish.core.ports.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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
        val sentCommands = mutableListOf<GearLinkCommand>()

        override suspend fun connect(targetId: String?) = true
        override suspend fun disconnect() {}
        override suspend fun send(command: GearLinkCommand): Boolean {
            sentCommands.add(command)
            return true
        }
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

    class FakeMatchTransportPort : MatchTransportPort {
        private val _discoveredHosts = MutableStateFlow<List<LanDiscoveredHost>>(emptyList())
        override val discoveredHosts = _discoveredHosts.asStateFlow()
        private val _inboundFrames = MutableSharedFlow<LanInboundFrame>(extraBufferCapacity = 10)
        override val inboundFrames = _inboundFrames.asSharedFlow()
        private val _connected = MutableStateFlow(false)
        override val connected = _connected.asStateFlow()

        val sentToHostList = mutableListOf<ByteArray>()

        override suspend fun startHost(matchId: String, hostName: String, token: String, tcpPort: Int): Int {
            _connected.value = true
            return if (tcpPort == 0) 17501 else tcpPort
        }
        override suspend fun stopHost() { _connected.value = false }
        override suspend fun connectToHost(address: String, tcpPort: Int, token: String): Boolean {
            _connected.value = true
            return true
        }
        override suspend fun disconnect() { _connected.value = false }
        override suspend fun sendToHost(frame: ByteArray): Boolean {
            sentToHostList.add(frame)
            return true
        }
        override suspend fun sendToPeer(peerId: String, frame: ByteArray) = true
        override suspend fun broadcastFromHost(frame: ByteArray) {}

        suspend fun emitInbound(peerId: String, frame: ByteArray) = _inboundFrames.emit(LanInboundFrame(peerId, frame))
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
                    single<MatchTransportPort> { FakeMatchTransportPort() }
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
    fun testLocalHitDrivingTacticalHudClosedLoopAndAck() = runBlocking {
        val repo = get<MatchSessionRepository>()
        val gearPort = get<GearLinkPort>() as FakeGearLinkPort
        val hudPort = get<TacticalHudPort>() as FakeTacticalHudPort

        val rules = MatchRules(matchId = "test-match", matchSalt = MatchSalt(1), maxHp = 100, magCap = 30, ammoPolicy = SelfAmmoHudPolicy.SHOW_COUNT)
        repo.startHosting("test-match", "Host", "token", rules, CombatantId(1), "Alpha", TeamId(1))

        // Verify ConfigureMatch sent automatically on startHosting
        assertTrue(gearPort.sentCommands.any { it is GearLinkCommand.ConfigureMatch })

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

        // Verify Ack command sent back to gear for eventSeq = 1
        assertTrue(gearPort.sentCommands.any { it is GearLinkCommand.Ack && it.ackedSeq == 1 })

        val frame = hudPort.latestFrameBytes.value
        assertNotNull(frame)
        assertEquals(40, frame.size)

        repo.leaveMatch()
    }

    @Test
    fun testStartSoloPracticeOutputsImmediateFrameAndHp() = runBlocking {
        val repo = get<MatchSessionRepository>()
        val gearPort = get<GearLinkPort>() as FakeGearLinkPort
        val hudPort = get<TacticalHudPort>() as FakeTacticalHudPort

        val rules = MatchRules(matchId = "solo", matchSalt = MatchSalt(1), maxHp = 100, magCap = 30, ammoPolicy = SelfAmmoHudPolicy.SHOW_COUNT)
        repo.startSoloPractice(rules)

        assertTrue(gearPort.sentCommands.any { it is GearLinkCommand.ConfigureMatch })
        val frame = hudPort.latestFrameBytes.value
        assertNotNull(frame)
        assertEquals(40, frame.size)

        val decoded = com.holoskirmish.core.protocol.TacticalHudCodec.decode(frame)
        assertTrue(decoded is com.holoskirmish.core.protocol.TacticalHudCodec.HudDecodeResult.Success)
        assertEquals(100, (decoded as com.holoskirmish.core.protocol.TacticalHudCodec.HudDecodeResult.Success).model.hp)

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

    @Test
    fun testArenaOobNoFalseAlarm() = runBlocking {
        val repo = get<MatchSessionRepository>() as MatchSessionRepositoryImpl
        repo.setArenaOob(false)
        val rules = MatchRules(matchId = "test", matchSalt = MatchSalt(1))
        repo.startHosting("test", "Host", "token", rules, CombatantId(1), "Alpha", TeamId(1))
        val state = repo.uiState.value.selfState
        assertNotNull(state)
        assertFalse(state.ruleLocks.contains(RuleLockReason.OOB))
        repo.leaveMatch()
    }
}
