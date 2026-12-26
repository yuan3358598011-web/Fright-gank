#include "protocol/tactical_hud_40b.hpp"
#include <cstdlib>

namespace holoskirmish::protocol {

uint32_t computeCrc32Ieee(const uint8_t* data, size_t len) noexcept {
    uint32_t crc = 0xFFFFFFFFU;
    if (!data) return ~crc;
    for (size_t i = 0; i < len; ++i) {
        crc ^= data[i];
        for (uint8_t j = 0; j < 8; ++j) {
            if (crc & 1U) {
                crc = (crc >> 1) ^ 0xEDB88320U;
            } else {
                crc >>= 1U;
            }
        }
    }
    return ~crc;
}

uint8_t computeSafeHpPct(uint8_t hp, uint8_t maxHp) noexcept {
    if (hp == 0 || maxHp == 0) {
        return 0;
    }
    if (hp >= maxHp) {
        return 100;
    }
    uint32_t num = static_cast<uint32_t>(hp) * 100U + (static_cast<uint32_t>(maxHp) / 2U);
    uint32_t pct = num / static_cast<uint32_t>(maxHp);
    if (pct < 1U) pct = 1U;
    if (pct > 100U) pct = 100U;
    return static_cast<uint8_t>(pct);
}

static inline void writeU16LE(uint8_t* buf, uint16_t val) noexcept {
    buf[0] = static_cast<uint8_t>(val & 0xFFU);
    buf[1] = static_cast<uint8_t>((val >> 8) & 0xFFU);
}

static inline void writeU32LE(uint8_t* buf, uint32_t val) noexcept {
    buf[0] = static_cast<uint8_t>(val & 0xFFU);
    buf[1] = static_cast<uint8_t>((val >> 8) & 0xFFU);
    buf[2] = static_cast<uint8_t>((val >> 16) & 0xFFU);
    buf[3] = static_cast<uint8_t>((val >> 24) & 0xFFU);
}

static inline uint16_t readU16LE(const uint8_t* buf) noexcept {
    return static_cast<uint16_t>(buf[0]) | (static_cast<uint16_t>(buf[1]) << 8);
}

static inline uint32_t readU32LE(const uint8_t* buf) noexcept {
    return static_cast<uint32_t>(buf[0]) |
           (static_cast<uint32_t>(buf[1]) << 8) |
           (static_cast<uint32_t>(buf[2]) << 16) |
           (static_cast<uint32_t>(buf[3]) << 24);
}

bool encodeTacticalHudFrame(const TacticalHudFrame& frame, uint8_t outBuf[kTacticalHudFrameSize]) noexcept {
    if (!outBuf) return false;

    // Entry range checks
    if (frame.ver != kHudVersion) return false;
    if (static_cast<uint8_t>(frame.frameType) > 3U) return false;
    if (static_cast<uint8_t>(frame.ammoPolicy) > 2U) return false;
    if (static_cast<uint8_t>(frame.deathState) > 5U) return false;
    if (frame.oobDs > kMaxOobDs) return false;
    if (static_cast<uint8_t>(frame.opticsProfile) > 4U) return false;
    if (static_cast<uint8_t>(frame.brightnessTier) > 2U) return false;
    if (frame.textId > kMaxTextId) return false;
    if (frame.hpPct > 100U) return false;

    TacticalHudFrame f = frame;

    bool isDeadState = (f.deathState >= DeathOverlayState::kDying && f.deathState <= DeathOverlayState::kRespawnPaused);
    if (isDeadState || f.hpPct == 0 || (f.flags & hud_flags::kDead) != 0) {
        f.flags |= hud_flags::kDead;
        f.hpPct = 0;
        f.flags &= ~static_cast<uint8_t>(hud_flags::kOob);
        f.flags &= ~static_cast<uint8_t>(hud_flags::kLowHp);
        f.oobDs = 0;
        if (!isDeadState) {
            f.deathState = DeathOverlayState::kDeadOutsideSpawn;
        }
    } else {
        f.flags &= ~static_cast<uint8_t>(hud_flags::kDead);
        if (f.hpPct == 0) f.hpPct = 1;
    }

    if ((f.flags & hud_flags::kOob) == 0) {
        f.oobDs = 0;
    }

    if (f.ammoPolicy == SelfAmmoHudPolicy::kHideAll) {
        f.ammo = kAmmoHiddenSentinel;
        f.flags &= ~static_cast<uint8_t>(hud_flags::kLowAmmoWarn);
    } else if (f.ammoPolicy == SelfAmmoHudPolicy::kShowCount) {
        f.flags &= ~static_cast<uint8_t>(hud_flags::kLowAmmoWarn);
    }

    outBuf[0] = kHudMagic0;
    outBuf[1] = kHudMagic1;
    outBuf[2] = f.ver;
    outBuf[3] = static_cast<uint8_t>(f.frameType);
    writeU16LE(outBuf + 4, f.seq);
    outBuf[6] = f.hpPct;
    outBuf[7] = f.flags;
    outBuf[8] = static_cast<uint8_t>(f.ammoPolicy);
    writeU16LE(outBuf + 9, f.ammo);
    outBuf[11] = static_cast<uint8_t>(f.deathState);
    writeU16LE(outBuf + 12, f.respawnS);
    outBuf[14] = f.oobDs;
    outBuf[15] = static_cast<uint8_t>(f.opticsProfile);
    outBuf[16] = static_cast<uint8_t>(f.brightnessTier);
    outBuf[17] = f.textId;

    for (size_t i = 18; i <= 35; ++i) {
        outBuf[i] = 0x00;
    }

    uint32_t crc = computeCrc32Ieee(outBuf, 36);
    writeU32LE(outBuf + 36, crc);

    return true;
}

bool decodeTacticalHudFrame(const uint8_t inBuf[kTacticalHudFrameSize], TacticalHudFrame& outFrame) noexcept {
    if (!inBuf) return false;

    if (inBuf[0] != kHudMagic0 || inBuf[1] != kHudMagic1) {
        return false;
    }

    if (inBuf[2] != kHudVersion) {
        return false;
    }

    uint8_t frameTypeVal = inBuf[3];
    if (frameTypeVal > 3U) return false;

    uint16_t seq = readU16LE(inBuf + 4);
    uint8_t hpPct = inBuf[6];
    if (hpPct > 100U) return false;

    uint8_t flags = inBuf[7];

    uint8_t policyVal = inBuf[8];
    if (policyVal > 2U) return false;

    uint16_t ammo = readU16LE(inBuf + 9);

    uint8_t deathStateVal = inBuf[11];
    if (deathStateVal > 5U) return false;

    uint16_t respawnS = readU16LE(inBuf + 12);
    uint8_t oobDs = inBuf[14];
    if (oobDs > kMaxOobDs) return false;

    uint8_t opticsVal = inBuf[15];
    if (opticsVal > 4U) return false;

    uint8_t brightVal = inBuf[16];
    if (brightVal > 2U) return false;

    uint8_t textIdVal = inBuf[17];
    if (textIdVal > kMaxTextId) return false;

    for (size_t i = 18; i <= 35; ++i) {
        if (inBuf[i] != 0x00) {
            return false;
        }
    }

    uint32_t rxCrc = readU32LE(inBuf + 36);
    uint32_t calcCrc = computeCrc32Ieee(inBuf, 36);
    if (rxCrc != calcCrc) {
        return false;
    }

    bool isDeadFlag = (flags & hud_flags::kDead) != 0;
    bool isDeadHp = (hpPct == 0);
    bool isDeadState = (deathStateVal >= 1U && deathStateVal <= 4U);

    if (isDeadHp != isDeadFlag) return false;
    if (isDeadState != isDeadFlag) return false;

    if (isDeadFlag) {
        if ((flags & hud_flags::kOob) != 0) return false;
        if ((flags & hud_flags::kLowHp) != 0) return false;
        if (oobDs != 0) return false;
    }

    if ((flags & hud_flags::kOob) == 0) {
        if (oobDs != 0) return false;
    }

    SelfAmmoHudPolicy policy = static_cast<SelfAmmoHudPolicy>(policyVal);
    if (policy == SelfAmmoHudPolicy::kHideAll) {
        if (ammo != kAmmoHiddenSentinel) return false;
        if ((flags & hud_flags::kLowAmmoWarn) != 0) return false;
    }

    if (policy == SelfAmmoHudPolicy::kShowCount) {
        if ((flags & hud_flags::kLowAmmoWarn) != 0) return false;
    }

    outFrame.ver = inBuf[2];
    outFrame.frameType = static_cast<HudFrameType>(frameTypeVal);
    outFrame.seq = seq;
    outFrame.hpPct = hpPct;
    outFrame.flags = flags;
    outFrame.ammoPolicy = policy;
    outFrame.ammo = ammo;
    outFrame.deathState = static_cast<DeathOverlayState>(deathStateVal);
    outFrame.respawnS = respawnS;
    outFrame.oobDs = oobDs;
    outFrame.opticsProfile = static_cast<OpticsProfile>(opticsVal);
    outFrame.brightnessTier = static_cast<BrightnessTier>(brightVal);
    outFrame.textId = textIdVal;

    return true;
}

}  // namespace holoskirmish::protocol
