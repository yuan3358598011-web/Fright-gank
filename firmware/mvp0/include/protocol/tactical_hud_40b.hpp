#pragma once

#include <cstddef>
#include <cstdint>

namespace holoskirmish::protocol {

// 40-Byte TacticalHudFrame (frozen across Hardware, Android KMP, and Glasses)
// Wire format:
//   B0..1   : ASCII magic 'H'(0x48), 'S'(0x53)
//   B2      : ver (0x01)
//   B3      : frameType (0=DELTA, 1=FULL, 2=URGENT_ALERT, 3=HEARTBEAT)
//   B4..5   : seq (u16 LE)
//   B6      : hpPct (0..100; hp > 0 => >= 1, 0 <=> DEAD)
//   B7      : flags (b0=DEAD, b1=OOB, b2=LOW_HP, b3=RULE_LOCKED [NO empty-mag!],
//                    b4=TIER0_SIM, b5=GEAR_TAMPER, b6=LOW_AMMO [policy==2 only], b7=OFFLINE_LOCAL)
//   B8      : ammoPolicy (0=HIDE_ALL, 1=SHOW_COUNT, 2=SHOW_COUNT_LOW_WARN)
//   B9..10  : ammo (u16 LE; ONLY HIDE_ALL forces 0xFFFF; policy 1/2 carry real count)
//   B11     : deathState (0=ALIVE, 1=DYING, 2=DEAD_OUTSIDE_SPAWN, 3=RESPAWN_COUNTING,
//                         4=RESPAWN_PAUSED, 5=SPAWN_PROTECTED)
//   B12..13 : respawnS (u16 LE; reused for remaining protect seconds when deathState==5)
//   B14     : oobDs (u8; 0..100 tenths of second; forced 0 when DEAD or OOB==0)
//   B15     : opticsProfile (0..4)
//   B16     : brightnessTier (0=INDOOR, 1=OVERCAST, 2=NOON_SUNLIGHT)
//   B17     : textId (0..8; >8 rejected)
//   B18..35 : reserved (18 bytes MUST be 0x00; ANY non-zero byte drops frame!)
//   B36..39 : crc32 (u32 LE, IEEE 802.3 over B0..B35)

inline constexpr size_t kTacticalHudFrameSize = 40;
inline constexpr uint8_t kHudMagic0 = 0x48;  // 'H'
inline constexpr uint8_t kHudMagic1 = 0x53;  // 'S'
inline constexpr uint8_t kHudVersion = 0x01;
inline constexpr uint16_t kAmmoHiddenSentinel = 0xFFFF;
inline constexpr uint8_t kMaxOobDs = 100;
inline constexpr uint8_t kMaxTextId = 8;

enum class HudFrameType : uint8_t {
    kDelta = 0,
    kFull = 1,
    kAlertPreempt = 2,
    kHeartbeat = 3,
};

enum class SelfAmmoHudPolicy : uint8_t {
    kHideAll = 0,
    kShowCount = 1,
    kShowCountLowWarn = 2,
};

enum class DeathOverlayState : uint8_t {
    kAlive = 0,
    kDying = 1,
    kDeadOutsideSpawn = 2,
    kRespawnCounting = 3,
    kRespawnPaused = 4,
    kSpawnProtected = 5,
};

enum class OpticsProfile : uint8_t {
    kTier0PhoneSim = 0,
    kTier1AudioBrimOnly = 1,
    kTier2MonoPrism = 2,
    kTier2WaveguideGreen = 3,
    kTier2FullColor2D = 4,
};

enum class BrightnessTier : uint8_t {
    kIndoor = 0,        // Helmet RedHalo <= 5 lux
    kOvercast = 1,      // Helmet RedHalo <= 25 lux
    kNoonSunlight = 2,  // Helmet RedHalo <= 25 lux
};

enum class HudTextId : uint8_t {
    kNone = 0,
    kElimReturn = 1,
    kRespawnHold = 2,
    kRespawnPaused = 3,
    kSpawnProtect = 4,
    kOobReturn = 5,
    kGearTamper = 6,
    kOfflineLocal = 7,
    kMatchPaused = 8,
};

namespace hud_flags {
inline constexpr uint8_t kDead = 1U << 0;
inline constexpr uint8_t kOob = 1U << 1;
inline constexpr uint8_t kLowHp = 1U << 2;
inline constexpr uint8_t kRuleLocked = 1U << 3;   // MUST NEVER encode empty-mag!
inline constexpr uint8_t kTier0Sim = 1U << 4;
inline constexpr uint8_t kGearTamper = 1U << 5;
inline constexpr uint8_t kLowAmmoWarn = 1U << 6;  // Valid ONLY when ammoPolicy == kShowCountLowWarn (2)
inline constexpr uint8_t kOfflineLocal = 1U << 7;
}  // namespace hud_flags

struct TacticalHudFrame {
    uint8_t ver = kHudVersion;
    HudFrameType frameType = HudFrameType::kFull;
    uint16_t seq = 0;
    uint8_t hpPct = 100;
    uint8_t flags = 0;
    SelfAmmoHudPolicy ammoPolicy = SelfAmmoHudPolicy::kHideAll;
    uint16_t ammo = kAmmoHiddenSentinel;
    DeathOverlayState deathState = DeathOverlayState::kAlive;
    uint16_t respawnS = 0;
    uint8_t oobDs = 0;
    OpticsProfile opticsProfile = OpticsProfile::kTier0PhoneSim;
    BrightnessTier brightnessTier = BrightnessTier::kIndoor;
    uint8_t textId = 0;
};

// Standard IEEE 802.3 CRC-32 (poly 0xEDB88320, init 0xFFFFFFFF, final XOR 0xFFFFFFFF)
uint32_t computeCrc32Ieee(const uint8_t* data, size_t len) noexcept;

// Safe HP percentage conversion: hp == 0 => 0; hp > 0 => clamp((hp*100 + maxHp/2)/maxHp, 1, 100).
uint8_t computeSafeHpPct(uint8_t hp, uint8_t maxHp) noexcept;

// Enforce all protocol invariants (HIDE_ALL => ammo=0xFFFF & LOW_AMMO=0; SHOW_COUNT => LOW_AMMO=0;
// DEAD => hpPct=0 & OOB=0 & LOW_HP=0 & oobDs=0; OOB==0 => oobDs=0) and serialize to 40 bytes.
bool encodeTacticalHudFrame(const TacticalHudFrame& frame, uint8_t outBuf[kTacticalHudFrameSize]) noexcept;

// Strict decoder: verifies magic 'HS', ver==1, enum ranges (frameType<=3, policy<=2, deathState<=5,
// oobDs<=100, optics<=4, brightness<=2, textId<=8), hpPct<=100 & (hpPct==0 <=> DEAD),
// (deathState in 1..4 <=> DEAD), (DEAD => OOB==0 && LOW_HP==0 && oobDs==0), (OOB==0 => oobDs==0),
// (HIDE_ALL => ammo==0xFFFF && LOW_AMMO==0), (SHOW_COUNT => LOW_AMMO==0),
// ALL 18 reserved bytes [18..35] == 0x00, and IEEE CRC-32. Returns false on ANY violation.
bool decodeTacticalHudFrame(const uint8_t inBuf[kTacticalHudFrameSize], TacticalHudFrame& outFrame) noexcept;

}  // namespace holoskirmish::protocol
