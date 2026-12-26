#include "blaster/blaster_controller.hpp"

namespace holoskirmish::blaster {

BlasterController::BlasterController(hal::IClock& clock,
                                     hal::IIrTransceiver& ir,
                                     hal::IInputButtons& inputs,
                                     hal::IBuzzerDriver& buzzer,
                                     IBlasterEventSink& sink) noexcept
    : clock_(clock), ir_(ir), inputs_(inputs), buzzer_(buzzer), sink_(sink) {}

void BlasterController::configure(const BlasterConfig& cfg) noexcept {
    cfg_ = cfg;
    if (ammo_ > cfg_.magCapacity) {
        ammo_ = cfg_.magCapacity;
    }
    sink_.onBlasterAmmoChanged(wireSafeAmmo(), magFlags());
}

void BlasterController::setTriggerLockMask(uint8_t lockMask) noexcept {
    lockMask_ = lockMask;
}

uint16_t BlasterController::wireSafeAmmo() const noexcept {
    if (cfg_.ammoPolicy == protocol::SelfAmmoHudPolicy::kHideAll) {
        return protocol::kAmmoHiddenSentinel;
    }
    return ammo_;
}

uint8_t BlasterController::magFlags() const noexcept {
    uint8_t flags = 0;
    if (ammo_ > 0) {
        flags |= (1U << 0);
    }
    flags |= (1U << 1); // boltReady
    return flags;
}

void BlasterController::reload() noexcept {
    ammo_ = cfg_.magCapacity;
    sink_.onBlasterAmmoChanged(wireSafeAmmo(), magFlags());
}

bool BlasterController::attemptFire(uint32_t nowMs) noexcept {
    if (lockMask_ != 0) {
        return false;
    }
    // Allow first shot (totalShots_ == 0) even if nowMs < fireCooldownMs
    if (totalShots_ > 0 && (nowMs - lastShotMs_) < cfg_.fireCooldownMs) {
        return false;
    }
    if (ammo_ == 0) {
        buzzer_.beep(40);
        return false;
    }

    lastShotMs_ = nowMs;
    --ammo_;
    ++totalShots_;
    rollingSeq_ = (rollingSeq_ + 1) & 7;

    protocol::HoloTagFrame frame{};
    frame.packetType = protocol::IrPacketType::kFire;
    frame.matchSalt = cfg_.matchSalt;
    frame.srcId = cfg_.playerId;
    frame.teamId = cfg_.teamId;
    frame.damageCode = cfg_.damageCode;
    frame.rollingSeq = rollingSeq_;

    sink_.onBlasterTxStarted(nowMs, protocol::kTxBlankingMs);
    ir_.transmitFrame(frame, cfg_.powerTier);
    ir_.flushRxBuffer();
    uint32_t finishMs = clock_.millis();
    sink_.onBlasterTxFinished(finishMs, kPostTxBlankingTailMs);
    sink_.onBlasterShotFired(finishMs, wireSafeAmmo(), magFlags());

    return true;
}

void BlasterController::tick() noexcept {
    uint32_t nowMs = clock_.millis();

    // Fire button debounce
    bool fireRaw = inputs_.isFirePressed();
    if (fireRaw != fireRawPrev_) {
        fireRawPrev_ = fireRaw;
        fireChangeMs_ = nowMs;
    }
    if ((nowMs - fireChangeMs_) >= cfg_.debounceMs) {
        if (fireRaw != fireStable_) {
            fireStable_ = fireRaw;
            if (fireStable_) {
                attemptFire(nowMs);
            }
        }
    }

    // Reload / Pair button debounce & hold
    bool reloadRaw = inputs_.isReloadPairPressed();
    if (reloadRaw != reloadRawPrev_) {
        reloadRawPrev_ = reloadRaw;
        reloadChangeMs_ = nowMs;
    }
    if ((nowMs - reloadChangeMs_) >= cfg_.debounceMs) {
        if (reloadRaw != reloadStable_) {
            reloadStable_ = reloadRaw;
            if (reloadStable_) {
                reloadPressStartMs_ = nowMs;
                pairTriggeredThisHold_ = false;
            } else {
                if (!pairTriggeredThisHold_) {
                    reload();
                }
                reloadPressStartMs_ = 0;
                pairTriggeredThisHold_ = false;
            }
        }
    }

    if (reloadStable_ && reloadPressStartMs_ != 0 && !pairTriggeredThisHold_) {
        if ((nowMs - reloadPressStartMs_) >= cfg_.pairHoldMs) {
            pairTriggeredThisHold_ = true;
            sink_.onPairButtonHold(nowMs);
        }
    }
}

}  // namespace holoskirmish::blaster
