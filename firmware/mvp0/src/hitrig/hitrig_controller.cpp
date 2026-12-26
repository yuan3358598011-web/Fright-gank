#include "hitrig/hitrig_controller.hpp"

namespace holoskirmish::hitrig {

// --- StaticOutboxRing implementation ---

bool StaticOutboxRing::push(uint16_t eventSeq, const protocol::GearLinkFrame& frame) noexcept {
    if (count_ == kOutboxRingCapacity) {
        head_ = (head_ + 1) % kOutboxRingCapacity;
        count_--;
        droppedCount_++;
    }
    entries_[tail_].eventSeq = eventSeq;
    entries_[tail_].frame = frame;
    entries_[tail_].occupied = true;
    tail_ = (tail_ + 1) % kOutboxRingCapacity;
    count_++;
    return true;
}

const OutboxEntry* StaticOutboxRing::peekOldest() const noexcept {
    if (count_ == 0) {
        return nullptr;
    }
    return &entries_[head_];
}

bool StaticOutboxRing::ackUpTo(uint16_t ackEventSeq) noexcept {
    while (count_ > 0) {
        const auto* oldest = peekOldest();
        if (!oldest || !oldest->occupied) {
            break;
        }
        if ((int16_t)(ackEventSeq - oldest->eventSeq) >= 0) {
            entries_[head_].occupied = false;
            head_ = (head_ + 1) % kOutboxRingCapacity;
            count_--;
        } else {
            break;
        }
    }
    return true;
}

void StaticOutboxRing::clear() noexcept {
    for (size_t i = 0; i < kOutboxRingCapacity; ++i) {
        entries_[i].occupied = false;
    }
    head_ = 0;
    tail_ = 0;
    count_ = 0;
    droppedCount_ = 0;
}

// --- HitRigController implementation ---

HitRigController::HitRigController(hal::IClock& clock,
                                     hal::IIrTransceiver& ir,
                                     hal::IRedHaloDriver& redHalo,
                                     hal::IBuzzerDriver& buzzer,
                                     hal::IInputButtons& inputs,
                                     hal::IGearLinkTransport& link,
                                     ITriggerLockTarget& lockTarget) noexcept
    : clock_(clock), ir_(ir), redHalo_(redHalo), buzzer_(buzzer), inputs_(inputs), link_(link), lockTarget_(lockTarget) {
    for (size_t i = 0; i < 32; ++i) {
        lastSeqBySrc_[i] = 0;
        lastHitMsBySrc_[i] = 0;
        seenSrc_[i] = false;
    }
}

void HitRigController::applyMatchConfig(const protocol::CmdMatchCfgPayload& cfg, uint32_t nowMs) noexcept {
    (void)nowMs;
    cfg_ = cfg;
    localHp_ = cfg_.maxHp;
    lifeState_ = CombatantLifeState::kAlive;
    localLockBits_ &= ~lock_bits::kDead;
    recomputeAndApplyLock();
    lockTarget_.onMatchConfigUpdated(cfg_);
}

void HitRigController::applyStateCtrl(const protocol::CmdStateCtrlPayload& ctrl, uint32_t nowMs) noexcept {
    hostLockBits_ = ctrl.lockMask;
    if (ctrl.hpSync != 0xFF) {
        localHp_ = (ctrl.hpSync > cfg_.maxHp) ? cfg_.maxHp : ctrl.hpSync;
    }
    if (ctrl.redHaloCmd == protocol::RedHaloMode::kOff) {
        redHalo_.setState(protocol::RedHaloMode::kOff, cfg_.browLuxMode);
    } else if (ctrl.redHaloCmd == protocol::RedHaloMode::kSolid) {
        redHalo_.setState(protocol::RedHaloMode::kSolid, cfg_.browLuxMode);
    } else if (ctrl.redHaloCmd == protocol::RedHaloMode::kBreath08Hz) {
        redHalo_.setState(protocol::RedHaloMode::kBreath08Hz, cfg_.browLuxMode);
    }

    if (ctrl.respawnTrigger == 1) { // START
        if (lifeState_ == CombatantLifeState::kDeadOutsideSpawn || lifeState_ == CombatantLifeState::kRespawnPaused) {
            lifeState_ = CombatantLifeState::kRespawnCounting;
            if (respawnRemainingMs_ == 0) {
                respawnRemainingMs_ = (uint32_t)cfg_.respawnCountdownS * 1000U;
            }
            respawnLastTickMs_ = nowMs;
        } else if (lifeState_ == CombatantLifeState::kAlive && localHp_ == 0) {
            lifeState_ = CombatantLifeState::kRespawnCounting;
            respawnRemainingMs_ = (uint32_t)cfg_.respawnCountdownS * 1000U;
            respawnLastTickMs_ = nowMs;
        }
    } else if (ctrl.respawnTrigger == 2) { // PAUSE
        if (lifeState_ == CombatantLifeState::kRespawnCounting) {
            lifeState_ = CombatantLifeState::kRespawnPaused;
        }
    } else if (ctrl.respawnTrigger == 3) { // GRANT_NOW
        completeRespawn(2, 0, 0, false, nowMs); // 2 = HOST_GRANT
    }

    recomputeAndApplyLock();
}

void HitRigController::applyBindSync(const protocol::CmdBindSyncPayload& bind) noexcept {
    for (size_t i = 0; i < 6; ++i) {
        boundBlasterMac_[i] = bind.blasterMac[i];
        boundHelmetMac_[i] = bind.helmetMac[i];
    }
    gearLockedForMatch_ = (bind.lockForMatch != 0);
}

void HitRigController::handleHostAck(const protocol::AckPayload& ack) noexcept {
    outbox_.ackUpTo(ack.ackEventSeq);
}

void HitRigController::tick() noexcept {
    uint32_t nowMs = clock_.millis();

    processIncomingIr(nowMs);
    processIncomingGearLink(nowMs);
    updateRespawnAndProtection(nowMs);
    updateTamperCheck(nowMs);
    flushOutboxAndHeartbeat(nowMs);

    redHalo_.tick(nowMs);
    buzzer_.tick(nowMs);
}

bool HitRigController::feedBeaconRespawn(uint16_t beaconId, uint8_t beaconTeamId, int8_t bleRssi,
                                       bool irVerified, uint32_t rollingWindowToken, uint32_t nowMs) noexcept {
    if (!irVerified) {
        return false;
    }
    if (beaconTeamId != cfg_.teamId) {
        return false;
    }
    if (hasBeaconToken_ && rollingWindowToken == lastBeaconRollingToken_) {
        return false;
    }
    if ((nowMs - elimTimeMs_) < ((uint32_t)cfg_.respawnCountdownS * 1000U)) {
        return false;
    }
    if (lifeState_ != CombatantLifeState::kRespawnCounting && lifeState_ != CombatantLifeState::kDeadOutsideSpawn) {
        return false;
    }

    lastBeaconRollingToken_ = rollingWindowToken;
    hasBeaconToken_ = true;
    completeRespawn(1, beaconId, bleRssi, irVerified, nowMs); // 1 = BEACON_DUAL
    return true;
}

void HitRigController::onBlasterShotFired(uint32_t nowMs, uint16_t maskedSelfAmmo, uint8_t magFlags) noexcept {
    updateBlasterTelemetry(maskedSelfAmmo, magFlags);

    uint8_t cancelled = 0;
    if (lifeState_ == CombatantLifeState::kSpawnProtected) {
        lifeState_ = CombatantLifeState::kAlive;
        spawnProtectUntilMs_ = 0;
        cancelled = 1;
        recomputeAndApplyLock();
    }

    protocol::EvtShotFiredPayload p{};
    p.eventSeq = nextEventSeq_++;
    p.uptimeMs = nowMs;
    p.shotsDelta = 1;
    p.selfAmmo = maskedSelfAmmo;
    p.magFlags = magFlags;
    p.cancelledSpawnProtect = cancelled;

    uint8_t buf[protocol::kGearLinkMaxPayloadSize];
    size_t len = protocol::packEvtShotFired(p, buf, sizeof(buf));
    if (len > 0) {
        enqueueAuditEvent(protocol::GearLinkMsgType::kEvtShotFired, buf, len);
    }
}

void HitRigController::onPairButtonHold(uint32_t nowMs) noexcept {
    // Assemble EVT_BIND_GEAR (MVP-0 single board: blasterMac == hitRigMac == deviceMac, hwTier = 0)
    uint8_t mac[6] = {};
    link_.getDeviceMac(mac);

    protocol::EvtBindGearPayload p{};
    p.uptimeMs = nowMs;
    for (size_t i = 0; i < 6; ++i) {
        p.blasterMac[i] = mac[i];
        p.hitRigMac[i] = mac[i];
        p.helmetMac[i] = 0;
    }
    p.hwTier = 0; // MVP0_SINGLE_BOARD

    uint8_t buf[protocol::kGearLinkMaxPayloadSize];
    size_t len = protocol::packEvtBindGear(p, buf, sizeof(buf));
    if (len > 0) {
        protocol::GearLinkFrame f{};
        f.ver = protocol::kGearLinkVersion;
        f.msgType = protocol::GearLinkMsgType::kEvtBindGear;
        f.flags = 0;
        f.seq = nextTxSeq_++;
        f.payloadLen = (uint8_t)len;
        for (size_t i = 0; i < len; ++i) {
            f.payload[i] = buf[i];
        }
        f.mac32 = 0;
        link_.sendFrame(f);
    }
}

void HitRigController::onBlasterTxStarted(uint32_t nowMs, uint32_t blankingDurationMs) noexcept {
#if defined(MVP0_CO_LOCATED)
    blankingUntilMs_ = nowMs + blankingDurationMs;
#else
    (void)nowMs;
    (void)blankingDurationMs;
#endif
}

void HitRigController::onBlasterTxFinished(uint32_t finishMs, uint32_t postTxBlankingMs) noexcept {
#if defined(MVP0_CO_LOCATED)
    blankingUntilMs_ = finishMs + postTxBlankingMs;
#else
    (void)finishMs;
    (void)postTxBlankingMs;
#endif
}

void HitRigController::onBlasterAmmoChanged(uint16_t maskedSelfAmmo, uint8_t magFlags) noexcept {
    updateBlasterTelemetry(maskedSelfAmmo, magFlags);
}

protocol::TacticalHudFrame HitRigController::buildHudSnapshot(uint16_t hudSeq,
                                                             protocol::OpticsProfile optics,
                                                             bool offlineLocal) const noexcept {
    uint32_t nowMs = clock_.millis();
    protocol::TacticalHudFrame frame{};
    frame.ver = protocol::kHudVersion;
    frame.frameType = protocol::HudFrameType::kFull;
    frame.seq = hudSeq;
    frame.hpPct = protocol::computeSafeHpPct(localHp_, cfg_.maxHp);
    frame.ammoPolicy = cfg_.ammoPolicy;
    // Strictly force ammo = 0xFFFF if HIDE_ALL
    if (cfg_.ammoPolicy == protocol::SelfAmmoHudPolicy::kHideAll) {
        frame.ammo = protocol::kAmmoHiddenSentinel;
    } else {
        frame.ammo = cachedWireAmmo_;
    }
    frame.opticsProfile = optics;
    frame.brightnessTier = cfg_.browLuxMode;

    switch (lifeState_) {
        case CombatantLifeState::kAlive:
            frame.deathState = protocol::DeathOverlayState::kAlive;
            break;
        case CombatantLifeState::kDeadOutsideSpawn:
            frame.deathState = protocol::DeathOverlayState::kDeadOutsideSpawn;
            break;
        case CombatantLifeState::kRespawnCounting:
            frame.deathState = protocol::DeathOverlayState::kRespawnCounting;
            break;
        case CombatantLifeState::kRespawnPaused:
            frame.deathState = protocol::DeathOverlayState::kRespawnPaused;
            break;
        case CombatantLifeState::kSpawnProtected:
            frame.deathState = protocol::DeathOverlayState::kSpawnProtected;
            break;
    }

    if (lifeState_ == CombatantLifeState::kSpawnProtected) {
        frame.respawnS = (spawnProtectUntilMs_ > nowMs) ? (uint16_t)((spawnProtectUntilMs_ - nowMs + 999) / 1000) : 0;
    } else if (lifeState_ == CombatantLifeState::kRespawnCounting ||
               lifeState_ == CombatantLifeState::kRespawnPaused) {
        frame.respawnS = (uint16_t)((respawnRemainingMs_ + 999) / 1000);
    } else {
        frame.respawnS = 0;
    }

    // Set textId (0..8) according to frozen HudTextId enum
    if (activeLockMask_ & lock_bits::kGearTamper) {
        frame.textId = static_cast<uint8_t>(protocol::HudTextId::kGearTamper);  // 6
    } else if (lifeState_ == CombatantLifeState::kDeadOutsideSpawn) {
        frame.textId = static_cast<uint8_t>(protocol::HudTextId::kElimReturn);  // 1
    } else if (lifeState_ == CombatantLifeState::kRespawnCounting) {
        frame.textId = static_cast<uint8_t>(protocol::HudTextId::kRespawnHold);  // 2
    } else if (lifeState_ == CombatantLifeState::kRespawnPaused) {
        frame.textId = static_cast<uint8_t>(protocol::HudTextId::kRespawnPaused);  // 3
    } else if (lifeState_ == CombatantLifeState::kSpawnProtected) {
        frame.textId = static_cast<uint8_t>(protocol::HudTextId::kSpawnProtect);  // 4
    } else if (offlineLocal) {
        frame.textId = static_cast<uint8_t>(protocol::HudTextId::kOfflineLocal);  // 7
    } else {
        frame.textId = static_cast<uint8_t>(protocol::HudTextId::kNone);  // 0
    }

    uint8_t f = 0;
    if (localHp_ == 0 || (lifeState_ != CombatantLifeState::kAlive && lifeState_ != CombatantLifeState::kSpawnProtected)) {
        f |= protocol::hud_flags::kDead;
    }
    if (frame.hpPct > 0 && frame.hpPct <= 25) {
        f |= protocol::hud_flags::kLowHp;
    }
    if (activeLockMask_ != 0) {
        f |= protocol::hud_flags::kRuleLocked;
    }
    if ((hostLockBits_ & lock_bits::kGearTamper) || (localLockBits_ & lock_bits::kGearTamper)) {
        f |= protocol::hud_flags::kGearTamper;
    }
    if (offlineLocal) {
        f |= protocol::hud_flags::kOfflineLocal;
    }
    if (cfg_.ammoPolicy == protocol::SelfAmmoHudPolicy::kShowCountLowWarn &&
        cachedWireAmmo_ <= 5 && cachedWireAmmo_ != protocol::kAmmoHiddenSentinel) {
        f |= protocol::hud_flags::kLowAmmoWarn;
    }
    if (optics == protocol::OpticsProfile::kTier0PhoneSim) {
        f |= protocol::hud_flags::kTier0Sim;
    }

    if ((f & protocol::hud_flags::kDead) != 0) {
        f &= ~protocol::hud_flags::kLowHp;
        frame.oobDs = 0;
    }

    frame.flags = f;
    return frame;
}

uint16_t HitRigController::remainingCountdownS(uint32_t nowMs) const noexcept {
    (void)nowMs;
    if (lifeState_ == CombatantLifeState::kRespawnCounting) {
        return (uint16_t)((respawnRemainingMs_ + 999) / 1000);
    }
    if (lifeState_ == CombatantLifeState::kSpawnProtected) {
        uint32_t now = clock_.millis();
        return (spawnProtectUntilMs_ > now) ? (uint16_t)((spawnProtectUntilMs_ - now + 999) / 1000) : 0;
    }
    return 0;
}

// --- Private helper methods ---

void HitRigController::processIncomingIr(uint32_t nowMs) noexcept {
#if defined(MVP0_CO_LOCATED)
    if (nowMs < blankingUntilMs_) {
        protocol::HoloTagFrame dummy{};
        uint8_t z = 0;
        while (ir_.popReceivedFrame(dummy, z)) {
            // Drop during TX blanking
        }
        return;
    }
#else
    (void)nowMs;
#endif

    protocol::HoloTagFrame irFrame{};
    uint8_t zoneMask = 0;
    while (ir_.popReceivedFrame(irFrame, zoneMask)) {
        if (irFrame.srcId == cfg_.playerId) {
            continue;
        }
        if (irFrame.matchSalt != cfg_.matchSalt) {
            continue;
        }

        uint8_t src = irFrame.srcId & 0x1F;
        if (src < 32) {
            if (seenSrc_[src] && (nowMs - lastHitMsBySrc_[src] < 500) && (lastSeqBySrc_[src] == irFrame.rollingSeq)) {
                continue;
            }
            seenSrc_[src] = true;
            lastSeqBySrc_[src] = irFrame.rollingSeq;
            lastHitMsBySrc_[src] = nowMs;
        }

        if (lifeState_ == CombatantLifeState::kSpawnProtected || lifeState_ != CombatantLifeState::kAlive) {
            continue;
        }

        handleValidHit(irFrame, zoneMask, nowMs);
    }
}

void HitRigController::processIncomingGearLink(uint32_t nowMs) noexcept {
    (void)nowMs;
    protocol::GearLinkFrame frame{};
    while (link_.popFrame(frame)) {
        if (frame.msgType == protocol::GearLinkMsgType::kCmdMatchCfg) {
            protocol::CmdMatchCfgPayload p{};
            if (protocol::unpackCmdMatchCfg(frame.payload, frame.payloadLen, p)) {
                applyMatchConfig(p, nowMs);
            }
        } else if (frame.msgType == protocol::GearLinkMsgType::kCmdStateCtrl) {
            protocol::CmdStateCtrlPayload p{};
            if (protocol::unpackCmdStateCtrl(frame.payload, frame.payloadLen, p)) {
                applyStateCtrl(p, nowMs);
            }
        } else if (frame.msgType == protocol::GearLinkMsgType::kCmdBindSync) {
            protocol::CmdBindSyncPayload p{};
            if (protocol::unpackCmdBindSync(frame.payload, frame.payloadLen, p)) {
                applyBindSync(p);
            }
        } else if (frame.msgType == protocol::GearLinkMsgType::kCmdAck) {
            protocol::AckPayload p{};
            if (protocol::unpackAck(frame.payload, frame.payloadLen, p)) {
                handleHostAck(p);
            }
        }
    }
}

void HitRigController::handleValidHit(const protocol::HoloTagFrame& irFrame, uint8_t zoneMask, uint32_t nowMs) noexcept {
    uint8_t dmg = protocol::damageFromCode(irFrame.damageCode);
    localHp_ = (localHp_ > dmg) ? (localHp_ - dmg) : 0;

    protocol::EvtHitPayload p{};
    p.eventSeq = nextEventSeq_++;
    p.uptimeMs = nowMs;
    p.matchSalt = irFrame.matchSalt;
    p.srcId = irFrame.srcId;
    p.teamId = irFrame.teamId;
    p.damageCode = irFrame.damageCode;
    p.rollingSeq = irFrame.rollingSeq;
    p.zoneMask = zoneMask;
    p.localHpAfter = localHp_;

    uint8_t buf[protocol::kGearLinkMaxPayloadSize];
    size_t len = protocol::packEvtHit(p, buf, sizeof(buf));
    if (len > 0) {
        enqueueAuditEvent(protocol::GearLinkMsgType::kEvtHit, buf, len);
    }

    if (localHp_ > 0) {
        buzzer_.beep(80);
    } else {
        triggerElimination(irFrame.srcId, irFrame.teamId, zoneMask, nowMs);
    }
}

void HitRigController::triggerElimination(uint8_t killerSrcId, uint8_t killerTeamId, uint8_t zoneMask, uint32_t nowMs) noexcept {
    uint64_t tStart = clock_.micros();
    localLockBits_ |= lock_bits::kDead;
    recomputeAndApplyLock();
    uint64_t tEnd = clock_.micros();
    lastElimLockLatencyUs_ = (tEnd >= tStart) ? (uint16_t)(tEnd - tStart) : 0;

    buzzer_.beep(300);
    redHalo_.setState(protocol::RedHaloMode::kBreath08Hz, cfg_.browLuxMode);
    elimTimeMs_ = nowMs;

    if (cfg_.respawnPolicy == protocol::RespawnPolicy::kMvp0AutoTimer) {
        lifeState_ = CombatantLifeState::kRespawnCounting;
        respawnRemainingMs_ = (uint32_t)cfg_.respawnCountdownS * 1000U;
        respawnLastTickMs_ = nowMs;
    } else {
        lifeState_ = CombatantLifeState::kDeadOutsideSpawn;
    }

    protocol::EvtElimPayload p{};
    p.eventSeq = nextEventSeq_++;
    p.uptimeMs = nowMs;
    p.killerSrcId = killerSrcId;
    p.killerTeamId = killerTeamId;
    p.zoneMask = zoneMask;
    p.lockLatencyUs = lastElimLockLatencyUs_;

    uint8_t buf[protocol::kGearLinkMaxPayloadSize];
    size_t len = protocol::packEvtElim(p, buf, sizeof(buf));
    if (len > 0) {
        enqueueAuditEvent(protocol::GearLinkMsgType::kEvtElimination, buf, len);
    }
}

void HitRigController::completeRespawn(uint8_t reason, uint16_t beaconId, int8_t rssi, bool irVerified, uint32_t nowMs) noexcept {
    localHp_ = cfg_.maxHp;
    localLockBits_ &= ~lock_bits::kDead;
    recomputeAndApplyLock();

    buzzer_.beep(120);
    redHalo_.setState(protocol::RedHaloMode::kOff, cfg_.browLuxMode);
    lifeState_ = CombatantLifeState::kSpawnProtected;
    spawnProtectUntilMs_ = nowMs + ((uint32_t)cfg_.spawnProtectS * 1000U);

    protocol::EvtRespawnLocalPayload p{};
    p.eventSeq = nextEventSeq_++;
    p.uptimeMs = nowMs;
    p.beaconId = beaconId;
    p.teamId = cfg_.teamId;
    p.bleRssi = rssi;
    p.irVerified = irVerified ? 1 : 0;
    p.respawnReason = reason;

    uint8_t buf[protocol::kGearLinkMaxPayloadSize];
    size_t len = protocol::packEvtRespawnLocal(p, buf, sizeof(buf));
    if (len > 0) {
        enqueueAuditEvent(protocol::GearLinkMsgType::kEvtRespawnLocal, buf, len);
    }
}

void HitRigController::updateRespawnAndProtection(uint32_t nowMs) noexcept {
    if (lifeState_ == CombatantLifeState::kRespawnCounting) {
        uint32_t delta = nowMs - respawnLastTickMs_;
        respawnLastTickMs_ = nowMs;
        if (respawnRemainingMs_ > delta) {
            respawnRemainingMs_ -= delta;
        } else {
            respawnRemainingMs_ = 0;
            completeRespawn(0, 0, 0, false, nowMs);
        }
    } else if (lifeState_ == CombatantLifeState::kSpawnProtected) {
        if (nowMs >= spawnProtectUntilMs_) {
            lifeState_ = CombatantLifeState::kAlive;
            spawnProtectUntilMs_ = 0;
            recomputeAndApplyLock();
        }
    }
}

void HitRigController::updateTamperCheck(uint32_t nowMs) noexcept {
    uint8_t tamper = inputs_.readTamperMask();
    if (tamper != 0) {
        if (!tamperTiming_) {
            tamperTiming_ = true;
            tamperStartMs_ = nowMs;
            lastTamperMask_ = tamper;
        } else if ((nowMs - tamperStartMs_) >= kTamperTripMs) {
            if ((localLockBits_ & lock_bits::kGearTamper) == 0) {
                localLockBits_ |= lock_bits::kGearTamper;
                recomputeAndApplyLock();

                protocol::EvtTamperOrTestPayload p{};
                p.eventSeq = nextEventSeq_++;
                p.uptimeMs = nowMs;
                p.kind = 0;
                p.tamperMask = lastTamperMask_;
                p.testResult = 0;
                p.rxCount = 0;

                uint8_t buf[protocol::kGearLinkMaxPayloadSize];
                size_t len = protocol::packEvtTamperOrTest(p, buf, sizeof(buf));
                if (len > 0) {
                    enqueueAuditEvent(protocol::GearLinkMsgType::kEvtTamperOrTest, buf, len);
                }
            }
        }
    } else {
        tamperTiming_ = false;
    }
}

void HitRigController::flushOutboxAndHeartbeat(uint32_t nowMs) noexcept {
    if (nowMs - lastHeartbeatMs_ >= kHeartbeatIntervalMs) {
        lastHeartbeatMs_ = nowMs;

        protocol::EvtHeartbeatPayload p{};
        p.uptimeMs = nowMs;
        switch (lifeState_) {
            case CombatantLifeState::kAlive: p.hubState = 0; break;
            case CombatantLifeState::kDeadOutsideSpawn: p.hubState = 1; break;
            case CombatantLifeState::kRespawnCounting: p.hubState = 1; break;
            case CombatantLifeState::kRespawnPaused: p.hubState = 1; break;
            case CombatantLifeState::kSpawnProtected: p.hubState = 4; break;
        }
        p.localHp = localHp_;
        p.maxHp = cfg_.maxHp;
        p.vestBattMv = 5000;
        p.gunBattMv = 5000;
        p.onlineMask = 0x01;
        p.tamperMask = lastTamperMask_;
        p.ammoPolicy = cfg_.ammoPolicy;
        // Strictly force selfAmmo = 0xFFFF if HIDE_ALL
        if (cfg_.ammoPolicy == protocol::SelfAmmoHudPolicy::kHideAll) {
            p.selfAmmo = protocol::kAmmoHiddenSentinel;
        } else {
            p.selfAmmo = cachedWireAmmo_;
        }
        p.magFlags = cachedMagFlags_;

        uint8_t buf[protocol::kGearLinkMaxPayloadSize];
        size_t len = protocol::packEvtHeartbeat(p, buf, sizeof(buf));
        if (len > 0) {
            protocol::GearLinkFrame f{};
            f.ver = protocol::kGearLinkVersion;
            f.msgType = protocol::GearLinkMsgType::kEvtHeartbeat;
            f.flags = 0;
            f.seq = nextTxSeq_++;
            f.payloadLen = (uint8_t)len;
            for (size_t i = 0; i < len; ++i) {
                f.payload[i] = buf[i];
            }
            f.mac32 = 0;
            link_.sendFrame(f);
        }
    }

    if (link_.isConnected()) {
        const auto* oldest = outbox_.peekOldest();
        if (oldest && oldest->occupied) {
            if (nowMs - lastOutboxFlushMs_ >= kOutboxRetryIntervalMs) {
                lastOutboxFlushMs_ = nowMs;
                link_.sendFrame(oldest->frame);
            }
        }
    }
}

void HitRigController::recomputeAndApplyLock() noexcept {
    activeLockMask_ = hostLockBits_ | localLockBits_;
    lockTarget_.setTriggerLockMask(activeLockMask_);
}

void HitRigController::enqueueAuditEvent(protocol::GearLinkMsgType type, const uint8_t* payload, size_t len) noexcept {
    protocol::GearLinkFrame f{};
    f.ver = protocol::kGearLinkVersion;
    f.msgType = type;
    f.flags = 0;
    f.seq = nextTxSeq_++;
    f.payloadLen = (len > protocol::kGearLinkMaxPayloadSize) ? protocol::kGearLinkMaxPayloadSize : (uint8_t)len;
    for (size_t i = 0; i < f.payloadLen; ++i) {
        f.payload[i] = payload[i];
    }
    f.mac32 = 0;

    // Parse eventSeq from payload[0..1] if available, else nextTxSeq_
    uint16_t evSeq = nextTxSeq_;
    if (len >= 2) {
        evSeq = (uint16_t)payload[0] | ((uint16_t)payload[1] << 8);
    }
    outbox_.push(evSeq, f);
    lastOutboxFlushMs_ = clock_.millis();
    link_.sendFrame(f);
}

}  // namespace holoskirmish::hitrig
