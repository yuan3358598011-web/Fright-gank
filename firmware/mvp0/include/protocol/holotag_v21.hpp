#pragma once

#include <cstddef>
#include <cstdint>

namespace holoskirmish::protocol {

// HoloTag-v2.1 Fast-56kHz 28-bit IR physical protocol constants
inline constexpr uint32_t kCarrierFreqHz = 56000;
inline constexpr uint8_t kCarrierDutyPercent = 33;

// Pulse durations in microseconds (matched to Vishay TSOP75256W / TSOP4856 AGC2 <=70 cycles)
inline constexpr uint16_t kHeaderMarkUs = 1200;  // ~67 carrier cycles
inline constexpr uint16_t kGapSpaceUs = 350;     // ~20 carrier cycles
inline constexpr uint16_t kBit0MarkUs = 350;     // ~20 carrier cycles
inline constexpr uint16_t kBit1MarkUs = 700;     // ~39 carrier cycles
inline constexpr uint16_t kPulseToleranceUs = 140;

inline constexpr uint8_t kFrameBits = 28;
inline constexpr size_t kMaxIrEdges = 1 + kFrameBits;  // 1 header pair + 28 bit pairs = 29 mark/space pairs
inline constexpr uint32_t kTxBlankingMs = 32;          // MVP-0 single-board half-duplex RX blanking

enum class IrPacketType : uint8_t {
    kFire = 0,
    kRespawnIr = 1,
    kSelfTest = 2,
    kReserved = 3,
};

struct HoloTagFrame {
    IrPacketType packetType = IrPacketType::kFire;  // 2 bits [27:26]
    uint8_t matchSalt = 0;                          // 4 bits [25:22]
    uint8_t srcId = 0;                              // 5 bits [21:17]
    uint8_t teamId = 0;                             // 3 bits [16:14]
    uint8_t damageCode = 0;                         // 3 bits [13:11]
    uint8_t rollingSeq = 0;                         // 3 bits [10:8]
    uint8_t crc8 = 0;                               // 8 bits [7:0] CRC-8/MAXIM (poly 0x31 / reflected 0x8C)
};

struct IrPulsePair {
    uint16_t markUs = 0;
    uint16_t spaceUs = 0;
};

// Damage lookup table mapped from 3-bit DamageCode (0..7)
inline constexpr uint8_t kDamageTable[8] = {10, 15, 20, 25, 34, 50, 75, 100};

// CRC-8/MAXIM (Dallas/1-Wire, reflected poly 0x8C / normal 0x31, init 0x00, xorout 0x00)
// Computed over the 3-byte MSB-aligned 20-bit header payload:
//   buf[0] = (bits27..20)
//   buf[1] = (bits19..12)
//   buf[2] = (bits11..8) << 4
uint8_t computeCrc8Maxim(const uint8_t* data, size_t len) noexcept;

// Pack fields into lower 28 bits of uint32_t (MSB-first order) and compute CRC-8/MAXIM.
// Returns 28-bit raw word (upper 4 bits are 0).
uint32_t encodeHoloTagWord(const HoloTagFrame& frame, uint8_t* outCrc8 = nullptr) noexcept;

// Unpack lower 28 bits of rawWord and verify CRC-8/MAXIM.
// Rejects upper 4 bits != 0, packetType == kReserved, or CRC mismatch.
bool decodeHoloTagWord(uint32_t rawWord, HoloTagFrame& outFrame) noexcept;

// Encode a HoloTagFrame into 29 mark/space pulse pairs (header + 28 bits MSB-first).
// outPairs must have capacity >= kMaxIrEdges (29). Returns count written (29) or 0 on error.
size_t encodeHoloTagPulses(const HoloTagFrame& frame, IrPulsePair* outPairs, size_t capacity) noexcept;

// Decode 29 mark/space pulse pairs into HoloTagFrame with tolerance check and CRC-8 validation.
bool decodeHoloTagPulses(const IrPulsePair* pairs, size_t count, HoloTagFrame& outFrame) noexcept;

// Lookup HP damage from 3-bit damageCode (0..7).
inline constexpr uint8_t damageFromCode(uint8_t damageCode) noexcept {
    return kDamageTable[damageCode & 0x07U];
}

}  // namespace holoskirmish::protocol
