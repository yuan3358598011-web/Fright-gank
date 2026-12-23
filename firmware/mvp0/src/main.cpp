#if !defined(MVP0_HOST_BUILD)

#include <Arduino.h>
#include <new>
#include "hal/esp32s3_hal.hpp"
#include "blaster/blaster_controller.hpp"
#include "hitrig/hitrig_controller.hpp"

// Static driver instances
static holoskirmish::hal::Esp32S3Clock g_clock;
static holoskirmish::hal::Esp32S3IrTransceiver g_ir;
static holoskirmish::hal::Esp32S3RedHaloDriver g_redHalo;
static holoskirmish::hal::Esp32S3Buzzer g_buzzer;
static holoskirmish::hal::Esp32S3Buttons g_buttons;
static holoskirmish::hal::Esp32S3GearLinkTransport g_link;

// Aligned static storage for controllers (zero dynamic memory allocation)
static alignas(holoskirmish::hitrig::HitRigController) uint8_t g_hitRigStorage[sizeof(holoskirmish::hitrig::HitRigController)];
static alignas(holoskirmish::blaster::BlasterController) uint8_t g_blasterStorage[sizeof(holoskirmish::blaster::BlasterController)];

class LocalLockTarget : public holoskirmish::hitrig::ITriggerLockTarget {
public:
    explicit LocalLockTarget(holoskirmish::blaster::BlasterController& blaster) noexcept : blaster_(blaster) {}
    void setTriggerLockMask(uint8_t lockMask) noexcept override {
        blaster_.setTriggerLockMask(lockMask);
    }
    void onMatchConfigUpdated(const holoskirmish::protocol::CmdMatchCfgPayload& cfg) noexcept override {
        holoskirmish::blaster::BlasterConfig bcfg{};
        bcfg.matchSalt = cfg.matchSalt;
        bcfg.playerId = cfg.playerId;
        bcfg.teamId = cfg.teamId;
        bcfg.damageCode = 2;  // 20 HP default (MVP-0)
        bcfg.magCapacity = cfg.magCapacity;
        bcfg.powerTier = cfg.irPowerTier;
        bcfg.ammoPolicy = cfg.ammoPolicy;
        blaster_.configure(bcfg);
        blaster_.reload();
    }
private:
    holoskirmish::blaster::BlasterController& blaster_;
};

static holoskirmish::hitrig::HitRigController* g_hitRig = nullptr;
static holoskirmish::blaster::BlasterController* g_blaster = nullptr;
static LocalLockTarget* g_lockTarget = nullptr;

void setup() {
    // Initialize HAL drivers
    g_ir.begin();
    g_redHalo.begin();
    g_buzzer.begin();
    g_buttons.begin();
    g_link.begin("MVP0-HoloSkirmish");

    // Construct controllers using placement new
    auto* hitRigPtr = reinterpret_cast<holoskirmish::hitrig::HitRigController*>(g_hitRigStorage);

    g_blaster = new (g_blasterStorage) holoskirmish::blaster::BlasterController(
        g_clock, g_ir, g_buttons, g_buzzer, *hitRigPtr
    );

    static LocalLockTarget lockTarget(*g_blaster);
    g_lockTarget = &lockTarget;

    g_hitRig = new (g_hitRigStorage) holoskirmish::hitrig::HitRigController(
        g_clock, g_ir, g_redHalo, g_buzzer, g_buttons, g_link, *g_lockTarget
    );

    // Derive distinct standalone default playerId (1..31) from device MAC so 2 boards
    // can immediately run Day-1 buzzer firing test before phone CMD_MATCH_CFG arrives.
    uint8_t mac[6] = {};
    g_link.getDeviceMac(mac);
    holoskirmish::protocol::CmdMatchCfgPayload bootCfg{};
    bootCfg.playerId = static_cast<uint8_t>((mac[5] % 31U) + 1U);
    bootCfg.teamId = static_cast<uint8_t>((mac[5] & 0x01U) + 1U);
    g_hitRig->applyMatchConfig(bootCfg, g_clock.millis());
}

void loop() {
    if (g_blaster) {
        g_blaster->tick();
    }
    if (g_hitRig) {
        g_hitRig->tick();
    }
    delay(1);
}

#endif
