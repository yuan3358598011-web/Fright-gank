#include <iostream>
#include <cassert>
#include <cstring>
#include <fstream>
#include <sstream>
#include <vector>

#include "protocol/holotag_v21.hpp"
#include "protocol/gearlink_proto.hpp"
#include "protocol/tactical_hud_40b.hpp"
#include "blaster/blaster_controller.hpp"
#include "hitrig/hitrig_controller.hpp"
#include "mock_hal.hpp"

using namespace holoskirmish;

static std::string bytesToHexLower(const uint8_t* data, size_t len) {
    static const char hexChars[] = "0123456789abcdef";
    std::string s;
    s.reserve(len * 2);
    for (size_t i = 0; i < len; ++i) {
        s.push_back(hexChars[(data[i] >> 4) & 0x0F]);
        s.push_back(hexChars[data[i] & 0x0F]);
    }
    return s;
}

struct GoldenVectorEntry {
    std::string id;
    std::string description;
    std::vector<uint8_t> bytes;
    bool expectedValid;
};

struct GearLinkGoldenEntry {
    std::string id;
    std::string description;
    protocol::GearLinkFrame frame;
    std::vector<uint8_t> rawBytes;
    std::vector<uint8_t> cobsBytes;
};

// Helper to extract valid vector hex fields from TACTICAL_HUD_40B_GOLDEN.json
static std::vector<std::string> extractValidVectorHexes(const std::string& jsonContent) {
    std::vector<std::string> results;
    size_t validVecsPos = jsonContent.find("\"validVectors\"");
    if (validVecsPos == std::string::npos) return results;
    size_t nextSectionPos = jsonContent.find("\"invalidVectors\"", validVecsPos);
    std::string sub = jsonContent.substr(validVecsPos, nextSectionPos != std::string::npos ? nextSectionPos - validVecsPos : std::string::npos);

    size_t pos = 0;
    while ((pos = sub.find("\"hex\"", pos)) != std::string::npos) {
        pos = sub.find(':', pos);
        if (pos == std::string::npos) break;
        pos = sub.find('"', pos);
        if (pos == std::string::npos) break;
        size_t start = pos + 1;
        size_t end = sub.find('"', start);
        if (end == std::string::npos) break;
        results.push_back(sub.substr(start, end - start));
        pos = end + 1;
    }
    return results;
}

static std::vector<uint8_t> hexToBytes(const std::string& hex) {
    std::vector<uint8_t> bytes;
    for (size_t i = 0; i < hex.length(); i += 2) {
        std::string byteString = hex.substr(i, 2);
        uint8_t byte = (uint8_t)strtol(byteString.c_str(), NULL, 16);
        bytes.push_back(byte);
    }
    return bytes;
}

// Test Suite 1: HoloTag-v2.1
std::vector<GoldenVectorEntry> runHoloTagTests() {
    std::cout << "[Test] Running HoloTag-v2.1 tests...\n";
    std::vector<GoldenVectorEntry> vectors;

    // 1. kFire
    protocol::HoloTagFrame frameFire{};
    frameFire.packetType = protocol::IrPacketType::kFire;
    frameFire.matchSalt = 0x5;
    frameFire.srcId = 0x01;
    frameFire.teamId = 0x01;
    frameFire.damageCode = 0x02; // 20 HP
    frameFire.rollingSeq = 0x3;
    uint32_t wordFire = protocol::encodeHoloTagWord(frameFire);

    protocol::HoloTagFrame decodedFire{};
    assert(protocol::decodeHoloTagWord(wordFire, decodedFire));
    assert(decodedFire.srcId == 1);

    uint8_t bytesFire[4];
    bytesFire[0] = static_cast<uint8_t>((wordFire >> 24) & 0x0F);
    bytesFire[1] = static_cast<uint8_t>((wordFire >> 16) & 0xFF);
    bytesFire[2] = static_cast<uint8_t>((wordFire >> 8) & 0xFF);
    bytesFire[3] = static_cast<uint8_t>(wordFire & 0xFF);

    vectors.push_back({
        "HOLOTAG_V21_FIRE_01",
        "Standard HoloTag-v2.1 28-bit Fire packet (src=1, team=1, dmg=20HP)",
        std::vector<uint8_t>(bytesFire, bytesFire + 4),
        true
    });

    // 2. kRespawnIr
    protocol::HoloTagFrame frameRespawn{};
    frameRespawn.packetType = protocol::IrPacketType::kRespawnIr;
    frameRespawn.matchSalt = 0x5;
    frameRespawn.srcId = 0x02;
    frameRespawn.teamId = 0x01;
    frameRespawn.damageCode = 0x00;
    frameRespawn.rollingSeq = 0x1;
    uint32_t wordRespawn = protocol::encodeHoloTagWord(frameRespawn);
    uint8_t bytesRespawn[4];
    bytesRespawn[0] = static_cast<uint8_t>((wordRespawn >> 24) & 0x0F);
    bytesRespawn[1] = static_cast<uint8_t>((wordRespawn >> 16) & 0xFF);
    bytesRespawn[2] = static_cast<uint8_t>((wordRespawn >> 8) & 0xFF);
    bytesRespawn[3] = static_cast<uint8_t>(wordRespawn & 0xFF);

    vectors.push_back({
        "HOLOTAG_V21_RESPAWN_01",
        "Standard HoloTag-v2.1 Respawn IR beacon packet",
        std::vector<uint8_t>(bytesRespawn, bytesRespawn + 4),
        true
    });

    // 3. kSelfTest
    protocol::HoloTagFrame frameSelfTest{};
    frameSelfTest.packetType = protocol::IrPacketType::kSelfTest;
    frameSelfTest.matchSalt = 0x5;
    frameSelfTest.srcId = 0x03;
    frameSelfTest.teamId = 0x02;
    frameSelfTest.damageCode = 0x01;
    frameSelfTest.rollingSeq = 0x5u;
    uint32_t wordSelfTest = protocol::encodeHoloTagWord(frameSelfTest);
    uint8_t bytesSelfTest[4];
    bytesSelfTest[0] = static_cast<uint8_t>((wordSelfTest >> 24) & 0x0F);
    bytesSelfTest[1] = static_cast<uint8_t>((wordSelfTest >> 16) & 0xFF);
    bytesSelfTest[2] = static_cast<uint8_t>((wordSelfTest >> 8) & 0xFF);
    bytesSelfTest[3] = static_cast<uint8_t>(wordSelfTest & 0xFF);

    vectors.push_back({
        "HOLOTAG_V21_SELFTEST_01",
        "Standard HoloTag-v2.1 SelfTest IR packet",
        std::vector<uint8_t>(bytesSelfTest, bytesSelfTest + 4),
        true
    });

    std::cout << "[Test] HoloTag-v2.1 tests passed.\n";
    return vectors;
}

