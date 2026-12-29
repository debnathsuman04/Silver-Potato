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

// Separable Lanczos-3 resampling (ABGR_8888 Android Bitmap memory layout)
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

    // Horizontal pass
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

    // Vertical pass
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

// Sobel edge-density complexity analyzer (returns 0.0 = smooth, 1.0 = dense text/foliage)
float computeComplexityScore(const uint32_t* px, int w, int h) {
    if (w < 8 || h < 8) return 0.5f;
    int stepX = std::max(1, w / 240);
    int stepY = std::max(1, h / 240);
    int64_t edgeHits = 0;
    int64_t samples = 0;
    for (int y = 1; y < h - 1; y += stepY) {
        const uint32_t* rPrev = px + static_cast<size_t>(y - 1) * w;
        const uint32_t* rCurr = px + static_cast<size_t>(y) * w;
        const uint32_t* rNext = px + static_cast<size_t>(y + 1) * w;
        for (int x = 1; x < w - 1; x += stepX) {
            int gx = -lumaFromRgba(rPrev[x - 1]) + lumaFromRgba(rPrev[x + 1])
                     - 2 * lumaFromRgba(rCurr[x - 1]) + 2 * lumaFromRgba(rCurr[x + 1])
                     - lumaFromRgba(rNext[x - 1]) + lumaFromRgba(rNext[x + 1]);
            int gy = -lumaFromRgba(rPrev[x - 1]) - 2 * lumaFromRgba(rPrev[x]) - lumaFromRgba(rPrev[x + 1])
                     + lumaFromRgba(rNext[x - 1]) + 2 * lumaFromRgba(rNext[x]) + lumaFromRgba(rNext[x + 1]);
            int mag = std::abs(gx) + std::abs(gy);
            if (mag > 95) edgeHits++;
            samples++;
        }
    }
    if (samples == 0) return 0.5f;
    float ratio = static_cast<float>(edgeHits) / static_cast<float>(samples);
    return std::min(1.0f, ratio * 2.4f);
}

// Adaptive bilateral-gated edge clarity: smooths flat noise to save JPEG bits, sharpens real edges
void applyPerceptualEnhance(uint32_t* px, int w, int h, float complexity) {
    if (w < 16 || h < 16) return;
    std::vector<uint32_t> orig(px, px + static_cast<size_t>(w) * h);

    // Higher complexity (documents/text) gets slightly crisper edge boost; smooth scenes get gentler touch
    const float strength = 0.24f + 0.16f * complexity;
    const int noiseFloor = 6;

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
                int delta = static_cast<int>(std::lround(diff * strength));
                delta = std::max(-26, std::min(26, delta));
                uint32_t nr = clampU8(static_cast<float>(r + delta));
                uint32_t ng = clampU8(static_cast<float>(g + delta));
                uint32_t nb = clampU8(static_cast<float>(b + delta));
                px[row + x] = 0xFF000000u | (nb << 16) | (ng << 8) | nr;
            } else if (std::abs(diff) <= 3) {
                // Gentle flat-area micro-denoise saves JPEG bitrate without blurring edges
                int nr = (r * 3 + ((orig[row + x - 1] & 0xFFu) + (orig[row + x + 1] & 0xFFu)) / 2) >> 2;
                int ng = (g * 3 + (((orig[row + x - 1] >> 8) & 0xFFu) + ((orig[row + x + 1] >> 8) & 0xFFu)) / 2) >> 2;
                int nb = (b * 3 + (((orig[row + x - 1] >> 16) & 0xFFu) + ((orig[row + x + 1] >> 16) & 0xFFu)) / 2) >> 2;
                px[row + x] = 0xFF000000u | (static_cast<uint32_t>(nb) << 16) | (static_cast<uint32_t>(ng) << 8) | static_cast<uint32_t>(nr);
            }
        }
    }
}

} // namespace

extern "C" JNIEXPORT jfloat JNICALL
Java_com_suprastudios_geostamp_storage_VisionBridge_nativeProcessLanczosEnhance(
    JNIEnv* env,
    jobject /* thiz */,
    jobject srcBitmap,
    jobject dstBitmap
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

    float complexity = computeComplexityScore(dPtr, dstW, dstH);
    applyPerceptualEnhance(dPtr, dstW, dstH, complexity);

    AndroidBitmap_unlockPixels(env, dstBitmap);
    AndroidBitmap_unlockPixels(env, srcBitmap);
    return complexity;
}
