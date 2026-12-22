#pragma once

#include <cstddef>
#include <cstdint>

#include "protocol/tactical_hud_40b.hpp"

namespace holoskirmish::protocol {

// GearLink Binary Protocol (<= 64 bytes raw frame; BLE GATT raw / USB-CDC COBS + 0x00)
// Unified Envelope (aligned with #66/#67):
//   B0       : magic (0xA5)
//   B1       : ver (0x01)
//   B2       : msgType (u8; Uplink 0x01..0x08, Downlink 0x81..0x85)
//   B3       : flags (b0 = macMode [0 in MVP-0, 1 in Tier-1]; b1..b7 MUST be 0)
//   B4..B5   : seq (u16 LE, transport frame sequence)
//   B6       : payloadLen (u8, 0..50)
//   B7       : rsv0 (MUST be 0x00; non-zero drops frame!)
//   B8..     : payload (payloadLen bytes, little-endian)
//   +4B      : mac32 (u32 LE; MUST be 0x00000000 when macMode==0)
//   +2B      : crc16 (u16 LE, CRC-16/CCITT-FALSE poly 0x1021 init 0xFFFF over B0..end_of_mac32)

inline constexpr uint8_t kGearLinkMagic = 0xA5;
inline constexpr uint8_t kGearLinkVersion = 0x01;
inline constexpr size_t kGearLinkHeaderSize = 8;
inline constexpr size_t kGearLinkMacSize = 4;
inline constexpr size_t kGearLinkCrcSize = 2;
inline constexpr size_t kGearLinkOverhead = kGearLinkHeaderSize + kGearLinkMacSize + kGearLinkCrcSize;  // 14
inline constexpr size_t kGearLinkMaxRawSize = 64;
inline constexpr size_t kGearLinkMaxPayloadSize = kGearLinkMaxRawSize - kGearLinkOverhead;  // 50
inline constexpr size_t kGearLinkMaxCobsSize = kGearLinkMaxRawSize + 2;  // COBS worst-case + 0x00 delimiter

namespace gearlink_flags {
inline constexpr uint8_t kMacMode = 1U << 0;
inline constexpr uint8_t kReservedMask = 0xFEU;  // b1..b7 MUST be 0
}  // namespace gearlink_flags

enum class GearLinkMsgType : uint8_t {
    // Uplink (HitRig/Blaster -> Phone)
    kEvtHit = 0x01,
    kEvtElimination = 0x02,
    kEvtHeartbeat = 0x03,
    kEvtRespawnLocal = 0x04,
    kEvtShotFired = 0x05,
    kEvtTamperOrTest = 0x06,
    kEvtAck = 0x07,
    kEvtBindGear = 0x08,