// Test Suite 2: GearLink
std::vector<GearLinkGoldenEntry> runGearLinkTests() {
    std::cout << "[Test] Running GearLink protocol tests...\n";
    std::vector<GearLinkGoldenEntry> vectors;

    auto addGlVector = [&](const std::string& id, const std::string& desc, protocol::GearLinkFrame& f) {
        f.ver = protocol::kGearLinkVersion;
        f.flags = 0x00;
        f.mac32 = 0;
        uint8_t rawBuf[protocol::kGearLinkMaxRawSize];
        size_t rawLen = protocol::encodeGearLinkRaw(f, rawBuf, sizeof(rawBuf));
        assert(rawLen > 0);

        protocol::GearLinkFrame decoded{};
        assert(protocol::decodeGearLinkRaw(rawBuf, rawLen, decoded));
        assert(decoded.msgType == f.msgType);

        uint8_t cobsBuf[protocol::kGearLinkMaxCobsSize];
        size_t cobsLen = protocol::cobsEncode(rawBuf, rawLen, cobsBuf, sizeof(cobsBuf));
        assert(cobsLen > 0);

        uint8_t uncobsBuf[protocol::kGearLinkMaxRawSize];
        size_t uncobsLen = protocol::cobsDecode(cobsBuf, cobsLen, uncobsBuf, sizeof(uncobsBuf));
        assert(uncobsLen == rawLen);

        vectors.push_back({
            id, desc, f,
            std::vector<uint8_t>(rawBuf, rawBuf + rawLen),
            std::vector<uint8_t>(cobsBuf, cobsBuf + cobsLen)
        });
    };

    // 1. EvtHeartbeat (17B payload, selfAmmo=0xFFFF, magFlags=0x03)
    protocol::GearLinkFrame fHb{};
    fHb.msgType = protocol::GearLinkMsgType::kEvtHeartbeat;
    fHb.seq = 1;
    protocol::EvtHeartbeatPayload hb{};
    hb.uptimeMs = 1000;
    hb.hubState = 0;
    hb.localHp = 100;
    hb.maxHp = 100;
    hb.vestBattMv = 4000;
    hb.gunBattMv = 4000;
    hb.onlineMask = 3;
    hb.tamperMask = 0;
    hb.ammoPolicy = protocol::SelfAmmoHudPolicy::kHideAll;
    hb.selfAmmo = protocol::kAmmoHiddenSentinel;
    hb.magFlags = 0x03;
    fHb.payloadLen = protocol::packEvtHeartbeat(hb, fHb.payload, sizeof(fHb.payload));
    assert(fHb.payloadLen == protocol::kEvtHeartbeatPayloadSize);
    protocol::EvtHeartbeatPayload unpackedHb{};
    assert(protocol::unpackEvtHeartbeat(fHb.payload, fHb.payloadLen, unpackedHb));
    assert(unpackedHb.selfAmmo == 0xFFFF);
    assert(unpackedHb.magFlags == 0x03);
    addGlVector("GEARLINK_HB_01", "EvtHeartbeat (HideAll, 100 HP, magFlags=0x03)", fHb);

    // 2. EvtHit
    protocol::GearLinkFrame fHit{};
    fHit.msgType = protocol::GearLinkMsgType::kEvtHit;
    fHit.seq = 2;
    protocol::EvtHitPayload hit{};
    hit.eventSeq = 1;
    hit.uptimeMs = 1500;
    hit.matchSalt = 5;
    hit.srcId = 2;
    hit.teamId = 2;
    hit.damageCode = 2;
    hit.rollingSeq = 1;
    hit.zoneMask = 1;
    hit.localHpAfter = 80;
    fHit.payloadLen = protocol::packEvtHit(hit, fHit.payload, sizeof(fHit.payload));
    addGlVector("GEARLINK_HIT_01", "EvtHit payload", fHit);

    // 3. EvtElimination
    protocol::GearLinkFrame fElim{};
    fElim.msgType = protocol::GearLinkMsgType::kEvtElimination;
    fElim.seq = 3;
    protocol::EvtElimPayload elim{};
    elim.eventSeq = 2;
    elim.uptimeMs = 2000;
    elim.killerSrcId = 2;
    elim.killerTeamId = 2;
    elim.zoneMask = 1;
    elim.lockLatencyUs = 450;
    fElim.payloadLen = protocol::packEvtElim(elim, fElim.payload, sizeof(fElim.payload));
    addGlVector("GEARLINK_ELIM_01", "EvtElimination payload", fElim);

    // 4. EvtRespawnLocal
    protocol::GearLinkFrame fResp{};
    fResp.msgType = protocol::GearLinkMsgType::kEvtRespawnLocal;
    fResp.seq = 4;
    protocol::EvtRespawnLocalPayload resp{};
    resp.eventSeq = 3;
    resp.uptimeMs = 5000;
    resp.beaconId = 101;
    resp.bleRssi = -55;
    resp.irVerified = 1;
    resp.respawnReason = 1;
    fResp.payloadLen = protocol::packEvtRespawnLocal(resp, fResp.payload, sizeof(fResp.payload));
    addGlVector("GEARLINK_RESPAWN_01", "EvtRespawnLocal payload", fResp);

    // 5. EvtShotFired
    protocol::GearLinkFrame fShot{};
    fShot.msgType = protocol::GearLinkMsgType::kEvtShotFired;
    fShot.seq = 5;
    protocol::EvtShotFiredPayload shot{};
    shot.eventSeq = 4;
    shot.uptimeMs = 1200;
    shot.shotsDelta = 1;
    shot.selfAmmo = 0xFFFF;
    shot.magFlags = 3;
    shot.cancelledSpawnProtect = 0;
    fShot.payloadLen = protocol::packEvtShotFired(shot, fShot.payload, sizeof(fShot.payload));
    addGlVector("GEARLINK_SHOT_01", "EvtShotFired payload", fShot);

    // 6. EvtTamperOrTest
    protocol::GearLinkFrame fTamp{};
    fTamp.msgType = protocol::GearLinkMsgType::kEvtTamperOrTest;
    fTamp.seq = 6;
    protocol::EvtTamperOrTestPayload tamp{};
    tamp.eventSeq = 5;
    tamp.uptimeMs = 800;
    tamp.kind = 0;
    tamp.tamperMask = 1;
    tamp.testResult = 0;
    tamp.rxCount = 1;
    fTamp.payloadLen = protocol::packEvtTamperOrTest(tamp, fTamp.payload, sizeof(fTamp.payload));
    addGlVector("GEARLINK_TAMPER_01", "EvtTamperOrTest payload", fTamp);

    // 7. EvtBindGear
    protocol::GearLinkFrame fBind{};
    fBind.msgType = protocol::GearLinkMsgType::kEvtBindGear;
    fBind.seq = 7;
    protocol::EvtBindGearPayload bind{};
    bind.uptimeMs = 100;
    for(int i=0;i<6;++i) { bind.hitRigMac[i] = i+1; bind.blasterMac[i] = i+1; bind.helmetMac[i] = 0; }
    bind.hwTier = 0;
    fBind.payloadLen = protocol::packEvtBindGear(bind, fBind.payload, sizeof(fBind.payload));
    addGlVector("GEARLINK_BIND_01", "EvtBindGear payload", fBind);

    // 8. CmdMatchCfg
    protocol::GearLinkFrame fCfg{};
    fCfg.msgType = protocol::GearLinkMsgType::kCmdMatchCfg;
    fCfg.seq = 8;
    protocol::CmdMatchCfgPayload mcfg{};
    mcfg.matchSalt = 5;
    mcfg.playerId = 1;
    mcfg.teamId = 1;
    mcfg.irPowerTier = protocol::IrPowerTier::kIndoor18mA;
    mcfg.ammoPolicy = protocol::SelfAmmoHudPolicy::kHideAll;
    mcfg.reloadMode = 0;
    mcfg.respawnPolicy = protocol::RespawnPolicy::kMvp0AutoTimer;
    mcfg.respawnCountdownS = 5;
    mcfg.spawnProtectS = 3;
    mcfg.magCapacity = 30;
    mcfg.maxHp = 100;
    mcfg.browLuxMode = protocol::BrightnessTier::kIndoor;
    mcfg.hostEpochMs = 123456789;
    fCfg.payloadLen = protocol::packCmdMatchCfg(mcfg, fCfg.payload, sizeof(fCfg.payload));
    addGlVector("GEARLINK_CMD_CFG_01", "CmdMatchCfg payload", fCfg);

    // 9. CmdStateCtrl
    protocol::GearLinkFrame fCtrl{};
    fCtrl.msgType = protocol::GearLinkMsgType::kCmdStateCtrl;
    fCtrl.seq = 9;
    protocol::CmdStateCtrlPayload ctrl{};
    ctrl.lockMask = 0;
    ctrl.hpSync = 100;
    ctrl.redHaloCmd = protocol::RedHaloMode::kSolid;
    ctrl.respawnTrigger = 1;
    fCtrl.payloadLen = protocol::packCmdStateCtrl(ctrl, fCtrl.payload, sizeof(fCtrl.payload));
    addGlVector("GEARLINK_CMD_CTRL_01", "CmdStateCtrl payload", fCtrl);

    // 10. CmdBindSync
    protocol::GearLinkFrame fBs{};
    fBs.msgType = protocol::GearLinkMsgType::kCmdBindSync;
    fBs.seq = 10;
    protocol::CmdBindSyncPayload bsync{};
    bsync.combatantId = 1;
    for(int i=0;i<6;++i) { bsync.blasterMac[i] = i+1; bsync.helmetMac[i] = 0; }
    bsync.lockForMatch = 1;
    fBs.payloadLen = protocol::packCmdBindSync(bsync, fBs.payload, sizeof(fBs.payload));
    addGlVector("GEARLINK_CMD_BINDSYNC_01", "CmdBindSync payload", fBs);

    // 11. CmdAck
    protocol::GearLinkFrame fAck{};
    fAck.msgType = protocol::GearLinkMsgType::kCmdAck;
    fAck.seq = 11;
    protocol::AckPayload ack{};
    ack.ackSeq = 10;
    ack.ackEventSeq = 10;
    ack.status = 0;
    fAck.payloadLen = protocol::packAck(ack, fAck.payload, sizeof(fAck.payload));
    addGlVector("GEARLINK_ACK_01", "CmdAck payload", fAck);

    std::cout << "[Test] GearLink protocol tests passed.\n";
    return vectors;
}

