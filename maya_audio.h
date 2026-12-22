#pragma once
#include <Arduino.h>
#include <math.h>
#include "driver/dac_oneshot.h"
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"
#include "freertos/queue.h"
#include "config.h"

// ============================================================================
//  M.A.Y.A. Non-Blocking 50kHz Sigma-Delta DAC Audio Engine (PAM8403 GPIO 25)
//  v3.0.0 Features:
//   - Dedicated FreeRTOS Worker Task + Sound Queue (Zero loop/HTTP blocking!)
//   - Instant Zero-Pop Stop/Interrupt (Smooth 4ms fade to 128 on disarm/mute)
//   - Direct ESP-IDF dac_oneshot handle at 50 kHz (20us phase-locked clock)
//   - First-Order Sigma-Delta Error Diffusion (Noise-Shaped Dithering)
//   - Perceptual Logarithmic Audio Taper (x^2.0) + PAM8403 Anti-Clipping
//   - Raised-Cosine Attack & Exponential Decay Envelopes
// ============================================================================

enum MayaGainMode : uint8_t {
    GAIN_SOFT_NIGHT   = 0,  // Whisper-quiet night headroom (Max +-22 DAC counts)
    GAIN_STUDIO_CLEAN = 1,  // PAM8403 optimal anti-clipping headroom (Max +-58 DAC counts)
    GAIN_HIGH_BOOST   = 2   // High-output boost mode (Max +-110 DAC counts)
};

enum MayaSoundId : uint8_t {
    SND_NONE           = 0,
    SND_BOOT           = 1,
    SND_GREET          = 2,
    SND_COFFEE         = 3,
    SND_ZEN            = 4,
    SND_R2             = 5,
    SND_MODE_COMPANION = 6,
    SND_MODE_SENTINEL  = 7,
    SND_SIREN          = 8,
    SND_PREVIEW_TICK   = 9
};

class MayaAudio {
private:
    volatile bool        muted       = false;
    volatile uint8_t     volumePct   = 65;   // Default 65% (sweet spot on logarithmic taper)
    volatile MayaGainMode gainMode   = GAIN_STUDIO_CLEAN;
    volatile bool        stopFlag    = false;
    volatile bool        isPlayingFlag = false;

    dac_oneshot_handle_t dacHandle   = nullptr;
    TaskHandle_t         audioTaskHandle = nullptr;
    QueueHandle_t        soundQueue  = nullptr;

    float                sineLUT[256];       // Normalized -1.0f .. +1.0f lookup table
    float                ditherError = 0.0f;
    float                lastSampleNorm = 0.0f;

    inline void writeDacFast(uint8_t val) {
        if (dacHandle != nullptr) {
            dac_oneshot_output_voltage(dacHandle, val);
        } else {
            dacWrite(PIN_AUDIO_DAC, val);
        }
    }

    inline float fastSine(float phase) const {
        phase = phase - floorf(phase);
        float pos = phase * 256.0f;
        uint8_t idx0 = (uint8_t)pos;
        uint8_t idx1 = (uint8_t)(idx0 + 1);
        float frac = pos - (float)idx0;
        return sineLUT[idx0] + frac * (sineLUT[idx1] - sineLUT[idx0]);
    }

    float computeTargetAmplitude() const {
        if (muted || volumePct == 0) return 0.0f;

        float maxCleanSwing = 58.0f; // GAIN_STUDIO_CLEAN (+-58 DAC counts)
        if (gainMode == GAIN_SOFT_NIGHT) {
            maxCleanSwing = 22.0f;
        } else if (gainMode == GAIN_HIGH_BOOST) {
            maxCleanSwing = 110.0f;
        }

        // Quadratic perceptual audio taper (1.2 LSB minimum floor at 1%)
        float norm = (float)volumePct / 100.0f;
        return 1.2f + (maxCleanSwing - 1.2f) * (norm * norm);
    }

