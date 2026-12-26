#include "protocol/gearlink_proto.hpp"
#include <cstdlib>

namespace holoskirmish::protocol {

uint16_t computeCrc16CcittFalse(const uint8_t* data, size_t len) noexcept {
    uint16_t crc = 0xFFFF;
    if (!data) return crc;
    for (size_t i = 0; i < len; ++i) {
        crc ^= (static_cast<uint16_t>(data[i]) << 8);
        for (uint8_t j = 0; j < 8; ++j) {
            if (crc & 0x8000U) {
                crc = static_cast<uint16_t>((crc << 1) ^ 0x1021U);
            } else {
                crc = static_cast<uint16_t>(crc << 1);
            }
        }
    }
    return crc;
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

size_t encodeGearLinkRaw(const GearLinkFrame& frame, uint8_t* outBuf, size_t outCap) noexcept {
    if (!outBuf) return 0;
    if (frame.ver != kGearLinkVersion) return 0;
    if ((frame.flags & gearlink_flags::kReservedMask) != 0) return 0;
    bool macMode = (frame.flags & gearlink_flags::kMacMode) != 0;
    if (!macMode && frame.mac32 != 0) return 0;
    if (frame.payloadLen > kGearLinkMaxPayloadSize) return 0;

    size_t totalSize = kGearLinkHeaderSize + frame.payloadLen + kGearLinkMacSize + kGearLinkCrcSize;
    if (outCap < totalSize) return 0;

    outBuf[0] = kGearLinkMagic;
    outBuf[1] = frame.ver;
    outBuf[2] = static_cast<uint8_t>(frame.msgType);
    outBuf[3] = frame.flags;
    writeU16LE(outBuf + 4, frame.seq);
    outBuf[6] = frame.payloadLen;
    outBuf[7] = 0x00; // rsv0

    for (size_t i = 0; i < frame.payloadLen; ++i) {
        outBuf[8 + i] = frame.payload[i];
    }

    size_t macOffset = 8 + frame.payloadLen;
    writeU32LE(outBuf + macOffset, frame.mac32);

    size_t crcOffset = macOffset + kGearLinkMacSize;
    uint16_t crc = computeCrc16CcittFalse(outBuf, crcOffset);
    writeU16LE(outBuf + crcOffset, crc);

    return totalSize;
}

bool decodeGearLinkRaw(const uint8_t* inBuf, size_t inLen, GearLinkFrame& outFrame) noexcept {
    if (!inBuf || inLen < kGearLinkOverhead || inLen > kGearLinkMaxRawSize) return false;
    if (inBuf[0] != kGearLinkMagic) return false;
    if (inBuf[1] != kGearLinkVersion) return false;

    uint8_t flags = inBuf[3];
    if ((flags & gearlink_flags::kReservedMask) != 0) return false;

    uint8_t payloadLen = inBuf[6];
    if (payloadLen > kGearLinkMaxPayloadSize) return false;

    size_t expectedLen = kGearLinkHeaderSize + payloadLen + kGearLinkMacSize + kGearLinkCrcSize;
    if (inLen != expectedLen) return false;

    uint8_t rsv0 = inBuf[7];
    if (rsv0 != 0x00) return false;

    uint32_t mac32 = readU32LE(inBuf + 8 + payloadLen);
    bool macMode = (flags & gearlink_flags::kMacMode) != 0;
    if (!macMode && mac32 != 0) return false;

    size_t crcOffset = 8 + payloadLen + kGearLinkMacSize;
    uint16_t rxCrc = readU16LE(inBuf + crcOffset);
    uint16_t calcCrc = computeCrc16CcittFalse(inBuf, crcOffset);
    if (rxCrc != calcCrc) return false;

    outFrame.ver = inBuf[1];
    outFrame.msgType = static_cast<GearLinkMsgType>(inBuf[2]);
    outFrame.flags = flags;
    outFrame.seq = readU16LE(inBuf + 4);
    outFrame.payloadLen = payloadLen;
    for (size_t i = 0; i < payloadLen; ++i) {
        outFrame.payload[i] = inBuf[8 + i];
    }
    outFrame.mac32 = mac32;

    return true;
}

size_t cobsEncode(const uint8_t* inBuf, size_t inLen, uint8_t* outBuf, size_t outCap) noexcept {
    if (!inBuf || !outBuf) return 0;
    size_t readIndex = 0;
    size_t writeIndex = 1;
    size_t codeIndex = 0;
    uint8_t code = 1;

    while (readIndex < inLen) {
        if (writeIndex >= outCap) return 0;
        if (inBuf[readIndex] == 0) {
            outBuf[codeIndex] = code;
            codeIndex = writeIndex++;
            code = 1;
            readIndex++;
        } else {
            outBuf[writeIndex++] = inBuf[readIndex++];
            code++;
            if (code == 0xFFU) {
                if (codeIndex >= outCap) return 0;
                outBuf[codeIndex] = code;
                codeIndex = writeIndex++;
                code = 1;
            }
        }
    }
    if (codeIndex >= outCap) return 0;
    outBuf[codeIndex] = code;
    return writeIndex;
}

size_t cobsDecode(const uint8_t* inBuf, size_t inLen, uint8_t* outBuf, size_t outCap) noexcept {
    if (!inBuf || !outBuf || inLen == 0) return 0;
    size_t readIndex = 0;
    size_t writeIndex = 0;

    while (readIndex < inLen) {
        uint8_t code = inBuf[readIndex++];
        if (code == 0) return 0;
        size_t copyBytes = static_cast<size_t>(code) - 1;
        if (readIndex + copyBytes > inLen) return 0;
        if (writeIndex + copyBytes > outCap) return 0;

        for (size_t i = 0; i < copyBytes; ++i) {
            outBuf[writeIndex++] = inBuf[readIndex++];
        }

        if (code < 0xFFU && readIndex < inLen) {
            if (writeIndex >= outCap) return 0;
            outBuf[writeIndex++] = 0;
        }
    }
    return writeIndex;
}

// Payload pack/unpack implementations (using strict len == k...Size check)
size_t packEvtHit(const EvtHitPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kEvtHitPayloadSize) return 0;
    writeU16LE(out + 0, p.eventSeq);
    writeU32LE(out + 2, p.uptimeMs);
    out[6] = p.matchSalt;
    out[7] = p.srcId;
    out[8] = p.teamId;
    out[9] = p.damageCode;
    out[10] = p.rollingSeq;
    out[11] = p.zoneMask;
    out[12] = p.localHpAfter;
    return kEvtHitPayloadSize;
}

bool unpackEvtHit(const uint8_t* in, size_t len, EvtHitPayload& out) noexcept {
    if (!in || len != kEvtHitPayloadSize) return false;
    out.eventSeq = readU16LE(in + 0);
    out.uptimeMs = readU32LE(in + 2);
    out.matchSalt = in[6];
    out.srcId = in[7];
    out.teamId = in[8];
    out.damageCode = in[9];
    out.rollingSeq = in[10];
    out.zoneMask = in[11];
    out.localHpAfter = in[12];
    return true;
}

size_t packEvtElim(const EvtElimPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kEvtElimPayloadSize) return 0;
    writeU16LE(out + 0, p.eventSeq);
    writeU32LE(out + 2, p.uptimeMs);
    out[6] = p.killerSrcId;
    out[7] = p.killerTeamId;
    out[8] = p.zoneMask;
    writeU16LE(out + 9, p.lockLatencyUs);
    return kEvtElimPayloadSize;
}

