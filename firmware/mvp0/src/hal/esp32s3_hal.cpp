#include "hal/esp32s3_hal.hpp"

#if !defined(MVP0_HOST_BUILD)

#include <Arduino.h>
#include <HardwareSerial.h>
#include "driver/rmt.h"
#include "esp_system.h"
#include "esp_mac.h"
#include <NimBLEDevice.h>

namespace holoskirmish::hal {

// File-scope static pointer for BLE notify characteristic and callback queue
static NimBLECharacteristic* g_pTxChar = nullptr;
static protocol::GearLinkFrame g_bleRxQueue[8];
static size_t g_bleRxHead = 0;
static size_t g_bleRxTail = 0;
static size_t g_bleRxCount = 0;
static portMUX_TYPE g_bleRxMux = portMUX_INITIALIZER_UNLOCKED;

class ServerCallbacks : public NimBLEServerCallbacks {
public:
    void onConnect(NimBLEServer* pServer, ble_gap_conn_desc* desc) override {
        (void)pServer; (void)desc;
    }
    void onDisconnect(NimBLEServer* pServer) override {
        (void)pServer;
        NimBLEDevice::startAdvertising();
    }
};

class RxCallbacks : public NimBLECharacteristicCallbacks {
public:
    void onWrite(NimBLECharacteristic* pCharacteristic) override {
        std::string val = pCharacteristic->getValue();
        if (!val.empty()) {
            protocol::GearLinkFrame f{};
            if (protocol::decodeGearLinkRaw((const uint8_t*)val.data(), val.size(), f)) {
                portENTER_CRITICAL(&g_bleRxMux);
                if (g_bleRxCount < 8) {
                    g_bleRxQueue[g_bleRxTail] = f;
                    g_bleRxTail = (g_bleRxTail + 1) % 8;
                    g_bleRxCount++;
                }
                portEXIT_CRITICAL(&g_bleRxMux);
            }
        }
    }
};

// --- Esp32S3Clock ---
uint32_t Esp32S3Clock::millis() const noexcept {
    return ::millis();
}

uint64_t Esp32S3Clock::micros() const noexcept {
    return ::micros();
}

// --- Esp32S3IrTransceiver ---
void Esp32S3IrTransceiver::begin() noexcept {
    rmt_config_t rmt_tx = {};
    rmt_tx.channel = RMT_CHANNEL_0;
    rmt_tx.gpio_num = (gpio_num_t)pins::kIrTx;
    rmt_tx.clk_div = 80; // 1us per tick
    rmt_tx.mem_block_num = 1;
    rmt_tx.rmt_mode = RMT_MODE_TX;
    rmt_tx.tx_config.loop_en = false;
    rmt_tx.tx_config.carrier_en = true;
    rmt_tx.tx_config.carrier_freq_hz = protocol::kCarrierFreqHz;
    rmt_tx.tx_config.carrier_duty_percent = protocol::kCarrierDutyPercent;
    rmt_tx.tx_config.carrier_level = RMT_CARRIER_LEVEL_HIGH;
    rmt_tx.tx_config.idle_level = RMT_IDLE_LEVEL_LOW;
    rmt_tx.tx_config.idle_output_en = true;
    rmt_param_config(&rmt_tx);
    rmt_driver_install(rmt_tx.channel, 0, 0);

    rmt_config_t rmt_rx = {};
    rmt_rx.channel = RMT_CHANNEL_4;
    rmt_rx.gpio_num = (gpio_num_t)pins::kIrRx;
    rmt_rx.clk_div = 80;
    rmt_rx.mem_block_num = 1;
    rmt_rx.rmt_mode = RMT_MODE_RX;
    rmt_rx.rx_config.filter_en = true;
    rmt_rx.rx_config.filter_ticks_thresh = 100;
    rmt_rx.rx_config.idle_threshold = 12000;
    rmt_param_config(&rmt_rx);
    rmt_driver_install(rmt_rx.channel, 1000, 0);
    rmt_rx_start(rmt_rx.channel, true); // 2 parameters as required
}

bool Esp32S3IrTransceiver::transmitFrame(const protocol::HoloTagFrame& frame, protocol::IrPowerTier tier) noexcept {
    (void)tier;
    protocol::IrPulsePair pairs[protocol::kMaxIrEdges];
    size_t count = protocol::encodeHoloTagPulses(frame, pairs, protocol::kMaxIrEdges);
    if (count == 0) {
        return false;
    }
    rmt_item32_t rmt_items[protocol::kMaxIrEdges];
    for (size_t i = 0; i < count; ++i) {
        rmt_items[i].duration0 = pairs[i].markUs;
        rmt_items[i].level0 = 1; // Mark output high / modulated
        rmt_items[i].duration1 = pairs[i].spaceUs;
        rmt_items[i].level1 = 0; // Space output low
    }
    rmt_write_items(RMT_CHANNEL_0, rmt_items, count, true);
    rmt_wait_tx_done(RMT_CHANNEL_0, pdMS_TO_TICKS(100));
    return true;
}

bool Esp32S3IrTransceiver::popReceivedFrame(protocol::HoloTagFrame& outFrame, uint8_t& outZoneMask) noexcept {
    RingbufHandle_t rb = nullptr;
    rmt_get_ringbuf_handle(RMT_CHANNEL_4, &rb);
    if (!rb) {
        return false;
    }
    size_t size = 0;
    rmt_item32_t* item = (rmt_item32_t*)xRingbufferReceive(rb, &size, 0);
    if (!item || size == 0) {
        return false;
    }
    size_t num_items = size / sizeof(rmt_item32_t);
    protocol::IrPulsePair pairs[protocol::kMaxIrEdges];
    size_t edgeCount = (num_items < protocol::kMaxIrEdges) ? num_items : protocol::kMaxIrEdges;
    for (size_t i = 0; i < edgeCount; ++i) {
        // TSOP4856 is active low: active burst produces low level (level0 == 0)
        pairs[i].markUs = item[i].duration0;
        pairs[i].spaceUs = (item[i].duration1 == 0) ? protocol::kGapSpaceUs : item[i].duration1;
    }
    vRingbufferReturnItem(rb, (void*)item);

    outZoneMask = 0x01;
    return protocol::decodeHoloTagPulses(pairs, edgeCount, outFrame);
}

void Esp32S3IrTransceiver::flushRxBuffer() noexcept {
    RingbufHandle_t rb = nullptr;
    rmt_get_ringbuf_handle(RMT_CHANNEL_4, &rb);
    if (!rb) {
        return;
    }
    size_t size = 0;
    while (true) {
        void* item = xRingbufferReceive(rb, &size, 0);
        if (!item || size == 0) {
            break;
        }
        vRingbufferReturnItem(rb, item);
    }
}

// --- Esp32S3RedHaloDriver ---
void Esp32S3RedHaloDriver::begin() noexcept {
    pinMode(pins::kLedDeathRed, OUTPUT);
}

void Esp32S3RedHaloDriver::setState(protocol::RedHaloMode mode, protocol::BrightnessTier ambientTier) noexcept {
    mode_ = mode;
    ambientTier_ = ambientTier;
}

void Esp32S3RedHaloDriver::tick(uint32_t nowMs) noexcept {
    if (mode_ == protocol::RedHaloMode::kOff) {
        analogWrite(pins::kLedDeathRed, 0);
    } else if (mode_ == protocol::RedHaloMode::kSolid) {
        uint8_t brightness = (ambientTier_ == protocol::BrightnessTier::kIndoor) ? 128 : 255;
        analogWrite(pins::kLedDeathRed, brightness);
    } else if (mode_ == protocol::RedHaloMode::kBreath08Hz) {
        float phase = (float)(nowMs % 1250) * (2.0f * 3.14159265f / 1250.0f);
        float sineVal = (1.0f - cosf(phase)) * 0.5f;
        uint8_t maxB = (ambientTier_ == protocol::BrightnessTier::kIndoor) ? 120 : 255;
        uint8_t pwm = (uint8_t)(sineVal * (float)maxB);
        analogWrite(pins::kLedDeathRed, pwm);
    }
}

// --- Esp32S3Buzzer ---
void Esp32S3Buzzer::begin() noexcept {
    pinMode(pins::kBuzzerIo, OUTPUT);
    digitalWrite(pins::kBuzzerIo, kBuzzerActiveLow ? HIGH : LOW);
}

void Esp32S3Buzzer::beep(uint16_t durationMs) noexcept {
    beeping_ = true;
    beepEndMs_ = ::millis() + durationMs;
    digitalWrite(pins::kBuzzerIo, kBuzzerActiveLow ? LOW : HIGH);
}

void Esp32S3Buzzer::tick(uint32_t nowMs) noexcept {
    if (beeping_ && nowMs >= beepEndMs_) {
        beeping_ = false;
        digitalWrite(pins::kBuzzerIo, kBuzzerActiveLow ? HIGH : LOW);
    }
}

// --- Esp32S3Buttons ---
void Esp32S3Buttons::begin() noexcept {
    pinMode(pins::kBtnFire, INPUT_PULLUP);
    pinMode(pins::kBtnReloadPair, INPUT_PULLUP);
}

bool Esp32S3Buttons::isFirePressed() const noexcept {
    return digitalRead(pins::kBtnFire) == LOW;
}

bool Esp32S3Buttons::isReloadPairPressed() const noexcept {
    return digitalRead(pins::kBtnReloadPair) == LOW;
}

uint8_t Esp32S3Buttons::readTamperMask() const noexcept {
    return 0;
}

// --- Esp32S3GearLinkTransport ---
void Esp32S3GearLinkTransport::begin(const char* bleDeviceName) noexcept {
    static ServerCallbacks s_serverCallbacks;
    static RxCallbacks s_rxCallbacks;

    Serial.begin(115200);
    NimBLEDevice::init(bleDeviceName);
    NimBLEDevice::setMTU(185);
    NimBLEServer* pServer = NimBLEDevice::createServer();
    pServer->setCallbacks(&s_serverCallbacks);

    NimBLEService* pService = pServer->createService("48530001-736b-6972-6d69-736800000001");
    g_pTxChar = pService->createCharacteristic("48530002-736b-6972-6d69-736800000001", NIMBLE_PROPERTY::NOTIFY);
    NimBLECharacteristic* pRxChar = pService->createCharacteristic("48530003-736b-6972-6d69-736800000001", NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_NR);
    pRxChar->setCallbacks(&s_rxCallbacks);

    pService->start();
    NimBLEAdvertising* pAdvertising = NimBLEDevice::getAdvertising();
    pAdvertising->addServiceUUID("48530001-736b-6972-6d69-736800000001");
    pAdvertising->start();
}

void Esp32S3GearLinkTransport::poll() noexcept {
    cdcActive_ = static_cast<bool>(Serial);
    while (Serial.available() > 0) {
        int c = Serial.read();
        if (c >= 0) {
            uint8_t b = (uint8_t)c;
            if (b == 0x00) {
                if (cobsLen_ > 0) {
                    uint8_t dec[protocol::kGearLinkMaxRawSize];
                    size_t decLen = protocol::cobsDecode(cobsBuf_, cobsLen_, dec, sizeof(dec));
                    if (decLen > 0) {
                        enqueueDecoded(dec, decLen);
                        cdcActive_ = true;
                    }
                    cobsLen_ = 0;
                }
            } else {
                if (cobsLen_ < sizeof(cobsBuf_)) {
                    cobsBuf_[cobsLen_++] = b;
                } else {
                    cobsLen_ = 0;
                }
            }
        }
    }
}

bool Esp32S3GearLinkTransport::sendFrame(const protocol::GearLinkFrame& frame) noexcept {
    uint8_t raw[protocol::kGearLinkMaxRawSize];
    size_t rawLen = protocol::encodeGearLinkRaw(frame, raw, sizeof(raw));
    if (rawLen == 0) {
        return false;
    }
    uint8_t cobs[protocol::kGearLinkMaxCobsSize];
    size_t cobsLen = protocol::cobsEncode(raw, rawLen, cobs, sizeof(cobs));
    if (cobsLen == 0) {
        return false;
    }
    Serial.write(cobs, cobsLen);
    Serial.write(0x00);

    if (NimBLEDevice::getServer() && NimBLEDevice::getServer()->getConnectedCount() > 0 && g_pTxChar) {
        g_pTxChar->setValue(raw, rawLen);
        g_pTxChar->notify();
    }
    return true;
}

bool Esp32S3GearLinkTransport::popFrame(protocol::GearLinkFrame& outFrame) noexcept {
    poll();
    // Check BLE queue first (thread-safe across Core 0 NimBLE task and Core 1 loop)
    bool hasBle = false;
    portENTER_CRITICAL(&g_bleRxMux);
    if (g_bleRxCount > 0) {
        outFrame = g_bleRxQueue[g_bleRxHead];
        g_bleRxHead = (g_bleRxHead + 1) % 8;
        g_bleRxCount--;
        hasBle = true;
    }
    portEXIT_CRITICAL(&g_bleRxMux);
    if (hasBle) {
        return true;
    }
    // Then check serial/transport queue
    if (rxCount_ == 0) {
        return false;
    }
    outFrame = rxQueue_[rxHead_];
    rxHead_ = (rxHead_ + 1) % kRxQueueCap;
    rxCount_--;
    return true;
}

bool Esp32S3GearLinkTransport::isConnected() const noexcept {
    bool bleConn = (NimBLEDevice::getServer() && NimBLEDevice::getServer()->getConnectedCount() > 0);
    return bleConn || cdcActive_;
}

void Esp32S3GearLinkTransport::getDeviceMac(uint8_t outMac[6]) const noexcept {
    esp_read_mac(outMac, ESP_MAC_WIFI_STA);
}

void Esp32S3GearLinkTransport::enqueueDecoded(const uint8_t* raw, size_t rawLen) noexcept {
    protocol::GearLinkFrame f{};
    if (protocol::decodeGearLinkRaw(raw, rawLen, f)) {
        if (rxCount_ < kRxQueueCap) {
            rxQueue_[rxTail_] = f;
            rxTail_ = (rxTail_ + 1) % kRxQueueCap;
            rxCount_++;
        }
    }
}

}  // namespace holoskirmish::hal

#endif