    // Smooth 4ms cosine ramp down to 128 midpoint so aborting a siren never clicks
    void smoothAbortFadeToCenter() {
        float startOffset = lastSampleNorm;
        if (fabsf(startOffset) < 0.5f) {
            writeDacFast(128);
            lastSampleNorm = 0.0f;
            return;
        }
        const int steps = 80; // 80 * 50us = 4ms
        for (int i = 1; i <= steps; i++) {
            float p = (float)i / (float)steps;
            float fade = 0.5f * (1.0f + cosf(M_PI * p));
            int32_t q = (int32_t)lroundf(128.0f + startOffset * fade);
            if (q < 4) q = 4;
            if (q > 251) q = 251;
            writeDacFast((uint8_t)q);
            delayMicroseconds(50);
        }
        writeDacFast(128);
        lastSampleNorm = 0.0f;
    }

    void pauseMs(uint32_t ms) {
        uint32_t elapsed = 0;
        while (elapsed < ms && !stopFlag && !muted) {
            uint32_t chunk = (ms - elapsed > 10) ? 10 : (ms - elapsed);
            vTaskDelay(pdMS_TO_TICKS(chunk));
            elapsed += chunk;
        }
    }

    void renderTone(float freqHz, uint32_t durationMs, bool richHarmonics = true) {
        if (stopFlag || muted) return;
        float amp = computeTargetAmplitude();
        if (amp <= 0.05f || freqHz <= 20.0f) return;

        const uint32_t samplePeriodUs = 20; // 50 kHz sample rate
        uint32_t totalUs = durationMs * 1000UL;
        uint32_t attackUs = 8000UL;         // 8ms raised-cosine clickless attack
        uint32_t releaseUs = 18000UL;       // 18ms raised-cosine clickless release
        if (attackUs + releaseUs > totalUs) {
            attackUs = totalUs / 3;
            releaseUs = totalUs / 3;
        }

        uint32_t startUs = micros();
        uint32_t nextUs = startUs;
        float phase = 0.0f;
        float phaseInc = freqHz * (samplePeriodUs * 1e-6f);
        ditherError = 0.0f;
        uint32_t iter = 0;

        while (true) {
            if (stopFlag || muted) {
                smoothAbortFadeToCenter();
                return;
            }
            // Refresh live amplitude occasionally in case user drags slider mid-sound
            if ((iter++ & 0x3FFU) == 0) {
                amp = computeTargetAmplitude();
                if (amp <= 0.05f) {
                    smoothAbortFadeToCenter();
                    return;
                }
            }

            uint32_t nowUs = micros();
            uint32_t elapsedUs = nowUs - startUs;
            if (elapsedUs >= totalUs) break;

            float env = 1.0f;
            if (elapsedUs < attackUs) {
                float p = (float)elapsedUs / (float)attackUs;
                env = 0.5f * (1.0f - cosf(M_PI * p));
            } else if ((totalUs - elapsedUs) < releaseUs) {
                float p = (float)(totalUs - elapsedUs) / (float)releaseUs;
                env = 0.5f * (1.0f - cosf(M_PI * p));
            }

            float progress = (float)elapsedUs / (float)totalUs;
            float sustainDecay = 1.0f - 0.35f * progress;
            env *= sustainDecay;

            float wave = fastSine(phase);
            if (richHarmonics && (freqHz * 3.0f < 10000.0f)) {
                float overtoneDecay = (1.0f - progress);
                float h2 = fastSine(phase * 2.0f) * (0.14f * overtoneDecay);
                float h3 = fastSine(phase * 3.0f) * (0.05f * overtoneDecay * overtoneDecay);
                wave = (wave * 0.85f) + h2 + h3;
            }

            float offset = wave * amp * env;
            lastSampleNorm = offset;
            float exactVal = 128.0f + offset + ditherError;
            int32_t q = (int32_t)lroundf(exactVal);
            if (q < 4)   q = 4;
            if (q > 251) q = 251;
            ditherError = exactVal - (float)q;

            writeDacFast((uint8_t)q);

            phase += phaseInc;
            if (phase >= 1.0f) phase -= 1.0f;

            nextUs += samplePeriodUs;
            int32_t waitUs = (int32_t)(nextUs - micros());
            if (waitUs > 0 && waitUs < 100) {
                delayMicroseconds((uint32_t)waitUs);
            } else if (waitUs <= -100) {
                nextUs = micros();
            }
        }
        lastSampleNorm = 0.0f;
        writeDacFast(128);
    }