bool unpackEvtElim(const uint8_t* in, size_t len, EvtElimPayload& out) noexcept {
    if (!in || len != kEvtElimPayloadSize) return false;
    out.eventSeq = readU16LE(in + 0);
    out.uptimeMs = readU32LE(in + 2);
    out.killerSrcId = in[6];
    out.killerTeamId = in[7];
    out.zoneMask = in[8];
    out.lockLatencyUs = readU16LE(in + 9);
    return true;
}

size_t packEvtHeartbeat(const EvtHeartbeatPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kEvtHeartbeatPayloadSize) return 0;
    writeU32LE(out + 0, p.uptimeMs);
    out[4] = p.hubState;
    out[5] = p.localHp;
    out[6] = p.maxHp;
    writeU16LE(out + 7, p.vestBattMv);
    writeU16LE(out + 9, p.gunBattMv);
    out[11] = p.onlineMask;
    out[12] = p.tamperMask;
    out[13] = static_cast<uint8_t>(p.ammoPolicy);
    
    uint16_t ammoVal = p.selfAmmo;
    if (p.ammoPolicy == SelfAmmoHudPolicy::kHideAll) {
        ammoVal = kAmmoHiddenSentinel;
    }
    writeU16LE(out + 14, ammoVal);
    out[16] = p.magFlags;
    return kEvtHeartbeatPayloadSize;
}