// Test Suite 3: TacticalHudFrame
struct HudVectorBundle {
    std::vector<GoldenVectorEntry> valid;
    std::vector<GoldenVectorEntry> invalid;
};

HudVectorBundle runTacticalHudTests() {
    std::cout << "[Test] Running TacticalHudFrame tests & reading specs JSON...\n";
    HudVectorBundle bundle;

    std::ifstream jsonFile("/home/antigravity/worktrees/glasses/specs/TACTICAL_HUD_40B_GOLDEN.json");
    if (jsonFile.is_open()) {
        std::stringstream buffer;
        buffer << jsonFile.rdbuf();
        std::string jsonContent = buffer.str();
        jsonFile.close();

        auto validHexes = extractValidVectorHexes(jsonContent);
        for (const auto& h : validHexes) {
            auto bytes = hexToBytes(h);
            if (bytes.size() == protocol::kTacticalHudFrameSize) {
                protocol::TacticalHudFrame decoded{};
                bool ok = protocol::decodeTacticalHudFrame(bytes.data(), decoded);
                assert(ok);

                uint8_t reencoded[protocol::kTacticalHudFrameSize];
                assert(protocol::encodeTacticalHudFrame(decoded, reencoded));
                assert(std::memcmp(bytes.data(), reencoded, protocol::kTacticalHudFrameSize) == 0);

                bundle.valid.push_back({
                    "HUD_GOLDEN_VALID",
                    "Golden valid vector from TACTICAL_HUD_40B_GOLDEN.json",
                    bytes,
                    true
                });
            }
        }
    } else {
        std::cerr << "[Warning] Could not open TACTICAL_HUD_40B_GOLDEN.json, falling back to programmatic tests.\n";
        protocol::TacticalHudFrame frame{};
        frame.ver = protocol::kHudVersion;
        frame.frameType = protocol::HudFrameType::kFull;
        frame.seq = 10;
        frame.hpPct = 85;
        frame.flags = 0;
        frame.ammoPolicy = protocol::SelfAmmoHudPolicy::kHideAll;
        frame.ammo = protocol::kAmmoHiddenSentinel;
        frame.deathState = protocol::DeathOverlayState::kAlive;
        frame.respawnS = 0;
        frame.oobDs = 0;
        frame.opticsProfile = protocol::OpticsProfile::kTier0PhoneSim;
        frame.brightnessTier = protocol::BrightnessTier::kIndoor;
        frame.textId = 0;

        uint8_t encoded[protocol::kTacticalHudFrameSize];
        assert(protocol::encodeTacticalHudFrame(frame, encoded));
        bundle.valid.push_back({
            "HUD_VALID_FALLBACK",
            "Fallback valid tactical hud frame",
            std::vector<uint8_t>(encoded, encoded + protocol::kTacticalHudFrameSize),
            true
        });
    }

    protocol::TacticalHudFrame validFrame{};
    validFrame.ver = protocol::kHudVersion;
    validFrame.frameType = protocol::HudFrameType::kFull;
    uint8_t validEnc[protocol::kTacticalHudFrameSize];
    assert(protocol::encodeTacticalHudFrame(validFrame, validEnc));

    // Test invalid reserved bytes [18..35] non-zero with valid CRC32 (must drop)
    uint8_t badRes[protocol::kTacticalHudFrameSize];
    std::memcpy(badRes, validEnc, protocol::kTacticalHudFrameSize);
    badRes[18] = 0x55;
    uint32_t crc32Val = protocol::computeCrc32Ieee(badRes, 36);
    badRes[36] = static_cast<uint8_t>(crc32Val & 0xFF);
    badRes[37] = static_cast<uint8_t>((crc32Val >> 8) & 0xFF);
    badRes[38] = static_cast<uint8_t>((crc32Val >> 16) & 0xFF);
    badRes[39] = static_cast<uint8_t>((crc32Val >> 24) & 0xFF);
    protocol::TacticalHudFrame tmpDecoded{};
    assert(!protocol::decodeTacticalHudFrame(badRes, tmpDecoded));
    bundle.invalid.push_back({
        "HUD_INVALID_RESERVED_NONZERO",
        "Non-zero reserved bytes [18..35] with valid CRC32 (must drop)",
        std::vector<uint8_t>(badRes, badRes + protocol::kTacticalHudFrameSize),
        false
    });

    // Test reversed magic 'SH' (0x5348) with valid CRC32
    uint8_t badMagic[protocol::kTacticalHudFrameSize];
    std::memcpy(badMagic, validEnc, protocol::kTacticalHudFrameSize);
    badMagic[0] = 0x53;
    badMagic[1] = 0x48;
    uint32_t crcMagic = protocol::computeCrc32Ieee(badMagic, 36);
    badMagic[36] = static_cast<uint8_t>(crcMagic & 0xFF);
    badMagic[37] = static_cast<uint8_t>((crcMagic >> 8) & 0xFF);
    badMagic[38] = static_cast<uint8_t>((crcMagic >> 16) & 0xFF);
    badMagic[39] = static_cast<uint8_t>((crcMagic >> 24) & 0xFF);
    assert(!protocol::decodeTacticalHudFrame(badMagic, tmpDecoded));
    bundle.invalid.push_back({
        "HUD_INVALID_REVERSED_MAGIC",
        "Reversed magic 'SH' with valid CRC32 (must reject)",
        std::vector<uint8_t>(badMagic, badMagic + protocol::kTacticalHudFrameSize),
        false
    });

    std::cout << "[Test] TacticalHudFrame tests passed.\n";
    return bundle;
}

