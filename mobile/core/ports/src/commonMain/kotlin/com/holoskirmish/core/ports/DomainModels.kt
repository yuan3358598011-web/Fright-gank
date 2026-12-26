package com.holoskirmish.core.ports

@JvmInline
value class CombatantId(val value: Int) {
    init {
        require(value in 0..31) { "CombatantId must be 5-bit (0..31), got $value" }
    }
}

@JvmInline
value class TeamId(val value: Int) {
    init {
        require(value in 0..7) { "TeamId must be 3-bit (0..7), got $value" }
    }
}

@JvmInline
value class MatchSalt(val value: Int) {
    init {
        require(value in 0..15) { "MatchSalt must be 4-bit (0..15), got $value" }
    }
}

enum class MatchPhase {
    LOBBY,
    READY_CHECK,
    COUNTDOWN,
    RUNNING,
    POST_GAME,
}

enum class SelfAmmoHudPolicy(val wireCode: Int) {
    HIDE_ALL(0),
    SHOW_COUNT(1),
    SHOW_COUNT_LOW_WARN(2),
}

enum class EmitterPowerTier(val wireCode: Int) {
    INDOOR_18MA(0),
    CORRIDOR_80MA(1),
    OUTDOOR_800MA(2),
}

enum class RespawnPolicy(val wireCode: Int) {
    MVP0_AUTO_TIMER(0),
    SPAWN_ZONE_GNSS_OR_BEACON(1),
}

enum class DeathOverlayState(val wireCode: Int) {
    ALIVE(0),
    DYING(1),
    DEAD_OUTSIDE_SPAWN(2),
    RESPAWN_COUNTING(3),
    RESPAWN_PAUSED(4),
    SPAWN_PROTECTED(5),
}

enum class OpticsProfile(val wireCode: Int) {
    TIER0_PHONE_SIM(0),
    TIER1_AUDIO_BRIM_ONLY(1),
    TIER2_MONO_PRISM(2),
    TIER2_WAVEGUIDE_GREEN(3),
    TIER2_FULLCOLOR_2D(4),
}

enum class BrightnessTier(val wireCode: Int) {
    INDOOR(0),
    OVERCAST(1),
    NOON_SUNLIGHT(2),
}

enum class HudTextId(val wireCode: Int) {
    NONE(0),
    ELIM_RETURN(1),
    RESPAWN_HOLD(2),
    RESPAWN_PAUSED(3),
    SPAWN_PROTECT(4),
    OOB_RETURN(5),
    GEAR_TAMPER(6),
    OFFLINE_LOCAL(7),
    MATCH_PAUSED(8),
}

enum class HudFrameType(val wireCode: Int) {
    DELTA(0),
    FULL(1),
    ALERT_PREEMPT(2),
    HEARTBEAT(3),
}

enum class HitZone(val wireCode: Int) {
    SINGLE_BOARD_MVP0(0),
    CHEST_FRONT(1),
    CHEST_BACK(2),
    SHOULDER_L(3),
    SHOULDER_R(4),
    HELMET(5),
}

/**
 * Rule-driven trigger lock reasons.
 * Iron rule (#51/#56): Empty magazine is NEVER a RuleLockReason so HIDE_ALL never leaks ammo state.
 */
enum class RuleLockReason(val bitMask: Int) {
    DEAD(1 shl 0),
    OOB(1 shl 1),
    GEAR_TAMPER(1 shl 2),
    MOCK_LOCATION(1 shl 3),
    MATCH_PAUSED(1 shl 4),
}

enum class GearTransportKind {
    DISCONNECTED,
    USB_CDC,
    BLE_GATT,
    FAKE_SIMULATOR,
}

enum class LocationSourceKind {
    NONE_MVP0,
    GNSS,
    HOLOBEACON,
    UWB_RESERVED,
}

data class MatchRules(
    val matchId: String,
    val matchSalt: MatchSalt,
    val maxHp: Int = 100,
    val magCap: Int = 30,
    val ammoPolicy: SelfAmmoHudPolicy = SelfAmmoHudPolicy.SHOW_COUNT,
    val powerTier: EmitterPowerTier = EmitterPowerTier.INDOOR_18MA,
    val respawnPolicy: RespawnPolicy = RespawnPolicy.MVP0_AUTO_TIMER,
    val respawnDelayS: Int = 5,
    val spawnProtectS: Int = 3,
    val oobGraceS: Int = 10,
    val luxTier: BrightnessTier = BrightnessTier.INDOOR,
    val isOutdoor: Boolean = false,
    val mvp0SingleBoardMode: Boolean = true,
)

data class CombatantState(
    val id: CombatantId,
    val callsign: String,
    val teamId: TeamId,
    val hp: Int,
    val maxHp: Int,
    val ammo: Int?,
    val magCap: Int?,
    val deathState: DeathOverlayState = DeathOverlayState.ALIVE,
    val respawnRemainS: Int = 0,
    val spawnProtectRemainS: Int = 0,
    val oobRemainDs: Int = 0,
    val ruleLocks: Set<RuleLockReason> = emptySet(),
    val boundBlasterId: String? = null,
    val boundHitRigId: String? = null,
    val kills: Int = 0,
    val deaths: Int = 0,
    val offlineLocal: Boolean = false,
)