bool unpackEvtHeartbeat(const uint8_t* in, size_t len, EvtHeartbeatPayload& out) noexcept {
    if (!in || len != kEvtHeartbeatPayloadSize) return false;
    if (in[13] > 2U) return false; // ammoPolicy <= 2
    out.uptimeMs = readU32LE(in + 0);
    out.hubState = in[4];
    out.localHp = in[5];
    out.maxHp = in[6];
    out.vestBattMv = readU16LE(in + 7);
    out.gunBattMv = readU16LE(in + 9);
    out.onlineMask = in[11];
    out.tamperMask = in[12];
    out.ammoPolicy = static_cast<SelfAmmoHudPolicy>(in[13]);
    out.selfAmmo = readU16LE(in + 14);
    out.magFlags = in[16];
    return true;
}

size_t packEvtRespawnLocal(const EvtRespawnLocalPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kEvtRespawnLocalPayloadSize) return 0;
    writeU16LE(out + 0, p.eventSeq);
    writeU32LE(out + 2, p.uptimeMs);
    writeU16LE(out + 6, p.beaconId);
    out[8] = p.teamId;
    out[9] = static_cast<uint8_t>(p.bleRssi);
    out[10] = p.irVerified;
    out[11] = p.respawnReason;
    return kEvtRespawnLocalPayloadSize;
}

bool unpackEvtRespawnLocal(const uint8_t* in, size_t len, EvtRespawnLocalPayload& out) noexcept {
    if (!in || len != kEvtRespawnLocalPayloadSize) return false;
    out.eventSeq = readU16LE(in + 0);
    out.uptimeMs = readU32LE(in + 2);
    out.beaconId = readU16LE(in + 6);
    out.teamId = in[8];
    out.bleRssi = static_cast<int8_t>(in[9]);
    out.irVerified = in[10];
    out.respawnReason = in[11];
    return true;
}

size_t packEvtShotFired(const EvtShotFiredPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kEvtShotFiredPayloadSize) return 0;
    writeU16LE(out + 0, p.eventSeq);
    writeU32LE(out + 2, p.uptimeMs);
    out[6] = p.shotsDelta;
    writeU16LE(out + 7, p.selfAmmo);
    out[9] = p.magFlags;
    out[10] = p.cancelledSpawnProtect;
    return kEvtShotFiredPayloadSize;
}

bool unpackEvtShotFired(const uint8_t* in, size_t len, EvtShotFiredPayload& out) noexcept {
    if (!in || len != kEvtShotFiredPayloadSize) return false;
    out.eventSeq = readU16LE(in + 0);
    out.uptimeMs = readU32LE(in + 2);
    out.shotsDelta = in[6];
    out.selfAmmo = readU16LE(in + 7);
    out.magFlags = in[9];
    out.cancelledSpawnProtect = in[10];
    return true;
}

size_t packEvtTamperOrTest(const EvtTamperOrTestPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kEvtTamperOrTestPayloadSize) return 0;
    writeU16LE(out + 0, p.eventSeq);
    writeU32LE(out + 2, p.uptimeMs);
    out[6] = p.kind;
    out[7] = p.tamperMask;
    out[8] = p.testResult;
    out[9] = p.rxCount;
    return kEvtTamperOrTestPayloadSize;
}

bool unpackEvtTamperOrTest(const uint8_t* in, size_t len, EvtTamperOrTestPayload& out) noexcept {
    if (!in || len != kEvtTamperOrTestPayloadSize) return false;
    out.eventSeq = readU16LE(in + 0);
    out.uptimeMs = readU32LE(in + 2);
    out.kind = in[6];
    out.tamperMask = in[7];
    out.testResult = in[8];
    out.rxCount = in[9];
    return true;
}

size_t packEvtBindGear(const EvtBindGearPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kEvtBindGearPayloadSize) return 0;
    writeU32LE(out + 0, p.uptimeMs);
    for (size_t i = 0; i < 6; ++i) out[4 + i] = p.blasterMac[i];
    for (size_t i = 0; i < 6; ++i) out[10 + i] = p.hitRigMac[i];
    for (size_t i = 0; i < 6; ++i) out[16 + i] = p.helmetMac[i];
    out[22] = p.hwTier;
    return kEvtBindGearPayloadSize;
}

bool unpackEvtBindGear(const uint8_t* in, size_t len, EvtBindGearPayload& out) noexcept {
    if (!in || len != kEvtBindGearPayloadSize) return false;
    out.uptimeMs = readU32LE(in + 0);
    for (size_t i = 0; i < 6; ++i) out.blasterMac[i] = in[4 + i];
    for (size_t i = 0; i < 6; ++i) out.hitRigMac[i] = in[10 + i];
    for (size_t i = 0; i < 6; ++i) out.helmetMac[i] = in[16 + i];
    out.hwTier = in[22];
    return true;
}

