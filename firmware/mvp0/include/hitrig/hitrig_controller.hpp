#pragma once

#include <cstddef>
#include <cstdint>

#include "blaster/blaster_controller.hpp"
#include "hal/hal_interfaces.hpp"
#include "protocol/gearlink_proto.hpp"
#include "protocol/holotag_v21.hpp"
#include "protocol/tactical_hud_40b.hpp"

namespace holoskirmish::hitrig {

// Local Blaster Control Sink (in-process on MVP-0; ESP-NOW Ch8 <10ms on Tier-1)
struct ITriggerLockTarget {
    virtual ~ITriggerLockTarget() = default;
    virtual void setTriggerLockMask(uint8_t lockMask) noexcept = 0;
    // Propagates CMD_MATCH_CFG (matchSalt, playerId, teamId, irPowerTier, ammoPolicy, magCapacity) to Blaster
    virtual void onMatchConfigUpdated(const protocol::CmdMatchCfgPayload& cfg) noexcept { (void)cfg; }
};

inline constexpr size_t kOutboxRingCapacity = 32;
inline constexpr uint32_t kTamperTripMs = 2000;
inline constexpr uint32_t kHeartbeatIntervalMs = 500;    // <= 2 Hz
inline constexpr uint32_t kOutboxRetryIntervalMs = 250;  // Throttle un-ACKed Outbox retries (anti-1kHz flood)

namespace lock_bits {
inline constexpr uint8_t kMatchWait = 1U << 0;
inline constexpr uint8_t kDead = 1U << 1;
inline constexpr uint8_t kOobTimeout = 1U << 2;
inline constexpr uint8_t kGearTamper = 1U << 3;
inline constexpr uint8_t kReferee = 1U << 4;
}  // namespace lock_bits

enum class CombatantLifeState : uint8_t {
    kAlive = 0,
    kDeadOutsideSpawn = 1,
    kRespawnCounting = 2,
    kRespawnPaused = 3,
    kSpawnProtected = 4,
};

struct OutboxEntry {
    uint16_t eventSeq = 0;
    protocol::GearLinkFrame frame{};
    bool occupied = false;
};

// Static 32-entry ring buffer Outbox (zero heap allocation, ADR-0004 offline resilience)
class StaticOutboxRing {
public:
    bool push(uint16_t eventSeq, const protocol::GearLinkFrame& frame) noexcept;
    const OutboxEntry* peekOldest() const noexcept;
    bool ackUpTo(uint16_t ackEventSeq) noexcept;
    size_t count() const noexcept { return count_; }
    uint32_t droppedCount() const noexcept { return droppedCount_; }
    void clear() noexcept;

private:
    OutboxEntry entries_[kOutboxRingCapacity] = {};
    size_t head_ = 0;
    size_t tail_ = 0;
    size_t count_ = 0;
    uint32_t droppedCount_ = 0;
};

class HitRigController : public blaster::IBlasterEventSink {
public:
    HitRigController(hal::IClock& clock,
                     hal::IIrTransceiver& ir,
                     hal::IRedHaloDriver& redHalo,
                     hal::IBuzzerDriver& buzzer,
                     hal::IInputButtons& inputs,
                     hal::IGearLinkTransport& link,
                     ITriggerLockTarget& lockTarget) noexcept;

    void applyMatchConfig(const protocol::CmdMatchCfgPayload& cfg, uint32_t nowMs) noexcept;
    void applyStateCtrl(const protocol::CmdStateCtrlPayload& ctrl, uint32_t nowMs) noexcept;
    void applyBindSync(const protocol::CmdBindSyncPayload& bind) noexcept;
    void handleHostAck(const protocol::AckPayload& ack) noexcept;

    // Main deterministic non-blocking tick (polls IR RX, GearLink RX, tamper, respawn, HB, Outbox)
    void tick() noexcept;

    // Offline dual-factor HoloBeacon respawn feed (BLE RSSI + 10s rolling token + IR verified)
    bool feedBeaconRespawn(uint16_t beaconId, uint8_t beaconTeamId, int8_t bleRssi,
                           bool irVerified, uint32_t rollingWindowToken, uint32_t nowMs) noexcept;

    // IBlasterEventSink overrides (decoupled Blaster -> HitRig events)
    void onBlasterShotFired(uint32_t nowMs, uint16_t maskedSelfAmmo, uint8_t magFlags) noexcept override;
    void onPairButtonHold(uint32_t nowMs) noexcept override;
    void onBlasterTxStarted(uint32_t nowMs, uint32_t blankingDurationMs) noexcept override;
    void onBlasterTxFinished(uint32_t finishMs, uint32_t postTxBlankingMs) noexcept override;
    void onBlasterAmmoChanged(uint16_t maskedSelfAmmo, uint8_t magFlags) noexcept override;