// Test Suite 4: Dual-Player Complete Match Integration Test
void runIntegrationTest() {
    std::cout << "[Test] Running dual-player complete match integration test...\n";

    testing::MockClock clock(1000);
    uint8_t mac1[6] = {0x00, 0x11, 0x22, 0x33, 0x44, 0x01};
    uint8_t mac2[6] = {0x00, 0x11, 0x22, 0x33, 0x44, 0x02};

    testing::MockIrTransceiver ir1(1, clock);
    testing::MockIrTransceiver ir2(2, clock);
    ir1.setPeer(&ir2);
    ir2.setPeer(&ir1);

    testing::MockRedHaloDriver halo1;
    testing::MockRedHaloDriver halo2;
    testing::MockBuzzer buzzer1;
    testing::MockBuzzer buzzer2;
    testing::MockButtons buttons1;
    testing::MockButtons buttons2;
    testing::MockGearLinkTransport link1(mac1);
    testing::MockGearLinkTransport link2(mac2);

    class P1LockTarget : public hitrig::ITriggerLockTarget {
    public:
        void setTriggerLockMask(uint8_t mask) noexcept override {
            if (b) b->setTriggerLockMask(mask);
        }
        blaster::BlasterController* b = nullptr;
    } lockTarget1;

    class P2LockTarget : public hitrig::ITriggerLockTarget {
    public:
        void setTriggerLockMask(uint8_t mask) noexcept override {
            if (b) b->setTriggerLockMask(mask);
        }
        blaster::BlasterController* b = nullptr;
    } lockTarget2;

    hitrig::HitRigController hitrig1(clock, ir1, halo1, buzzer1, buttons1, link1, lockTarget1);
    blaster::BlasterController blaster1(clock, ir1, buttons1, buzzer1, hitrig1);
    lockTarget1.b = &blaster1;

    hitrig::HitRigController hitrig2(clock, ir2, halo2, buzzer2, buttons2, link2, lockTarget2);
    blaster::BlasterController blaster2(clock, ir2, buttons2, buzzer2, hitrig2);
    lockTarget2.b = &blaster2;

    protocol::CmdMatchCfgPayload cfg{};
    cfg.matchSalt = 5;
    cfg.playerId = 1;
    cfg.teamId = 1;
    cfg.irPowerTier = protocol::IrPowerTier::kIndoor18mA;
    cfg.ammoPolicy = protocol::SelfAmmoHudPolicy::kHideAll;
    cfg.respawnCountdownS = 2;
    cfg.spawnProtectS = 3;
    cfg.magCapacity = 30;
    cfg.maxHp = 100;
    cfg.respawnPolicy = protocol::RespawnPolicy::kMvp0AutoTimer;

    hitrig1.applyMatchConfig(cfg, clock.millis());
    blaster1.configure(blaster::BlasterConfig{5, 1, 1, 2, 30, 150, 15, 2000, protocol::IrPowerTier::kIndoor18mA, protocol::SelfAmmoHudPolicy::kHideAll});

    cfg.playerId = 2;
    cfg.teamId = 2;
    hitrig2.applyMatchConfig(cfg, clock.millis());
    blaster2.configure(blaster::BlasterConfig{5, 2, 2, 2, 30, 150, 15, 2000, protocol::IrPowerTier::kIndoor18mA, protocol::SelfAmmoHudPolicy::kHideAll});

    clock.advance(20);
    bool fired = blaster1.attemptFire(clock.millis());
    assert(fired);

    assert(blaster1.rawAmmo() == 29);
    assert(blaster1.totalShotsFired() == 1);

    hitrig2.tick();
    assert(hitrig2.localHp() < 100);

    // Fire 5 more times with 600ms spacing
    for (int i = 0; i < 5; ++i) {
        clock.advance(600);
        blaster1.attemptFire(clock.millis());
        hitrig2.tick();
    }

    assert(hitrig2.localHp() == 0);
    assert(hitrig2.lifeState() == hitrig::CombatantLifeState::kRespawnCounting);
    assert(hitrig2.activeLockMask() != 0);
    assert(blaster2.isLocked());

    protocol::AckPayload ack{};
    ack.ackSeq = 1;
    ack.ackEventSeq = 1;
    ack.status = 0;
    hitrig2.handleHostAck(ack);

    // Test offline HoloBeacon anti-replay & time too early rejection
    bool beaconResEarly = hitrig2.feedBeaconRespawn(101, 2, -50, true, 12345678, clock.millis());
    assert(!beaconResEarly); // too early before respawn countdown elapsed

    clock.advance(2500); // 2.5s elapsed (respawn countdown 2s finished)
    bool beaconResOk = hitrig2.feedBeaconRespawn(101, 2, -50, true, 12345678, clock.millis());
    assert(beaconResOk);
    assert(hitrig2.lifeState() == hitrig::CombatantLifeState::kSpawnProtected);

    // Replay check
    bool beaconResReplay = hitrig2.feedBeaconRespawn(101, 2, -50, true, 12345678, clock.millis());
    assert(!beaconResReplay); // anti-replay rejected

    // Test SHOT_FIRED removing spawn protection
    uint8_t hpBeforeHit = hitrig2.localHp();
    clock.advance(50);
    blaster1.attemptFire(clock.millis());
    hitrig2.tick();
    assert(hitrig2.localHp() == hpBeforeHit); // spawn protected

    clock.advance(50);
    blaster2.attemptFire(clock.millis());
    hitrig2.tick();
    assert(hitrig2.lifeState() == hitrig::CombatantLifeState::kAlive);

    // Test MVP0_CO_LOCATED 32ms blanking anti-self-blinding
    clock.advance(100);
    blaster2.attemptFire(clock.millis());
    hitrig2.tick();
    assert(hitrig2.localHp() == 100); // no self damage during blanking

    // Test 2s wire pull GEAR_TAMPER
    clock.advance(100);
    buttons2.setTamperMask(0x01);
    hitrig2.tick();
    clock.advance(2100);
    hitrig2.tick();
    assert((hitrig2.activeLockMask() & hitrig::lock_bits::kGearTamper) != 0);

    std::cout << "[Test] Integration test completed successfully.\n";
}