size_t packCmdMatchCfg(const CmdMatchCfgPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kCmdMatchCfgPayloadSize) return 0;
    out[0] = p.matchSalt;
    out[1] = p.playerId;
    out[2] = p.teamId;
    out[3] = static_cast<uint8_t>(p.irPowerTier);
    out[4] = static_cast<uint8_t>(p.ammoPolicy);
    out[5] = p.reloadMode;
    out[6] = static_cast<uint8_t>(p.respawnPolicy);
    writeU16LE(out + 7, p.respawnCountdownS);
    out[9] = p.spawnProtectS;
    writeU16LE(out + 10, p.magCapacity);
    out[12] = p.maxHp;
    out[13] = static_cast<uint8_t>(p.browLuxMode);
    uint64_t epoch = p.hostEpochMs;
    for (size_t i = 0; i < 8; ++i) {
        out[14 + i] = static_cast<uint8_t>((epoch >> (8 * i)) & 0xFFU);
    }
    return kCmdMatchCfgPayloadSize;
}

bool unpackCmdMatchCfg(const uint8_t* in, size_t len, CmdMatchCfgPayload& out) noexcept {
    if (!in || len != kCmdMatchCfgPayloadSize) return false;
    if (in[3] > 2U) return false; // irPowerTier <= 2
    if (in[4] > 2U) return false; // ammoPolicy <= 2
    if (in[6] > 1U) return false; // respawnPolicy <= 1
    if (in[13] > 2U) return false; // browLuxMode <= 2

    out.matchSalt = in[0];
    out.playerId = in[1];
    out.teamId = in[2];
    out.irPowerTier = static_cast<IrPowerTier>(in[3]);
    out.ammoPolicy = static_cast<SelfAmmoHudPolicy>(in[4]);
    out.reloadMode = in[5];
    out.respawnPolicy = static_cast<RespawnPolicy>(in[6]);
    out.respawnCountdownS = readU16LE(in + 7);
    out.spawnProtectS = in[9];
    out.magCapacity = readU16LE(in + 10);
    out.maxHp = in[12];
    out.browLuxMode = static_cast<BrightnessTier>(in[13]);
    uint64_t epoch = 0;
    for (size_t i = 0; i < 8; ++i) {
        epoch |= (static_cast<uint64_t>(in[14 + i]) << (8 * i));
    }
    out.hostEpochMs = epoch;
    return true;
}

size_t packCmdStateCtrl(const CmdStateCtrlPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kCmdStateCtrlPayloadSize) return 0;
    out[0] = p.lockMask;
    out[1] = p.hpSync;
    out[2] = static_cast<uint8_t>(p.redHaloCmd);
    out[3] = p.respawnTrigger;
    return kCmdStateCtrlPayloadSize;
}

bool unpackCmdStateCtrl(const uint8_t* in, size_t len, CmdStateCtrlPayload& out) noexcept {
    if (!in || len != kCmdStateCtrlPayloadSize) return false;
    if (in[2] > 2U) return false; // redHaloCmd <= 2
    out.lockMask = in[0];
    out.hpSync = in[1];
    out.redHaloCmd = static_cast<RedHaloMode>(in[2]);
    out.respawnTrigger = in[3];
    return true;
}

size_t packCmdBindSync(const CmdBindSyncPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kCmdBindSyncPayloadSize) return 0;
    out[0] = p.combatantId;
    for (size_t i = 0; i < 6; ++i) out[1 + i] = p.blasterMac[i];
    for (size_t i = 0; i < 6; ++i) out[7 + i] = p.helmetMac[i];
    out[13] = p.lockForMatch;
    return kCmdBindSyncPayloadSize;
}

bool unpackCmdBindSync(const uint8_t* in, size_t len, CmdBindSyncPayload& out) noexcept {
    if (!in || len != kCmdBindSyncPayloadSize) return false;
    out.combatantId = in[0];
    for (size_t i = 0; i < 6; ++i) out.blasterMac[i] = in[1 + i];
    for (size_t i = 0; i < 6; ++i) out.helmetMac[i] = in[7 + i];
    out.lockForMatch = in[13];
    return true;
}

size_t packAck(const AckPayload& p, uint8_t* out, size_t cap) noexcept {
    if (!out || cap < kAckPayloadSize) return 0;
    writeU16LE(out + 0, p.ackSeq);
    writeU16LE(out + 2, p.ackEventSeq);
    out[4] = p.status;
    return kAckPayloadSize;
}

bool unpackAck(const uint8_t* in, size_t len, AckPayload& out) noexcept {
    if (!in || len != kAckPayloadSize) return false;
    out.ackSeq = readU16LE(in + 0);
    out.ackEventSeq = readU16LE(in + 2);
    out.status = in[4];
    return true;
}

}  // namespace holoskirmish::protocol
