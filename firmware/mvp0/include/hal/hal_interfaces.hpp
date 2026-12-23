#pragma once

#include <cstddef>
#include <cstdint>

#include "protocol/gearlink_proto.hpp"
#include "protocol/holotag_v21.hpp"
#include "protocol/tactical_hud_40b.hpp"

namespace holoskirmish::hal {

// Frozen MVP-0 ESP32-S3-WROOM-1-N16R8 Safe Pinout (zero Strapping/PSRAM/USB conflicts)
namespace pins {
inline constexpr uint8_t kIrTx = 4;            // RMT TX Ch0 -> AC-coupled S8050 -> TSAL6100
inline constexpr uint8_t kIrRx = 5;            // RMT RX Ch4 <- TSOP4856 (1=OUT,2=GND,3=VS)
inline constexpr uint8_t kBtnFire = 6;         // Tactile switch to GND (INPUT_PULLUP)
inline constexpr uint8_t kBtnReloadPair = 7;   // Short=Reload, Hold 2s=ADR-0001 Pair broadcast
inline constexpr uint8_t kLedDeathRed = 8;     // 220 ohm -> 5mm red LED (RedHaloDriver)
inline constexpr uint8_t kBuzzerIo = 9;        // 3.3V active buzzer module (transistor-buffered)
inline constexpr uint8_t kStatusWs2812 = 48;   // Onboard RGB (HIDE_ALL: 0 ammo visual!)
}  // namespace pins

// Mainstream Taobao 3.3V active buzzer modules (with onboard transistor) are active-LOW by default.
// Override with -DBUZZER_ACTIVE_LOW=0 in platformio.ini if using an active-HIGH buzzer module.
#ifndef BUZZER_ACTIVE_LOW
#define BUZZER_ACTIVE_LOW 1
#endif
inline constexpr bool kBuzzerActiveLow = (BUZZER_ACTIVE_LOW != 0);

// RedHalo safety ceiling (Gate 4: <= 1.0 Hz, NEVER 3-30 Hz strobe; <=5 lux indoor / <=25 lux outdoor)
inline constexpr uint32_t kRedHaloBreathPeriodMs = 1250;  // 0.8 Hz sine/triangle breath

struct IClock {
    virtual ~IClock() = default;
    virtual uint32_t millis() const noexcept = 0;
    virtual uint64_t micros() const noexcept = 0;
};

struct IIrTransceiver {
    virtual ~IIrTransceiver() = default;
    virtual bool transmitFrame(const protocol::HoloTagFrame& frame, protocol::IrPowerTier tier) noexcept = 0;
    // Pops next decoded IR frame (with zoneMask: bit0=MVP-0 board RX). Returns false if empty.
    virtual bool popReceivedFrame(protocol::HoloTagFrame& outFrame, uint8_t& outZoneMask) noexcept = 0;
    // Drains any self-echo pulses accumulated in RX hardware ringbuf immediately after blocking TX.
    virtual void flushRxBuffer() noexcept {}
};

struct IRedHaloDriver {
    virtual ~IRedHaloDriver() = default;
    // Hardware-enforced <= 1.0 Hz (0.8 Hz breath) and <=5 / <=25 lux brightness cap.
    virtual void setState(protocol::RedHaloMode mode, protocol::BrightnessTier ambientTier) noexcept = 0;
    virtual void tick(uint32_t nowMs) noexcept = 0;
};

struct IBuzzerDriver {
    virtual ~IBuzzerDriver() = default;
    virtual void beep(uint16_t durationMs) noexcept = 0;
    virtual void tick(uint32_t nowMs) noexcept = 0;
};

struct IInputButtons {
    virtual ~IInputButtons() = default;
    virtual bool isFirePressed() const noexcept = 0;
    virtual bool isReloadPairPressed() const noexcept = 0;
    // Optional tamper sensor read (PH2.0-5P LOOP_GND bitmask in Tier-1; 0 in MVP-0).
    virtual uint8_t readTamperMask() const noexcept = 0;
};

struct IGearLinkTransport {
    virtual ~IGearLinkTransport() = default;
    virtual bool sendFrame(const protocol::GearLinkFrame& frame) noexcept = 0;
    virtual bool popFrame(protocol::GearLinkFrame& outFrame) noexcept = 0;
    virtual bool isConnected() const noexcept = 0;
    virtual void getDeviceMac(uint8_t outMac[6]) const noexcept = 0;
};

}  // namespace holoskirmish::hal
