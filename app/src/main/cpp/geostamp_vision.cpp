#include <jni.h>
#include <android/bitmap.h>
#include <cmath>
#include <cstdint>
#include <vector>
#include <algorithm>

namespace {

constexpr float PI_F = 3.14159265358979323846f;

inline float sinc(float x) {
    if (std::fabs(x) < 1e-6f) return 1.0f;
    float px = PI_F * x;
    return std::sin(px) / px;
}

inline float lanczos3(float x) {
    float ax = std::fabs(x);
    if (ax >= 3.0f) return 0.0f;
    return sinc(ax) * sinc(ax / 3.0f);
}

inline uint8_t clampU8(float v) {
    if (v <= 0.0f) return 0;
    if (v >= 255.0f) return 255;
    return static_cast<uint8_t>(v + 0.5f);
}

inline int lumaFromRgba(uint32_t px) {
    int r = static_cast<int>(px & 0xFFu);
    int g = static_cast<int>((px >> 8) & 0xFFu);
    int b = static_cast<int>((px >> 16) & 0xFFu);
    return (r * 77 + g * 150 + b * 29) >> 8;
}

// Separable Lanczos-3 resampling (RGBA_8888 Android Bitmap memory layout)
void lanczos3Resize(
    const uint32_t* src, int srcW, int srcH,
    uint32_t* dst, int dstW, int dstH
) {
    std::vector<float> tmpR(static_cast<size_t>(dstW) * srcH);
    std::vector<float> tmpG(static_cast<size_t>(dstW) * srcH);
    std::vector<float> tmpB(static_cast<size_t>(dstW) * srcH);

    const float scaleX = static_cast<float>(srcW) / static_cast<float>(dstW);
    const float supportX = (scaleX > 1.0f) ? (3.0f * scaleX) : 3.0f;
    const float invScaleX = (scaleX > 1.0f) ? (1.0f / scaleX) : 1.0f;

    for (int y = 0; y < srcH; ++y) {
        const uint32_t* sRow = src + static_cast<size_t>(y) * srcW;
        const size_t tOff = static_cast<size_t>(y) * dstW;
        for (int x = 0; x < dstW; ++x) {
            float center = (x + 0.5f) * scaleX - 0.5f;
            int left = std::max(0, static_cast<int>(std::floor(center - supportX)));
            int right = std::min(srcW - 1, static_cast<int>(std::ceil(center + supportX)));
            float sumW = 0.0f, r = 0.0f, g = 0.0f, b = 0.0f;
            for (int sx = left; sx <= right; ++sx) {
                float w = lanczos3((sx - center) * invScaleX);
                uint32_t px = sRow[sx];
                r += static_cast<float>(px & 0xFFu) * w;
                g += static_cast<float>((px >> 8) & 0xFFu) * w;
                b += static_cast<float>((px >> 16) & 0xFFu) * w;
                sumW += w;
            }
            float inv = (sumW > 1e-6f) ? (1.0f / sumW) : 1.0f;
            tmpR[tOff + x] = r * inv;
            tmpG[tOff + x] = g * inv;
            tmpB[tOff + x] = b * inv;
        }
    }

    const float scaleY = static_cast<float>(srcH) / static_cast<float>(dstH);
    const float supportY = (scaleY > 1.0f) ? (3.0f * scaleY) : 3.0f;
    const float invScaleY = (scaleY > 1.0f) ? (1.0f / scaleY) : 1.0f;

    for (int y = 0; y < dstH; ++y) {
        float center = (y + 0.5f) * scaleY - 0.5f;
        int top = std::max(0, static_cast<int>(std::floor(center - supportY)));
        int bot = std::min(srcH - 1, static_cast<int>(std::ceil(center + supportY)));
        uint32_t* dRow = dst + static_cast<size_t>(y) * dstW;
        for (int x = 0; x < dstW; ++x) {
            float sumW = 0.0f, r = 0.0f, g = 0.0f, b = 0.0f;
            for (int sy = top; sy <= bot; ++sy) {
                float w = lanczos3((sy - center) * invScaleY);
                size_t idx = static_cast<size_t>(sy) * dstW + x;
                r += tmpR[idx] * w;
                g += tmpG[idx] * w;
                b += tmpB[idx] * w;
                sumW += w;
            }
            float inv = (sumW > 1e-6f) ? (1.0f / sumW) : 1.0f;
            uint32_t cr = clampU8(r * inv);
            uint32_t cg = clampU8(g * inv);
            uint32_t cb = clampU8(b * inv);
            dRow[x] = 0xFF000000u | (cb << 16) | (cg << 8) | cr;
        }
    }
}

// Fast 16-dimensional perceptual feature extractor for LiteRT Scene AI
void extractFeatures(const uint32_t* px, int w, int h, float targetKbHint, float out[16]) {
    for (int i = 0; i < 16; ++i) out[i] = 0.0f;
    if (w < 8 || h < 8) return;

    int stepX = std::max(1, w / 160);
    int stepY = std::max(1, h / 160);

    double sumL = 0.0, sumL2 = 0.0, sumSat = 0.0, sumFlatNoise = 0.0;
    int64_t samples = 0, shadows = 0, highlights = 0, edges = 0, bimodalEdges = 0, outdoorPx = 0, flatSamples = 0;
    int64_t hist[6] = {0, 0, 0, 0, 0, 0};

    for (int y = 1; y < h - 1; y += stepY) {
        const uint32_t* rPrev = px + static_cast<size_t>(y - 1) * w;
        const uint32_t* rCurr = px + static_cast<size_t>(y) * w;
        const uint32_t* rNext = px + static_cast<size_t>(y + 1) * w;
        for (int x = 1; x < w - 1; x += stepX) {
            uint32_t c = rCurr[x];
            int r = static_cast<int>(c & 0xFFu);
            int g = static_cast<int>((c >> 8) & 0xFFu);
            int b = static_cast<int>((c >> 16) & 0xFFu);
            int l = (r * 77 + g * 150 + b * 29) >> 8;

            sumL += l;
            sumL2 += static_cast<double>(l) * l;
            if (l < 45) shadows++;
            if (l > 215) highlights++;

            int bin = std::min(5, (l * 6) / 256);
            hist[bin]++;

            int maxC = std::max(r, std::max(g, b));
            int minC = std::min(r, std::min(g, b));
            float sat = (maxC > 0) ? (static_cast<float>(maxC - minC) / static_cast<float>(maxC)) : 0.0f;
            sumSat += sat;
            if ((g > r + 10 && g > b + 6) || (b > r + 14 && b > g + 4)) outdoorPx++;

            int lL = lumaFromRgba(rCurr[x - 1]);
            int lR = lumaFromRgba(rCurr[x + 1]);
            int lT = lumaFromRgba(rPrev[x]);
            int lB = lumaFromRgba(rNext[x]);
            int gx = std::abs(lR - lL);
            int gy = std::abs(lB - lT);
            int mag = gx + gy;
            if (mag > 42) {
                edges++;
                if (mag > 95 && sat < 0.22f) bimodalEdges++;
            } else {
                sumFlatNoise += static_cast<double>(mag);
                flatSamples++;
            }
            samples++;
        }
    }

    if (samples == 0) return;
    double invS = 1.0 / static_cast<double>(samples);
    double meanL = sumL * invS;
    double varL = std::max(0.0, sumL2 * invS - meanL * meanL);
    double stdL = std::sqrt(varL);

    out[0] = static_cast<float>(meanL / 255.0);
    out[1] = static_cast<float>(std::min(1.0, stdL / 90.0));
    out[2] = static_cast<float>(shadows * invS);
    out[3] = static_cast<float>(highlights * invS);
    out[4] = static_cast<float>(std::min(1.0, (edges * invS) * 2.6));
    out[5] = static_cast<float>(std::min(1.0, (bimodalEdges * invS) * 4.5));
    out[6] = static_cast<float>(sumSat * invS);
    out[7] = static_cast<float>(std::min(1.0, (outdoorPx * invS) * 1.8));
    out[8] = (flatSamples > 0)
        ? static_cast<float>(std::min(1.0, (sumFlatNoise / static_cast<double>(flatSamples)) / 18.0))
        : 0.0f;
    float agg = (targetKbHint > 0.0f) ? (1.0f - std::min(1.0f, targetKbHint / 1024.0f)) : 0.15f;
    out[9] = std::max(0.0f, std::min(1.0f, agg));
    for (int b = 0; b < 6; ++b) {
        out[10 + b] = static_cast<float>(hist[b] * invS);
    }
}

// Local adaptive shadow/midtone contrast enhancement (CLAHE-lite, 8x8 tile grid)
void applyLocalContrastLift(uint32_t* px, int w, int h, float claheStrength) {
    if (claheStrength <= 0.02f || w < 32 || h < 32) return;
    const int grid = 8;
    float tileMean[64];
    int tileCount[64];
    for (int i = 0; i < 64; ++i) { tileMean[i] = 0.0f; tileCount[i] = 0; }

    int stepX = std::max(1, w / 256);
    int stepY = std::max(1, h / 256);
    for (int y = 0; y < h; y += stepY) {
        int ty = std::min(grid - 1, (y * grid) / h);
        const uint32_t* row = px + static_cast<size_t>(y) * w;
        for (int x = 0; x < w; x += stepX) {
            int tx = std::min(grid - 1, (x * grid) / w);
            int idx = ty * grid + tx;
            tileMean[idx] += static_cast<float>(lumaFromRgba(row[x]));
            tileCount[idx]++;
        }
    }
    for (int i = 0; i < 64; ++i) {
        tileMean[i] = (tileCount[i] > 0) ? (tileMean[i] / static_cast<float>(tileCount[i])) : 128.0f;
    }

    const float strength = std::min(0.40f, claheStrength);
    for (int y = 0; y < h; ++y) {
        float fy = (static_cast<float>(y) + 0.5f) * static_cast<float>(grid) / static_cast<float>(h) - 0.5f;
        int y0 = std::max(0, std::min(grid - 1, static_cast<int>(std::floor(fy))));
        int y1 = std::min(grid - 1, y0 + 1);
        float wy = std::max(0.0f, std::min(1.0f, fy - static_cast<float>(y0)));
        uint32_t* row = px + static_cast<size_t>(y) * w;
        for (int x = 0; x < w; ++x) {
            float fx = (static_cast<float>(x) + 0.5f) * static_cast<float>(grid) / static_cast<float>(w) - 0.5f;
            int x0 = std::max(0, std::min(grid - 1, static_cast<int>(std::floor(fx))));
            int x1 = std::min(grid - 1, x0 + 1);
            float wx = std::max(0.0f, std::min(1.0f, fx - static_cast<float>(x0)));

            float m0 = tileMean[y0 * grid + x0] * (1.0f - wx) + tileMean[y0 * grid + x1] * wx;
            float m1 = tileMean[y1 * grid + x0] * (1.0f - wx) + tileMean[y1 * grid + x1] * wx;
            float localMean = m0 * (1.0f - wy) + m1 * wy;

            uint32_t c = row[x];
            int r = static_cast<int>(c & 0xFFu);
            int g = static_cast<int>((c >> 8) & 0xFFu);
            int b = static_cast<int>((c >> 16) & 0xFFu);
            float l = static_cast<float>((r * 77 + g * 150 + b * 29) >> 8);

            // Gentle shadow lift + local contrast around tile mean without clipping highlights
            float shadowLift = (localMean < 92.0f) ? ((92.0f - localMean) * 0.28f * strength) : 0.0f;
            float localBoost = (l - localMean) * (0.22f * strength);
            float delta = shadowLift + localBoost;
            if (l > 215.0f) delta *= (255.0f - l) / 40.0f;
            delta = std::max(-22.0f, std::min(28.0f, delta));

            uint32_t nr = clampU8(static_cast<float>(r) + delta);
            uint32_t ng = clampU8(static_cast<float>(g) + delta);
            uint32_t nb = clampU8(static_cast<float>(b) + delta);
            row[x] = 0xFF000000u | (nb << 16) | (ng << 8) | nr;
        }
    }
}

// AI-tuned bilateral-gated edge clarity & flat-area micro-denoise
void applyAiPerceptualEnhance(
    uint32_t* px, int w, int h,
    float clarityStrength,
    float denoiseStrength
) {
    if (w < 16 || h < 16) return;
    std::vector<uint32_t> orig(px, px + static_cast<size_t>(w) * h);

    const float cStr = std::max(0.08f, std::min(0.65f, clarityStrength));
    const float dStr = std::max(0.0f, std::min(0.55f, denoiseStrength));
    const int noiseFloor = (dStr > 0.28f) ? 8 : 6;
    const int flatCeil = (dStr > 0.28f) ? 6 : 4;

    for (int y = 1; y < h - 1; ++y) {
        const size_t row = static_cast<size_t>(y) * w;
        const size_t prevRow = row - w;
        const size_t nextRow = row + w;
        for (int x = 1; x < w - 1; ++x) {
            uint32_t c = orig[row + x];
            int r = static_cast<int>(c & 0xFFu);
            int g = static_cast<int>((c >> 8) & 0xFFu);
            int b = static_cast<int>((c >> 16) & 0xFFu);
            int lC = (r * 77 + g * 150 + b * 29) >> 8;

            int lT = lumaFromRgba(orig[prevRow + x]);
            int lB = lumaFromRgba(orig[nextRow + x]);
            int lL = lumaFromRgba(orig[row + x - 1]);
            int lR = lumaFromRgba(orig[row + x + 1]);
            int blur = (lC * 4 + lT + lB + lL + lR) >> 3;
            int diff = lC - blur;

            if (std::abs(diff) >= noiseFloor) {
                int delta = static_cast<int>(std::lround(diff * cStr));
                delta = std::max(-30, std::min(30, delta));
                uint32_t nr = clampU8(static_cast<float>(r + delta));
                uint32_t ng = clampU8(static_cast<float>(g + delta));
                uint32_t nb = clampU8(static_cast<float>(b + delta));
                px[row + x] = 0xFF000000u | (nb << 16) | (ng << 8) | nr;
            } else if (dStr > 0.04f && std::abs(diff) <= flatCeil) {
                // Smooths sensor grain in flat walls/skies -> massive JPEG clarity gain at low KB
                int avgR = (static_cast<int>(orig[row + x - 1] & 0xFFu) + static_cast<int>(orig[row + x + 1] & 0xFFu) +
                            static_cast<int>(orig[prevRow + x] & 0xFFu) + static_cast<int>(orig[nextRow + x] & 0xFFu)) >> 2;
                int avgG = (static_cast<int>((orig[row + x - 1] >> 8) & 0xFFu) + static_cast<int>((orig[row + x + 1] >> 8) & 0xFFu) +
                            static_cast<int>((orig[prevRow + x] >> 8) & 0xFFu) + static_cast<int>((orig[nextRow + x] >> 8) & 0xFFu)) >> 2;
                int avgB = (static_cast<int>((orig[row + x - 1] >> 16) & 0xFFu) + static_cast<int>((orig[row + x + 1] >> 16) & 0xFFu) +
                            static_cast<int>((orig[prevRow + x] >> 16) & 0xFFu) + static_cast<int>((orig[nextRow + x] >> 16) & 0xFFu)) >> 2;
                uint32_t nr = clampU8(r * (1.0f - dStr) + avgR * dStr);
                uint32_t ng = clampU8(g * (1.0f - dStr) + avgG * dStr);
                uint32_t nb = clampU8(b * (1.0f - dStr) + avgB * dStr);
                px[row + x] = 0xFF000000u | (nb << 16) | (ng << 8) | nr;
            }
        }
    }
}

} // namespace

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_suprastudios_geostamp_storage_VisionBridge_nativeExtractSceneFeatures(
    JNIEnv* env,
    jobject /* thiz */,
    jobject srcBitmap,
    jfloat targetKbHint
) {
    AndroidBitmapInfo srcInfo{};
    if (AndroidBitmap_getInfo(env, srcBitmap, &srcInfo) < 0 ||
        srcInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        return nullptr;
    }
    void* srcPixels = nullptr;
    if (AndroidBitmap_lockPixels(env, srcBitmap, &srcPixels) < 0) return nullptr;

    float feats[16];
    extractFeatures(
        reinterpret_cast<const uint32_t*>(srcPixels),
        static_cast<int>(srcInfo.width),
        static_cast<int>(srcInfo.height),
        targetKbHint,
        feats
    );
    AndroidBitmap_unlockPixels(env, srcBitmap);

    jfloatArray out = env->NewFloatArray(16);
    if (out != nullptr) {
        env->SetFloatArrayRegion(out, 0, 16, feats);
    }
    return out;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_suprastudios_geostamp_storage_VisionBridge_nativeProcessAiEnhance(
    JNIEnv* env,
    jobject /* thiz */,
    jobject srcBitmap,
    jobject dstBitmap,
    jfloat clarityStrength,
    jfloat claheStrength,
    jfloat denoiseStrength
) {
    AndroidBitmapInfo srcInfo{}, dstInfo{};
    if (AndroidBitmap_getInfo(env, srcBitmap, &srcInfo) < 0 ||
        AndroidBitmap_getInfo(env, dstBitmap, &dstInfo) < 0) {
        return -1.0f;
    }
    if (srcInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        dstInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        return -1.0f;
    }

    void* srcPixels = nullptr;
    void* dstPixels = nullptr;
    if (AndroidBitmap_lockPixels(env, srcBitmap, &srcPixels) < 0) return -1.0f;
    if (AndroidBitmap_lockPixels(env, dstBitmap, &dstPixels) < 0) {
        AndroidBitmap_unlockPixels(env, srcBitmap);
        return -1.0f;
    }

    const int srcW = static_cast<int>(srcInfo.width);
    const int srcH = static_cast<int>(srcInfo.height);
    const int dstW = static_cast<int>(dstInfo.width);
    const int dstH = static_cast<int>(dstInfo.height);

    auto* sPtr = reinterpret_cast<const uint32_t*>(srcPixels);
    auto* dPtr = reinterpret_cast<uint32_t*>(dstPixels);

    if (srcW == dstW && srcH == dstH) {
        std::copy(sPtr, sPtr + static_cast<size_t>(srcW) * srcH, dPtr);
    } else {
        lanczos3Resize(sPtr, srcW, srcH, dPtr, dstW, dstH);
    }

    applyLocalContrastLift(dPtr, dstW, dstH, claheStrength);
    applyAiPerceptualEnhance(dPtr, dstW, dstH, clarityStrength, denoiseStrength);

    AndroidBitmap_unlockPixels(env, dstBitmap);
    AndroidBitmap_unlockPixels(env, srcBitmap);
    return 1.0f;
}
