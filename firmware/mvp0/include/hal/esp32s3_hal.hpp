#pragma once

#include "hal/hal_interfaces.hpp"

#if !defined(MVP0_HOST_BUILD)

namespace holoskirmish::hal {

class Esp32S3Clock final : public IClock {
public:
    uint32_t millis() const noexcept override;
    uint64_t micros() const noexcept override;
};

class Esp32S3IrTransceiver final : public IIrTransceiver {
public:
    void begin() noexcept;
    bool transmitFrame(const protocol::HoloTagFrame& frame, protocol::IrPowerTier tier) noexcept override;
    bool popReceivedFrame(protocol::HoloTagFrame& outFrame, uint8_t& outZoneMask) noexcept override;
    void flushRxBuffer() noexcept override;
};

class Esp32S3RedHaloDriver final : public IRedHaloDriver {
public:
    void begin() noexcept;
    void setState(protocol::RedHaloMode mode, protocol::BrightnessTier ambientTier) noexcept override;
    void tick(uint32_t nowMs) noexcept override;

private:
    protocol::RedHaloMode mode_ = protocol::RedHaloMode::kOff;
    protocol::BrightnessTier ambientTier_ = protocol::BrightnessTier::kIndoor;
};

class Esp32S3Buzzer final : public IBuzzerDriver {
public:
    void begin() noexcept;
    void beep(uint16_t durationMs) noexcept override;
    void tick(uint32_t nowMs) noexcept override;

private:
    bool beeping_ = false;
    uint32_t beepEndMs_ = 0;
};

class Esp32S3Buttons final : public IInputButtons {
public:
    void begin() noexcept;
    bool isFirePressed() const noexcept override;
    bool isReloadPairPressed() const noexcept override;
    uint8_t readTamperMask() const noexcept override;
};

class Esp32S3GearLinkTransport final : public IGearLinkTransport {
public:
    void begin(const char* bleDeviceName) noexcept;
    void poll() noexcept;
    bool sendFrame(const protocol::GearLinkFrame& frame) noexcept override;
    bool popFrame(protocol::GearLinkFrame& outFrame) noexcept override;
    bool isConnected() const noexcept override;
    void getDeviceMac(uint8_t outMac[6]) const noexcept override;

private:
    static constexpr size_t kRxQueueCap = 8;
    protocol::GearLinkFrame rxQueue_[kRxQueueCap] = {};
    size_t rxHead_ = 0;
    size_t rxTail_ = 0;
    size_t rxCount_ = 0;
    uint8_t cobsBuf_[protocol::kGearLinkMaxCobsSize] = {};
    size_t cobsLen_ = 0;
    bool bleConnected_ = false;
    bool cdcActive_ = false;
    void enqueueDecoded(const uint8_t* raw, size_t rawLen) noexcept;
};

}  // namespace holoskirmish::hal

#endif