    // Downlink (Phone -> HitRig/Blaster)
    kCmdMatchCfg = 0x81,
    kCmdStateCtrl = 0x82,
    kCmdBindSync = 0x83,
    kCmdAck = 0x84,
    kCmdSelfTest = 0x85,
};

enum class IrPowerTier : uint8_t {
    kIndoor18mA = 0,
    kCorridor80mA = 1,
    kOutdoor800mA = 2,
};

enum class RespawnPolicy : uint8_t {
    kMvp0AutoTimer = 0,
    kSpawnZone = 1,
};

enum class RedHaloMode : uint8_t {
    kOff = 0,
    kSolid = 1,
    kBreath08Hz = 2,
};

struct GearLinkFrame {
    uint8_t ver = kGearLinkVersion;
    GearLinkMsgType msgType = GearLinkMsgType::kEvtHeartbeat;
    uint8_t flags = 0;  // b0=macMode
    uint16_t seq = 0;
    uint8_t payloadLen = 0;
    uint8_t payload[kGearLinkMaxPayloadSize] = {};
    uint32_t mac32 = 0;  // Explicit named MAC field; 0 in MVP-0 (macMode==0)
};

// Typed payloads (fixed LE wire layouts)
struct EvtHitPayload {
    uint16_t eventSeq = 0;
    uint32_t uptimeMs = 0;
    uint8_t matchSalt = 0;
    uint8_t srcId = 0;
    uint8_t teamId = 0;
    uint8_t damageCode = 0;
    uint8_t rollingSeq = 0;
    uint8_t zoneMask = 0;
    uint8_t localHpAfter = 0;
};
inline constexpr size_t kEvtHitPayloadSize = 13;

struct EvtElimPayload {
    uint16_t eventSeq = 0;
    uint32_t uptimeMs = 0;
    uint8_t killerSrcId = 0;
    uint8_t killerTeamId = 0;
    uint8_t zoneMask = 0;
    uint16_t lockLatencyUs = 0;
};
inline constexpr size_t kEvtElimPayloadSize = 11;

struct EvtHeartbeatPayload {
    uint32_t uptimeMs = 0;
    uint8_t hubState = 0;   // 0=ALIVE, 1=DEAD, 2=OOB_LOCK, 3=TAMPER_LOCK, 4=SPAWN_PROTECT
    uint8_t localHp = 100;
    uint8_t maxHp = 100;
    uint16_t vestBattMv = 5000;
    uint16_t gunBattMv = 5000;
    uint8_t onlineMask = 0x01;
    uint8_t tamperMask = 0x00;
    SelfAmmoHudPolicy ammoPolicy = SelfAmmoHudPolicy::kHideAll;
    uint16_t selfAmmo = kAmmoHiddenSentinel;  // ONLY HIDE_ALL forces 0xFFFF!
    uint8_t magFlags = 0;                     // b0=magIn, b1=boltReady
};
inline constexpr size_t kEvtHeartbeatPayloadSize = 17;

struct EvtRespawnLocalPayload {
    uint16_t eventSeq = 0;
    uint32_t uptimeMs = 0;
    uint16_t beaconId = 0;
    uint8_t teamId = 0;
    int8_t bleRssi = 0;
    uint8_t irVerified = 0;
    uint8_t respawnReason = 0;  // 0=AUTO_TIMER, 1=BEACON_DUAL, 2=HOST_GRANT
};
inline constexpr size_t kEvtRespawnLocalPayloadSize = 12;

struct EvtShotFiredPayload {
    uint16_t eventSeq = 0;
    uint32_t uptimeMs = 0;
    uint8_t shotsDelta = 1;
    uint16_t selfAmmo = kAmmoHiddenSentinel;  // ONLY HIDE_ALL forces 0xFFFF!
    uint8_t magFlags = 0;
    uint8_t cancelledSpawnProtect = 0;
};
inline constexpr size_t kEvtShotFiredPayloadSize = 11;

struct EvtTamperOrTestPayload {
    uint16_t eventSeq = 0;
    uint32_t uptimeMs = 0;
    uint8_t kind = 0;        // 0=TAMPER, 1=WHITE_WALL_TEST
    uint8_t tamperMask = 0;
    uint8_t testResult = 0;  // 0=PASS, 1=FAIL_REFLECTION, 2=NO_HIT
    uint8_t rxCount = 0;
};
inline constexpr size_t kEvtTamperOrTestPayloadSize = 10;

struct EvtBindGearPayload {
    uint32_t uptimeMs = 0;
    uint8_t blasterMac[6] = {};
    uint8_t hitRigMac[6] = {};
    uint8_t helmetMac[6] = {};
    uint8_t hwTier = 0;  // 0=MVP0_SINGLE_BOARD, 1=TIER1_SPLIT
};
inline constexpr size_t kEvtBindGearPayloadSize = 23;

struct CmdMatchCfgPayload {
    uint8_t matchSalt = 0;
    uint8_t playerId = 1;
    uint8_t teamId = 1;
    IrPowerTier irPowerTier = IrPowerTier::kIndoor18mA;
    SelfAmmoHudPolicy ammoPolicy = SelfAmmoHudPolicy::kHideAll;
    uint8_t reloadMode = 0;  // 0=AUTO_ON_MAG/BTN, 1=BOLT_CATCH
    RespawnPolicy respawnPolicy = RespawnPolicy::kMvp0AutoTimer;
    uint16_t respawnCountdownS = 10;
    uint8_t spawnProtectS = 3;
    uint16_t magCapacity = 30;
    uint8_t maxHp = 100;
    BrightnessTier browLuxMode = BrightnessTier::kIndoor;
    uint64_t hostEpochMs = 0;
};
inline constexpr size_t kCmdMatchCfgPayloadSize = 22;

struct CmdStateCtrlPayload {
    uint8_t lockMask = 0;      // b0=WAIT, b1=DEAD, b2=OOB, b3=TAMPER, b4=REF
    uint8_t hpSync = 0xFF;     // 0xFF = do not override local HP
    RedHaloMode redHaloCmd = RedHaloMode::kOff;
    uint8_t respawnTrigger = 0;  // 0=NONE, 1=START, 2=PAUSE, 3=GRANT_NOW
};
inline constexpr size_t kCmdStateCtrlPayloadSize = 4;

struct CmdBindSyncPayload {
    uint8_t combatantId = 0;
    uint8_t blasterMac[6] = {};
    uint8_t helmetMac[6] = {};
    uint8_t lockForMatch = 0;
};
inline constexpr size_t kCmdBindSyncPayloadSize = 14;

struct AckPayload {
    uint16_t ackSeq = 0;
    uint16_t ackEventSeq = 0;
    uint8_t status = 0;
};
inline constexpr size_t kAckPayloadSize = 5;

// CRC-16/CCITT-FALSE (poly 0x1021, init 0xFFFF, no reflect, xorout 0x0000)
uint16_t computeCrc16CcittFalse(const uint8_t* data, size_t len) noexcept;

// Encode raw GearLinkFrame (<= 64 bytes). Returns encoded length or 0 on error.
size_t encodeGearLinkRaw(const GearLinkFrame& frame, uint8_t* outBuf, size_t outCap) noexcept;

// Strict decode raw GearLinkFrame. Rejects magic/ver mismatch, non-zero reserved flags/rsv0,
// non-zero mac32 when macMode==0, length mismatch, or CRC16 mismatch.
bool decodeGearLinkRaw(const uint8_t* inBuf, size_t inLen, GearLinkFrame& outFrame) noexcept;

// COBS encoding / decoding (without trailing 0x00 delimiter; caller appends/strips 0x00).
size_t cobsEncode(const uint8_t* inBuf, size_t inLen, uint8_t* outBuf, size_t outCap) noexcept;
size_t cobsDecode(const uint8_t* inBuf, size_t inLen, uint8_t* outBuf, size_t outCap) noexcept;

// Payload serializers / deserializers (zero heap, fixed little-endian offsets)
size_t packEvtHit(const EvtHitPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackEvtHit(const uint8_t* in, size_t len, EvtHitPayload& out) noexcept;

size_t packEvtElim(const EvtElimPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackEvtElim(const uint8_t* in, size_t len, EvtElimPayload& out) noexcept;

size_t packEvtHeartbeat(const EvtHeartbeatPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackEvtHeartbeat(const uint8_t* in, size_t len, EvtHeartbeatPayload& out) noexcept;

size_t packEvtRespawnLocal(const EvtRespawnLocalPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackEvtRespawnLocal(const uint8_t* in, size_t len, EvtRespawnLocalPayload& out) noexcept;

size_t packEvtShotFired(const EvtShotFiredPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackEvtShotFired(const uint8_t* in, size_t len, EvtShotFiredPayload& out) noexcept;

size_t packEvtTamperOrTest(const EvtTamperOrTestPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackEvtTamperOrTest(const uint8_t* in, size_t len, EvtTamperOrTestPayload& out) noexcept;

size_t packEvtBindGear(const EvtBindGearPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackEvtBindGear(const uint8_t* in, size_t len, EvtBindGearPayload& out) noexcept;

size_t packCmdMatchCfg(const CmdMatchCfgPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackCmdMatchCfg(const uint8_t* in, size_t len, CmdMatchCfgPayload& out) noexcept;

size_t packCmdStateCtrl(const CmdStateCtrlPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackCmdStateCtrl(const uint8_t* in, size_t len, CmdStateCtrlPayload& out) noexcept;

size_t packCmdBindSync(const CmdBindSyncPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackCmdBindSync(const uint8_t* in, size_t len, CmdBindSyncPayload& out) noexcept;

size_t packAck(const AckPayload& p, uint8_t* out, size_t cap) noexcept;
bool unpackAck(const uint8_t* in, size_t len, AckPayload& out) noexcept;

}  // namespace holoskirmish::protocol