    void renderGlide(float startHz, float endHz, uint32_t durationMs) {
        if (stopFlag || muted) return;
        float amp = computeTargetAmplitude();
        if (amp <= 0.05f) return;

        const uint32_t samplePeriodUs = 20; // 50 kHz sample rate
        uint32_t totalUs = durationMs * 1000UL;
        uint32_t fadeUs = 8000UL;
        if (fadeUs * 2 > totalUs) fadeUs = totalUs / 3;

        uint32_t startUs = micros();
        uint32_t nextUs = startUs;
        float phase = 0.0f;
        ditherError = 0.0f;
        uint32_t iter = 0;

        while (true) {
            if (stopFlag || muted) {
                smoothAbortFadeToCenter();
                return;
            }
            if ((iter++ & 0x3FFU) == 0) {
                amp = computeTargetAmplitude();
                if (amp <= 0.05f) {
                    smoothAbortFadeToCenter();
                    return;
                }
            }

            uint32_t nowUs = micros();
            uint32_t elapsedUs = nowUs - startUs;
            if (elapsedUs >= totalUs) break;

            float env = 1.0f;
            if (elapsedUs < fadeUs) {
                float p = (float)elapsedUs / (float)fadeUs;
                env = 0.5f * (1.0f - cosf(M_PI * p));
            } else if ((totalUs - elapsedUs) < fadeUs) {
                float p = (float)(totalUs - elapsedUs) / (float)fadeUs;
                env = 0.5f * (1.0f - cosf(M_PI * p));
            }

            float progress = (float)elapsedUs / (float)totalUs;
            float freq = startHz + (endHz - startHz) * progress;
            float wave = fastSine(phase);
            if (freq * 2.0f < 9000.0f) {
                wave = 0.88f * wave + 0.12f * fastSine(phase * 2.0f);
            }

            float offset = wave * amp * env;
            lastSampleNorm = offset;
            float exactVal = 128.0f + offset + ditherError;
            int32_t q = (int32_t)lroundf(exactVal);
            if (q < 4)   q = 4;
            if (q > 251) q = 251;
            ditherError = exactVal - (float)q;

            writeDacFast((uint8_t)q);

            phase += freq * (samplePeriodUs * 1e-6f);
            if (phase >= 1.0f) phase -= floorf(phase);

            nextUs += samplePeriodUs;
            int32_t waitUs = (int32_t)(nextUs - micros());
            if (waitUs > 0 && waitUs < 100) {
                delayMicroseconds((uint32_t)waitUs);
            } else if (waitUs <= -100) {
                nextUs = micros();
            }
        }
        lastSampleNorm = 0.0f;
        writeDacFast(128);
    }

    void executeSound(MayaSoundId id) {
        stopFlag = false;
        isPlayingFlag = true;
        switch (id) {
            case SND_BOOT:
                renderTone(523.25f, 85, true);  vTaskDelay(pdMS_TO_TICKS(2));
                renderTone(659.25f, 85, true);  vTaskDelay(pdMS_TO_TICKS(2));
                renderTone(783.99f, 85, true);  vTaskDelay(pdMS_TO_TICKS(2));
                renderTone(987.77f, 85, true);  vTaskDelay(pdMS_TO_TICKS(2));
                renderTone(1046.50f, 220, true);
                break;
            case SND_GREET:
                renderGlide(520.0f, 1040.0f, 85);
                pauseMs(18);
                renderGlide(1040.0f, 780.0f, 60);
                pauseMs(15);
                renderGlide(780.0f, 1380.0f, 115);
                break;
            case SND_COFFEE:
                renderTone(587.33f, 110, true); vTaskDelay(pdMS_TO_TICKS(2));
                renderTone(739.99f, 110, true); vTaskDelay(pdMS_TO_TICKS(2));
                renderTone(880.00f, 110, true); vTaskDelay(pdMS_TO_TICKS(2));
                renderTone(1174.66f, 220, true);
                pauseMs(45);
                renderTone(880.00f, 95, true);  vTaskDelay(pdMS_TO_TICKS(2));
                renderTone(1174.66f, 280, true);
                break;
            case SND_ZEN:
                renderTone(783.99f, 140, true); vTaskDelay(pdMS_TO_TICKS(2));
                renderTone(1174.66f, 340, true);
                break;
            case SND_R2: {
                const float notes[] = { 880.0f, 1174.6f, 987.7f, 1318.5f, 1046.5f, 1567.9f };
                for (int i = 0; i < 6 && !stopFlag; i++) {
                    renderTone(notes[i], 48, false);
                    vTaskDelay(pdMS_TO_TICKS(2));
                }
                renderGlide(1320.0f, 720.0f, 95);
                break;
            }
            case SND_MODE_COMPANION:
                renderGlide(540.0f, 880.0f, 95);
                break;
            case SND_MODE_SENTINEL:
                renderTone(783.99f, 75, true);
                pauseMs(30);
                renderTone(1174.66f, 135, true);
                break;
            case SND_SIREN:
                renderGlide(620.0f, 1480.0f, 210);
                vTaskDelay(pdMS_TO_TICKS(2));
                renderGlide(1480.0f, 620.0f, 210);
                break;
            case SND_PREVIEW_TICK:
                renderTone(880.0f, 55, true);
                break;
            default:
                break;
        }
        isPlayingFlag = false;
    }

