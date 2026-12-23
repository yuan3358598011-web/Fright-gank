#pragma once

#include <cstdint>

#include "hal/hal_interfaces.hpp"
#include "protocol/gearlink_proto.hpp"
#include "protocol/holotag_v21.hpp"

namespace holoskirmish::blaster {

// Decoupled Blaster <-> HitRig bridge interface (in-process on MVP-0; ESP-NOW in Tier-1)
struct IBlasterEventSink {
    virtual ~IBlasterEventSink() = default;
    // Explicit SHOT_FIRED event (ADR-0004: immediately cancels 3s SpawnProtection on HitRig)
    virtual void onBlasterShotFired(uint32_t nowMs, uint16_t maskedSelfAmmo, uint8_t magFlags) noexcept = 0;
    // Explicit pre-match 2s hold pair button broadcast (ADR-0001)
    virtual void onPairButtonHold(uint32_t nowMs) noexcept = 0;
    // Single-board MVP-0 co-located TX blanking hooks (pre-TX start + post-TX +15ms tail after blocking RMT TX)
    virtual void onBlasterTxStarted(uint32_t nowMs, uint32_t blankingDurationMs) noexcept = 0;
    virtual void onBlasterTxFinished(uint32_t finishMs, uint32_t postTxBlankingMs) noexcept = 0;
    // Sync wire-safe ammo telemetry on reload() or configure() so Heartbeat/HUD never stays stale at 0
    virtual void onBlasterAmmoChanged(uint16_t maskedSelfAmmo, uint8_t magFlags) noexcept = 0;
};

inline constexpr uint32_t kPostTxBlankingTailMs = 15;

struct BlasterConfig {
    uint8_t matchSalt = 0;
    uint8_t playerId = 1;
    uint8_t teamId = 1;
    uint8_t damageCode = 2;  // 20 HP default
    uint16_t magCapacity = 30;
    uint16_t fireCooldownMs = 150;
    uint16_t debounceMs = 15;
    uint16_t pairHoldMs = 2000;
    protocol::IrPowerTier powerTier = protocol::IrPowerTier::kIndoor18mA;
    protocol::SelfAmmoHudPolicy ammoPolicy = protocol::SelfAmmoHudPolicy::kHideAll;
};

class BlasterController {
public:
    BlasterController(hal::IClock& clock,
                      hal::IIrTransceiver& ir,
                      hal::IInputButtons& inputs,
                      hal::IBuzzerDriver& buzzer,
                      IBlasterEventSink& sink) noexcept;

    void configure(const BlasterConfig& cfg) noexcept;
    void setTriggerLockMask(uint8_t lockMask) noexcept;
    uint8_t triggerLockMask() const noexcept { return lockMask_; }
    bool isLocked() const noexcept { return lockMask_ != 0; }

    // Manual triggers (useful for host tests & self-test)
    bool attemptFire(uint32_t nowMs) noexcept;
    void reload() noexcept;

    // Periodic poll (zero heap, non-blocking)
    void tick() noexcept;

    // Raw internal ammo (for tests/internal logic only)
    uint16_t rawAmmo() const noexcept { return ammo_; }
    // Wire-safe ammo: strictly masks to 0xFFFF ONLY under HIDE_ALL (policy 1/2 carry real count)
    uint16_t wireSafeAmmo() const noexcept;
    uint8_t magFlags() const noexcept;
    uint8_t rollingSeq() const noexcept { return rollingSeq_; }
    uint32_t totalShotsFired() const noexcept { return totalShots_; }

private:
    hal::IClock& clock_;
    hal::IIrTransceiver& ir_;
    hal::IInputButtons& inputs_;
    hal::IBuzzerDriver& buzzer_;
    IBlasterEventSink& sink_;

    BlasterConfig cfg_{};
    uint8_t lockMask_ = 0;
    uint16_t ammo_ = 30;
    uint8_t rollingSeq_ = 0;
    uint32_t totalShots_ = 0;
    uint32_t lastShotMs_ = 0;

    // Debounce & edge state
    bool fireRawPrev_ = false;
    bool fireStable_ = false;
    uint32_t fireChangeMs_ = 0;

    bool reloadRawPrev_ = false;
    bool reloadStable_ = false;
    uint32_t reloadChangeMs_ = 0;
    uint32_t reloadPressStartMs_ = 0;
    bool pairTriggeredThisHold_ = false;
};

}  // namespace holoskirmish::blaster