void exportGoldenVectors(const std::string& path,
                         const std::vector<GoldenVectorEntry>& holotagVectors,
                         const std::vector<GearLinkGoldenEntry>& gearLinkVectors,
                         const HudVectorBundle& hudBundle) {
    std::cout << "[Export] Exporting golden vectors to " << path << "...\n";
    std::ofstream file(path);
    if (!file.is_open()) {
        std::cerr << "[Error] Failed to open " << path << " for writing.\n";
        return;
    }

    file << "{\n";
    file << "  \"version\": \"1.0.0\",\n";
    file << "  \"generator\": \"MVP-0 Host Test Runner\",\n";

    file << "  \"holotagV21Vectors\": [\n";
    for (size_t i = 0; i < holotagVectors.size(); ++i) {
        const auto& v = holotagVectors[i];
        file << "    {\n";
        file << "      \"id\": \"" << v.id << "\",\n";
        file << "      \"description\": \"" << v.description << "\",\n";
        file << "      \"hex\": \"" << bytesToHexLower(v.bytes.data(), v.bytes.size()) << "\",\n";
        file << "      \"expectedValid\": " << (v.expectedValid ? "true" : "false") << "\n";
        file << "    }" << (i + 1 < holotagVectors.size() ? "," : "") << "\n";
    }
    file << "  ],\n";

    file << "  \"gearLinkVectors\": [\n";
    for (size_t i = 0; i < gearLinkVectors.size(); ++i) {
        const auto& v = gearLinkVectors[i];
        file << "    {\n";
        file << "      \"id\": \"" << v.id << "\",\n";
        file << "      \"description\": \"" << v.description << "\",\n";
        file << "      \"rawHex\": \"" << bytesToHexLower(v.rawBytes.data(), v.rawBytes.size()) << "\",\n";
        file << "      \"cobsHex\": \"" << bytesToHexLower(v.cobsBytes.data(), v.cobsBytes.size()) << "\",\n";
        file << "      \"expectedValid\": true\n";
        file << "    }" << (i + 1 < gearLinkVectors.size() ? "," : "") << "\n";
    }
    file << "  ],\n";

    file << "  \"tacticalHud40bValidVectors\": [\n";
    for (size_t i = 0; i < hudBundle.valid.size(); ++i) {
        const auto& v = hudBundle.valid[i];
        file << "    {\n";
        file << "      \"id\": \"" << v.id << "\",\n";
        file << "      \"description\": \"" << v.description << "\",\n";
        file << "      \"hex\": \"" << bytesToHexLower(v.bytes.data(), v.bytes.size()) << "\",\n";
        file << "      \"expectedValid\": true\n";
        file << "    }" << (i + 1 < hudBundle.valid.size() ? "," : "") << "\n";
    }
    file << "  ],\n";

    file << "  \"tacticalHud40bInvalidVectors\": [\n";
    for (size_t i = 0; i < hudBundle.invalid.size(); ++i) {
        const auto& v = hudBundle.invalid[i];
        file << "    {\n";
        file << "      \"id\": \"" << v.id << "\",\n";
        file << "      \"description\": \"" << v.description << "\",\n";
        file << "      \"hex\": \"" << bytesToHexLower(v.bytes.data(), v.bytes.size()) << "\",\n";
        file << "      \"expectedValid\": false\n";
        file << "    }" << (i + 1 < hudBundle.invalid.size() ? "," : "") << "\n";
    }
    file << "  ]\n";

    file << "}\n";
    file.close();
    std::cout << "[Export] Golden vectors successfully exported.\n";
}