    // Build current 40B TacticalHudFrame snapshot (for phone virtual HUD / local inspection)
    protocol::TacticalHudFrame buildHudSnapshot(uint16_t hudSeq,
                                                protocol::OpticsProfile optics,
                                                bool offlineLocal) const noexcept;

    // Observable state getters
    uint8_t localHp() const noexcept { return localHp_; }
    uint8_t maxHp() const noexcept { return cfg_.maxHp; }
    CombatantLifeState lifeState() const noexcept { return lifeState_; }
    uint8_t activeLockMask() const noexcept { return activeLockMask_; }
    uint16_t remainingCountdownS(uint32_t nowMs) const noexcept;
    uint16_t lastElimLockLatencyUs() const noexcept { return lastElimLockLatencyUs_; }
    const StaticOutboxRing& outbox() const noexcept { return outbox_; }
    uint16_t nextEventSeq() const noexcept { return nextEventSeq_; }

    // Update wire-safe blaster ammo telemetry cached for heartbeats (masked at source)
    void updateBlasterTelemetry(uint16_t maskedAmmo, uint8_t magFlags) noexcept {
        cachedWireAmmo_ = maskedAmmo;
        cachedMagFlags_ = magFlags;
    }

private:
    void processIncomingIr(uint32_t nowMs) noexcept;
    void processIncomingGearLink(uint32_t nowMs) noexcept;
    void handleValidHit(const protocol::HoloTagFrame& irFrame, uint8_t zoneMask, uint32_t nowMs) noexcept;
    void triggerElimination(uint8_t killerSrcId, uint8_t killerTeamId, uint8_t zoneMask, uint32_t nowMs) noexcept;
    void completeRespawn(uint8_t reason, uint16_t beaconId, int8_t rssi, bool irVerified, uint32_t nowMs) noexcept;
    void updateRespawnAndProtection(uint32_t nowMs) noexcept;
    void updateTamperCheck(uint32_t nowMs) noexcept;
    void flushOutboxAndHeartbeat(uint32_t nowMs) noexcept;
    void recomputeAndApplyLock() noexcept;
    void enqueueAuditEvent(protocol::GearLinkMsgType type, const uint8_t* payload, size_t len) noexcept;

    hal::IClock& clock_;
    hal::IIrTransceiver& ir_;
    hal::IRedHaloDriver& redHalo_;
    hal::IBuzzerDriver& buzzer_;
    hal::IInputButtons& inputs_;
    hal::IGearLinkTransport& link_;
    ITriggerLockTarget& lockTarget_;

    protocol::CmdMatchCfgPayload cfg_{};
    CombatantLifeState lifeState_ = CombatantLifeState::kAlive;
    uint8_t localHp_ = 100;
    uint8_t hostLockBits_ = 0;
    uint8_t localLockBits_ = 0;
    uint8_t activeLockMask_ = 0;

    // Co-located single-board TX blanking window (MVP0_CO_LOCATED)
    uint32_t blankingUntilMs_ = 0;

    // RollingSeq dedup per SrcID (32 possible SrcIDs, last rollingSeq + timestamp)
    uint8_t lastSeqBySrc_[32] = {};
    uint32_t lastHitMsBySrc_[32] = {};
    bool seenSrc_[32] = {};

    // Elimination, Respawn & SpawnProtection timers
    uint32_t elimTimeMs_ = 0;
    uint32_t respawnRemainingMs_ = 0;
    uint32_t respawnLastTickMs_ = 0;
    uint32_t spawnProtectUntilMs_ = 0;
    uint16_t lastElimLockLatencyUs_ = 0;

    // Tamper state
    uint32_t tamperStartMs_ = 0;
    bool tamperTiming_ = false;
    uint8_t lastTamperMask_ = 0;

    // Offline beacon 10s rolling anti-replay
    uint32_t lastBeaconRollingToken_ = 0;
    bool hasBeaconToken_ = false;

    // Bind state (ADR-0001)
    uint8_t boundBlasterMac_[6] = {};
    uint8_t boundHelmetMac_[6] = {};
    bool gearLockedForMatch_ = false;

    // Telemetry & Outbox
    uint16_t cachedWireAmmo_ = protocol::kAmmoHiddenSentinel;
    uint8_t cachedMagFlags_ = 0;
    uint16_t nextTxSeq_ = 1;
    uint16_t nextEventSeq_ = 1;
    uint32_t lastHeartbeatMs_ = 0;
    uint32_t lastOutboxFlushMs_ = 0;
    StaticOutboxRing outbox_{};
};

}  // namespace holoskirmish::hitrig
