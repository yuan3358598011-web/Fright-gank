#pragma once

#include "hal/hal_interfaces.hpp"
#include "protocol/holotag_v21.hpp"
#include "protocol/gearlink_proto.hpp"
#include "protocol/tactical_hud_40b.hpp"
#include <cstdint>
#include <cstddef>

namespace holoskirmish::testing {

class MockClock : public hal::IClock {
public:
    explicit MockClock(uint32_t startMs = 0) : nowMs_(startMs) {}
    uint32_t millis() const noexcept override { return nowMs_; }
    uint64_t micros() const noexcept override { return static_cast<uint64_t>(nowMs_) * 1000ULL; }
    void advance(uint32_t ms) noexcept { nowMs_ += ms; }
    void set(uint32_t ms) noexcept { nowMs_ = ms; }
private:
    uint32_t nowMs_;
};

struct IrQueueEntry {
    protocol::HoloTagFrame frame;
    uint8_t zoneMask;
};

class MockIrTransceiver : public hal::IIrTransceiver {
public:
    explicit MockIrTransceiver(uint8_t mySrcId, MockClock& clock) 
        : mySrcId_(mySrcId), clock_(clock) {}

    void setPeer(MockIrTransceiver* peer) noexcept { peer_ = peer; }
    void setBlankingUntil(uint32_t untilMs) noexcept { blankingUntilMs_ = untilMs; }
    uint32_t blankingUntil() const noexcept { return blankingUntilMs_; }
    void setSimulateSelfEcho(bool sim, uint32_t durationMs = 31) noexcept {
        simulateSelfEcho_ = sim;
        txDurationMs_ = durationMs;
    }

    bool transmitFrame(const protocol::HoloTagFrame& frame, protocol::IrPowerTier tier) noexcept override {
        (void)tier;
        uint32_t now = clock_.millis();
        if (now < blankingUntilMs_) {
            return false; // Blanked
        }
        clock_.advance(txDurationMs_);
        uint32_t postTxNow = clock_.millis();
        if (simulateSelfEcho_) {
            pushReceived(frame, 0x01);
        }
        if (peer_) {
            if (frame.srcId != peer_->mySrcId_ || !peer_->isBlockedBySelf(postTxNow)) {
                peer_->pushReceived(frame, 0x01);
            }
        }
        return true;
    }

    void flushRxBuffer() noexcept override {
        clearRx();
    }

    bool popReceivedFrame(protocol::HoloTagFrame& outFrame, uint8_t& outZoneMask) noexcept override {
        if (rxQueueHead_ == rxQueueTail_) {
            return false;
        }
        outFrame = rxQueue_[rxQueueHead_].frame;
        outZoneMask = rxQueue_[rxQueueHead_].zoneMask;
        rxQueueHead_ = (rxQueueHead_ + 1) % 16;
        return true;
    }

    void pushReceived(const protocol::HoloTagFrame& frame, uint8_t zoneMask) noexcept {
        size_t nextTail = (rxQueueTail_ + 1) % 16;
        if (nextTail != rxQueueHead_) {
            rxQueue_[rxQueueTail_].frame = frame;
            rxQueue_[rxQueueTail_].zoneMask = zoneMask;
            rxQueueTail_ = nextTail;
        }
    }

    bool isBlockedBySelf(uint32_t now) const noexcept {
        return now < blankingUntilMs_;
    }