void runRegressionAuditTests() {
    std::cout << "[Test] Running MVP-0 Field Audit & Regression Tests...\n";

    testing::MockClock clock(1000);
    uint8_t mac1[6] = {0x00, 0x11, 0x22, 0x33, 0x44, 0x01};
    uint8_t mac2[6] = {0x00, 0x11, 0x22, 0x33, 0x44, 0x02};

    testing::MockIrTransceiver ir1(1, clock);
    testing::MockIrTransceiver ir2(2, clock);
    ir1.setPeer(&ir2);
    ir2.setPeer(&ir1);

    testing::MockRedHaloDriver halo1, halo2;
    testing::MockBuzzer buzzer1, buzzer2;
    testing::MockButtons buttons1, buttons2;
    testing::MockGearLinkTransport link1(mac1), link2(mac2);

    class TestLockTarget : public hitrig::ITriggerLockTarget {
    public:
        void setTriggerLockMask(uint8_t mask) noexcept override {
            if (b) b->setTriggerLockMask(mask);
        }
        void onMatchConfigUpdated(const protocol::CmdMatchCfgPayload& cfg) noexcept override {
            if (b) {
                blaster::BlasterConfig bcfg{};
                bcfg.matchSalt = cfg.matchSalt;
                bcfg.playerId = cfg.playerId;
                bcfg.teamId = cfg.teamId;
                bcfg.magCapacity = cfg.magCapacity;
                bcfg.powerTier = cfg.irPowerTier;
                bcfg.ammoPolicy = cfg.ammoPolicy;
                b->configure(bcfg);
                b->reload();
            }
        }
        blaster::BlasterController* b = nullptr;
    } lockTarget1, lockTarget2;

    hitrig::HitRigController hitrig1(clock, ir1, halo1, buzzer1, buttons1, link1, lockTarget1);
    blaster::BlasterController blaster1(clock, ir1, buttons1, buzzer1, hitrig1);
    lockTarget1.b = &blaster1;

    hitrig::HitRigController hitrig2(clock, ir2, halo2, buzzer2, buttons2, link2, lockTarget2);
    blaster::BlasterController blaster2(clock, ir2, buttons2, buzzer2, hitrig2);
    lockTarget2.b = &blaster2;

    // 1. Test CMD_MATCH_CFG auto-configuring Blaster & reload() refreshing ammo
    protocol::CmdMatchCfgPayload matchCfg{};
    matchCfg.matchSalt = 5;
    matchCfg.playerId = 1;
    matchCfg.teamId = 1;
    matchCfg.magCapacity = 25;
    matchCfg.maxHp = 100;
    matchCfg.respawnCountdownS = 1;
    matchCfg.spawnProtectS = 1;

    hitrig1.applyMatchConfig(matchCfg, clock.millis());
    assert(blaster1.rawAmmo() == 25);

    matchCfg.playerId = 2;
    matchCfg.teamId = 2;
    matchCfg.maxHp = 20; // 1 shot kill (default damageCode 2 = 20 HP)
    hitrig2.applyMatchConfig(matchCfg, clock.millis());
    assert(blaster2.rawAmmo() == 25);

    // 2. Test hit buzzer (80ms) when not dead (maxHp = 100)
    matchCfg.maxHp = 100;
    hitrig2.applyMatchConfig(matchCfg, clock.millis());

    buzzer2.resetCounters();
    clock.advance(50);
    blaster1.attemptFire(clock.millis());
    hitrig2.tick();
    assert(buzzer2.beepCount() == 1);
    assert(buzzer2.lastDuration() == 80);

    // 3. Test elimination buzzer (300ms) when lethal hit (maxHp = 20, hit takes 20 HP)
    matchCfg.maxHp = 20;
    hitrig2.applyMatchConfig(matchCfg, clock.millis());

    buzzer2.resetCounters();
    clock.advance(200);
    blaster1.attemptFire(clock.millis());
    hitrig2.tick();
    assert(buzzer2.beepCount() == 1);
    assert(buzzer2.lastDuration() == 300);
    assert(hitrig2.lifeState() == hitrig::CombatantLifeState::kRespawnCounting);

    // 4. Test respawn buzzer (120ms) on respawn
    buzzer2.resetCounters();
    clock.advance(1100);
    hitrig2.tick();
    assert(buzzer2.beepCount() >= 1);
    assert(buzzer2.lastDuration() == 120);

    // 5. Test Outbox throttling (>=250 ms retry interval)
    uint32_t initialSent = link1.sentCount();
    hitrig1.onPairButtonHold(clock.millis());
    uint32_t sent1 = link1.sentCount();
    assert(sent1 > initialSent);

    for (int t = 0; t < 100; ++t) {
        clock.advance(1);
        hitrig1.tick();
    }
    uint32_t sent2 = link1.sentCount();
    clock.advance(200);
    hitrig1.tick();
    uint32_t sent3 = link1.sentCount();
    assert(sent3 > sent2);

    // 6. Test MockIrTransceiver self-echo simulation + flushRxBuffer() + onBlasterTxFinished(+15ms)
    ir1.setSimulateSelfEcho(true, 31);
    ir1.clearRx();
    blaster1.attemptFire(clock.millis());
    protocol::HoloTagFrame popF{};
    uint8_t zoneM = 0;
    bool popped = ir1.popReceivedFrame(popF, zoneM);
    assert(!popped);

    std::cout << "[Test] MVP-0 Field Audit & Regression Tests passed successfully.\n";
}

int main(int argc, char* argv[]) {
    std::cout << "=== HoloSkirmish MVP-0 Host Test Runner & Golden Generator ===\n";

    auto holotagVectors = runHoloTagTests();
    auto gearLinkVectors = runGearLinkTests();
    auto hudBundle = runTacticalHudTests();
    runIntegrationTest();
    runRegressionAuditTests();

    if (argc >= 3 && std::string(argv[1]) == "--export-golden") {
        exportGoldenVectors(argv[2], holotagVectors, gearLinkVectors, hudBundle);
    }

    std::cout << "=== ALL MVP-0 HOST TESTS PASSED SUCCESSFULLY ===\n";
    return 0;
}
