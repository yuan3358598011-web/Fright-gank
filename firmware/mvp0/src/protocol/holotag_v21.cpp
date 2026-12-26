#include "protocol/holotag_v21.hpp"
#include <cstdlib>

namespace holoskirmish::protocol {

uint8_t computeCrc8Maxim(const uint8_t* data, size_t len) noexcept {
    uint8_t crc = 0x00;
    if (!data) return crc;
    for (size_t i = 0; i < len; ++i) {
        crc ^= data[i];
        for (uint8_t j = 0; j < 8; ++j) {
            if (crc & 0x01) {
                crc = (crc >> 1) ^ 0x8C;
            } else {
                crc >>= 1;
            }
        }
    }
    return crc;
}

uint32_t encodeHoloTagWord(const HoloTagFrame& frame, uint8_t* outCrc8) noexcept {
    // 28-bit MSB layout:
    // [27:26] packetType (2 bits)
    // [25:22] matchSalt (4 bits)
    // [21:17] srcId (5 bits)
    // [16:14] teamId (3 bits)
    // [13:11] damageCode (3 bits)
    // [10:8]  rollingSeq (3 bits)
    // [7:0]   crc8 (8 bits)

    uint32_t word = 0;
    word |= (static_cast<uint32_t>(frame.packetType) & 0x03U) << 26;
    word |= (static_cast<uint32_t>(frame.matchSalt) & 0x0FU) << 22;
    word |= (static_cast<uint32_t>(frame.srcId) & 0x1FU) << 17;
    word |= (static_cast<uint32_t>(frame.teamId) & 0x07U) << 14;
    word |= (static_cast<uint32_t>(frame.damageCode) & 0x07U) << 11;
    word |= (static_cast<uint32_t>(frame.rollingSeq) & 0x07U) << 8;

    // Compute CRC-8/MAXIM over 3-byte MSB-aligned 20-bit header:
    // buf[0] = bits 27..20
    // buf[1] = bits 19..12
    // buf[2] = (bits 11..8) << 4
    uint8_t headerBytes[3];
    headerBytes[0] = static_cast<uint8_t>((word >> 20) & 0xFFU);
    headerBytes[1] = static_cast<uint8_t>((word >> 12) & 0xFFU);
    headerBytes[2] = static_cast<uint8_t>((word >> 4) & 0xF0U);

    uint8_t crc = computeCrc8Maxim(headerBytes, 3);
    if (outCrc8) {
        *outCrc8 = crc;
    }

    word |= (static_cast<uint32_t>(crc) & 0xFFU);
    return word & 0x0FFFFFFFUL;
}

bool decodeHoloTagWord(uint32_t rawWord, HoloTagFrame& outFrame) noexcept {
    // Reject upper 4 bits != 0
    if ((rawWord & 0xF0000000U) != 0) {
        return false;
    }

    uint8_t pTypeVal = static_cast<uint8_t>((rawWord >> 26) & 0x03U);
    if (pTypeVal == static_cast<uint8_t>(IrPacketType::kReserved)) {
        return false;
    }

    uint8_t matchSalt = static_cast<uint8_t>((rawWord >> 22) & 0x0FU);
    uint8_t srcId = static_cast<uint8_t>((rawWord >> 17) & 0x1FU);
    uint8_t teamId = static_cast<uint8_t>((rawWord >> 14) & 0x07U);
    uint8_t damageCode = static_cast<uint8_t>((rawWord >> 11) & 0x07U);
    uint8_t rollingSeq = static_cast<uint8_t>((rawWord >> 8) & 0x07U);
    uint8_t rxCrc = static_cast<uint8_t>(rawWord & 0xFFU);

    // Verify CRC
    uint8_t headerBytes[3];
    headerBytes[0] = static_cast<uint8_t>((rawWord >> 20) & 0xFFU);
    headerBytes[1] = static_cast<uint8_t>((rawWord >> 12) & 0xFFU);
    headerBytes[2] = static_cast<uint8_t>((rawWord >> 4) & 0xF0U);

    uint8_t calcCrc = computeCrc8Maxim(headerBytes, 3);
    if (calcCrc != rxCrc) {
        return false;
    }

    outFrame.packetType = static_cast<IrPacketType>(pTypeVal);
    outFrame.matchSalt = matchSalt;
    outFrame.srcId = srcId;
    outFrame.teamId = teamId;
    outFrame.damageCode = damageCode;
    outFrame.rollingSeq = rollingSeq;
    outFrame.crc8 = rxCrc;

    return true;
}

size_t encodeHoloTagPulses(const HoloTagFrame& frame, IrPulsePair* outPairs, size_t capacity) noexcept {
    if (!outPairs || capacity < kMaxIrEdges) {
        return 0;
    }

    uint8_t crc = 0;
    uint32_t word = encodeHoloTagWord(frame, &crc);

    outPairs[0].markUs = kHeaderMarkUs;
    outPairs[0].spaceUs = kGapSpaceUs;

    for (size_t i = 0; i < kFrameBits; ++i) {
        uint8_t bitVal = static_cast<uint8_t>((word >> (kFrameBits - 1 - i)) & 0x01U);
        outPairs[1 + i].markUs = (bitVal != 0) ? kBit1MarkUs : kBit0MarkUs;
        outPairs[1 + i].spaceUs = kGapSpaceUs;
    }

    return kMaxIrEdges;
}

static bool checkTolerance(uint16_t actual, uint16_t expected, uint16_t tol) noexcept {
    int32_t diff = static_cast<int32_t>(actual) - static_cast<int32_t>(expected);
    if (diff < 0) diff = -diff;
    return diff <= static_cast<int32_t>(tol);
}

bool decodeHoloTagPulses(const IrPulsePair* pairs, size_t count, HoloTagFrame& outFrame) noexcept {
    if (!pairs || count != kMaxIrEdges) {
        return false;
    }

    if (!checkTolerance(pairs[0].markUs, kHeaderMarkUs, kPulseToleranceUs) ||
        !checkTolerance(pairs[0].spaceUs, kGapSpaceUs, kPulseToleranceUs)) {
        return false;
    }

    uint32_t rawWord = 0;
    for (size_t i = 0; i < kFrameBits; ++i) {
        const auto& p = pairs[1 + i];
        if (!checkTolerance(p.spaceUs, kGapSpaceUs, kPulseToleranceUs)) {
            return false;
        }

        uint8_t bitVal = 0;
        bool match0 = checkTolerance(p.markUs, kBit0MarkUs, kPulseToleranceUs);
        bool match1 = checkTolerance(p.markUs, kBit1MarkUs, kPulseToleranceUs);

        if (match0 && !match1) {
            bitVal = 0;
        } else if (match1 && !match0) {
            bitVal = 1;
        } else {
            return false;
        }

        rawWord = (rawWord << 1) | bitVal;
    }

    return decodeHoloTagWord(rawWord, outFrame);
}

}  // namespace holoskirmish::protocol