    void clearRx() noexcept {
        rxQueueHead_ = rxQueueTail_ = 0;
    }

private:
    uint8_t mySrcId_;
    MockClock& clock_;
    MockIrTransceiver* peer_ = nullptr;
    uint32_t blankingUntilMs_ = 0;
    bool simulateSelfEcho_ = false;
    uint32_t txDurationMs_ = 31;
    IrQueueEntry rxQueue_[16] = {};
    size_t rxQueueHead_ = 0;
    size_t rxQueueTail_ = 0;
};

class MockRedHaloDriver : public hal::IRedHaloDriver {
public:
    void setState(protocol::RedHaloMode mode, protocol::BrightnessTier ambientTier) noexcept override {
        mode_ = mode;
        ambientTier_ = ambientTier;
    }
    void tick(uint32_t nowMs) noexcept override {
        lastTickMs_ = nowMs;
    }
    protocol::RedHaloMode mode() const noexcept { return mode_; }
    protocol::BrightnessTier ambientTier() const noexcept { return ambientTier_; }
private:
    protocol::RedHaloMode mode_ = protocol::RedHaloMode::kOff;
    protocol::BrightnessTier ambientTier_ = protocol::BrightnessTier::kIndoor;
    uint32_t lastTickMs_ = 0;
};

class MockBuzzer : public hal::IBuzzerDriver {
public:
    void beep(uint16_t durationMs) noexcept override {
        beeping_ = true;
        lastDuration_ = durationMs;
        beepCount_++;
    }
    void tick(uint32_t nowMs) noexcept override {
        (void)nowMs;
        beeping_ = false;
    }
    bool isBeeping() const noexcept { return beeping_; }
    uint32_t beepCount() const noexcept { return beepCount_; }
    uint16_t lastDuration() const noexcept { return lastDuration_; }
    void resetCounters() noexcept { beepCount_ = 0; beeping_ = false; }
private:
    bool beeping_ = false;
    uint32_t beepCount_ = 0;
    uint16_t lastDuration_ = 0;
};

class MockButtons : public hal::IInputButtons {
public:
    bool isFirePressed() const noexcept override { return firePressed_; }
    bool isReloadPairPressed() const noexcept override { return reloadPairPressed_; }
    uint8_t readTamperMask() const noexcept override { return tamperMask_; }

    void setFire(bool pressed) noexcept { firePressed_ = pressed; }
    void setReloadPair(bool pressed) noexcept { reloadPairPressed_ = pressed; }
    void setTamperMask(uint8_t mask) noexcept { tamperMask_ = mask; }
private:
    bool firePressed_ = false;
    bool reloadPairPressed_ = false;
    uint8_t tamperMask_ = 0;
};

class MockGearLinkTransport : public hal::IGearLinkTransport {
public:
    explicit MockGearLinkTransport(const uint8_t mac[6]) {
        for (int i = 0; i < 6; ++i) mac_[i] = mac[i];
    }

    void setPeer(MockGearLinkTransport* peer) noexcept { peer_ = peer; }
    void setConnected(bool c) noexcept { connected_ = c; }

    bool sendFrame(const protocol::GearLinkFrame& frame) noexcept override {
        sentCount_++;
        lastSent_ = frame;
        if (peer_ && connected_) {
            peer_->pushRx(frame);
        }
        return true;
    }

    bool popFrame(protocol::GearLinkFrame& outFrame) noexcept override {
        if (rxHead_ == rxTail_) return false;
        outFrame = rxQueue_[rxHead_];
        rxHead_ = (rxHead_ + 1) % 16;
        return true;
    }

    bool isConnected() const noexcept override { return connected_; }

    void getDeviceMac(uint8_t outMac[6]) const noexcept override {
        for (int i = 0; i < 6; ++i) outMac[i] = mac_[i];
    }

    void pushRx(const protocol::GearLinkFrame& frame) noexcept {
        size_t nextTail = (rxTail_ + 1) % 16;
        if (nextTail != rxHead_) {
            rxQueue_[rxTail_] = frame;
            rxTail_ = nextTail;
        }
    }

    uint32_t sentCount() const noexcept { return sentCount_; }
    const protocol::GearLinkFrame& lastSent() const noexcept { return lastSent_; }
    void clearRx() noexcept { rxHead_ = rxTail_ = 0; }

private:
    uint8_t mac_[6] = {};
    bool connected_ = true;
    MockGearLinkTransport* peer_ = nullptr;
    uint32_t sentCount_ = 0;
    protocol::GearLinkFrame lastSent_{};
    protocol::GearLinkFrame rxQueue_[16] = {};
    size_t rxHead_ = 0;
    size_t rxTail_ = 0;
};

}  // namespace holoskirmish::testing