/**
 * Self-only TacticalHud projection. Structurally contains ZERO other-player, compass, or map fields.
 */
data class TacticalHudModel(
    val frameType: HudFrameType,
    val seq: Int,
    val hp: Int,
    val maxHp: Int,
    val dead: Boolean,
    val oob: Boolean,
    val lowHp: Boolean,
    val ruleLocked: Boolean,
    val tier0Sim: Boolean,
    val gearTamper: Boolean,
    val lowAmmoWarn: Boolean,
    val offlineLocal: Boolean,
    val ammoPolicy: SelfAmmoHudPolicy,
    val ammo: Int?,
    val deathState: DeathOverlayState,
    val respawnOrProtectRemainS: Int,
    val oobRemainDs: Int,
    val opticsProfile: OpticsProfile,
    val brightnessTier: BrightnessTier,
    val textId: Int = 0,
)

sealed interface GearLinkEvent {
    data class ConnectionChanged(val kind: GearTransportKind, val deviceId: String?) : GearLinkEvent
    data class Hit(
        val eventSeq: Int,
        val hitRigUptimeMs: Long,
        val srcId: CombatantId,
        val teamId: TeamId,
        val damage: Int,
        val hitZone: HitZone,
        val hpAfter: Int,
        val irSeq: Int,
        val mac32: Long = 0L,
    ) : GearLinkEvent

    data class Elimination(
        val eventSeq: Int,
        val hitRigUptimeMs: Long,
        val killerSrcId: CombatantId,
        val killerTeamId: TeamId,
        val mac32: Long = 0L,
    ) : GearLinkEvent

    data class Heartbeat(
        val eventSeq: Int,
        val hitRigUptimeMs: Long,
        val hp: Int,
        val ammoLocal: Int?,
        val lockMask: Int,
        val tamperMask: Int,
        val batteryMv: Int,
        val reloadState: Int,
    ) : GearLinkEvent

    data class RespawnLocal(
        val eventSeq: Int,
        val hitRigUptimeMs: Long,
        val beaconId: Int,
        val newHp: Int,
        val newAmmo: Int?,
        val mac32: Long = 0L,
    ) : GearLinkEvent

    data class ShotFired(
        val eventSeq: Int,
        val hitRigUptimeMs: Long,
        val ammoAfter: Int?,
        val mac32: Long = 0L,
    ) : GearLinkEvent

    data class Tamper(
        val eventSeq: Int,
        val hitRigUptimeMs: Long,
        val tamperMask: Int,
    ) : GearLinkEvent

    data class TestResult(
        val eventSeq: Int,
        val hitRigUptimeMs: Long,
        val rxCount: Int,
        val passed: Boolean,
    ) : GearLinkEvent

    data class BindConfirmed(
        val eventSeq: Int,
        val hitRigId: String,
        val blasterId: String,
    ) : GearLinkEvent
}

sealed interface GearLinkCommand {
    data class ConfigureMatch(
        val seq: Int,
        val matchSalt: MatchSalt,
        val combatantId: CombatantId,
        val teamId: TeamId,
        val rules: MatchRules,
    ) : GearLinkCommand

    data class ControlLock(
        val seq: Int,
        val lockMask: Int,
        val enable: Boolean,
    ) : GearLinkCommand

    data class GrantRespawn(
        val seq: Int,
        val newHp: Int,
        val newAmmo: Int,
    ) : GearLinkCommand

    data class SyncRedHalo(
        val seq: Int,
        val active: Boolean,
        val breathe: Boolean,
        val luxTier: BrightnessTier,
    ) : GearLinkCommand

    data class TriggerSelfTest(val seq: Int) : GearLinkCommand

    data class BindGear(val seq: Int, val combatantId: CombatantId) : GearLinkCommand

    data class Ack(val seq: Int, val ackedSeq: Int, val status: Int = 0) : GearLinkCommand
}

data class EnuPoint(val eastM: Double, val northM: Double)

data class LocationFix(
    val point: EnuPoint,
    val accuracyM: Float,
    val speedMps: Float,
    val isMock: Boolean,
    val monoMs: Long,
)

data class SpawnZoneState(
    val inSpawnZone: Boolean,
    val beaconId: Int? = null,
    val doubleFactorVerified: Boolean = false,
)

data class LanDiscoveredHost(
    val matchId: String,
    val hostName: String,
    val hostAddress: String,
    val tcpPort: Int,
    val token: String,
)

enum class NetworkPreflightVerdict {
    PASS,
    WARN_24G_MVP0_ALLOWED,
    WARN_OUTDOOR_CH36_48_DISCLAIMER,
    WARN_VPN_CONFLICT,
    BLOCK_24G_MULTIPLAYER,
    BLOCK_OUTDOOR_DFS_CH52_64,
}

data class NetworkPreflightReport(
    val verdict: NetworkPreflightVerdict,
    val frequencyMhz: Int?,
    val vpnActive: Boolean,
    val message: String,
)