    static void audioTaskThunk(void* param) {
        MayaAudio* self = static_cast<MayaAudio*>(param);
        MayaSoundId id = SND_NONE;
        while (true) {
            if (xQueueReceive(self->soundQueue, &id, portMAX_DELAY) == pdTRUE) {
                self->executeSound(id);
            }
        }
    }

    void enqueueSound(MayaSoundId id, bool highPriority = false) {
        if (muted || volumePct == 0) return;
        if (soundQueue == nullptr) return;
        if (highPriority) {
            xQueueReset(soundQueue);
        }
        xQueueSend(soundQueue, &id, 0);
    }

public:
    void begin() {
        for (int i = 0; i < 256; i++) {
            sineLUT[i] = sinf((2.0f * M_PI * (float)i) / 256.0f);
        }

        dac_oneshot_config_t cfg = {
            .chan_id = DAC_CHAN_0 // GPIO 25 is DAC_CHAN_0 on ESP32
        };
        if (dac_oneshot_new_channel(&cfg, &dacHandle) != ESP_OK) {
            dacHandle = nullptr;
        }
        writeDacFast(128);

        if (soundQueue == nullptr) {
            soundQueue = xQueueCreate(6, sizeof(MayaSoundId));
        }
        if (audioTaskHandle == nullptr && soundQueue != nullptr) {
            xTaskCreatePinnedToCore(audioTaskThunk, "maya_audio", 3072, this, 2, &audioTaskHandle, 1);
        }
    }

    void stopAll() {
        stopFlag = true;
        if (soundQueue != nullptr) {
            xQueueReset(soundQueue);
        }
        if (!isPlayingFlag) {
            writeDacFast(128);
        }
    }

    void setMuted(bool m) {
        muted = m;
        if (muted) {
            stopAll();
        }
    }
    bool isMuted() const { return muted; }

    void setVolume(uint8_t vol) {
        if (vol > 100) vol = 100;
        volumePct = vol;
        if (vol == 0) stopAll();
    }
    uint8_t getVolume() const { return volumePct; }

    void setGainMode(uint8_t mode) {
        if (mode <= 2) gainMode = (MayaGainMode)mode;
    }
    uint8_t getGainMode() const { return (uint8_t)gainMode; }
    bool isPlaying() const { return isPlayingFlag; }

    // Non-blocking sound queue triggers
    void playTone(float freqHz, uint32_t durationMs, bool richHarmonics = true) {
        (void)freqHz;
        (void)durationMs;
        (void)richHarmonics;
        enqueueSound(SND_PREVIEW_TICK);
    }
    void playPreviewTick()       { enqueueSound(SND_PREVIEW_TICK, true); }
    void playBootChime()         { enqueueSound(SND_BOOT); }
    void playGreetingChirp()     { enqueueSound(SND_GREET); }
    void playCoffeeReadyMelody() { enqueueSound(SND_COFFEE); }
    void playZenBell()           { enqueueSound(SND_ZEN); }
    void playR2Trill()           { enqueueSound(SND_R2); }
    void playModeSwitchBeep(MayaMode newMode) {
        enqueueSound((newMode == MODE_SENTINEL) ? SND_MODE_SENTINEL : SND_MODE_COMPANION, true);
    }
    void playIntruderSirenBurst() {
        enqueueSound(SND_SIREN, true);
    }
};
