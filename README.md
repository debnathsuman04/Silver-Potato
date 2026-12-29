<div align="center">

<img src="docs/banner.svg" alt="GeoStamp by SuPra Studios" width="100%" />

<br />

[![Android API 26+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![LiteRT 1.4.1](https://img.shields.io/badge/On--Device%20AI-LiteRT%201.4.1%20%2B%20C%2B%2B17-FF6F00?style=flat-square)](https://ai.google.dev/edge/litert)
[![16 KB Page Size](https://img.shields.io/badge/16%20KB%20ELF-Aligned-10B981?style=flat-square)](https://developer.android.com/guide/practices/page-sizes)
[![Zero Ads](https://img.shields.io/badge/Zero%20Ads-100%25%20Free-E84A27?style=flat-square)](#)

**Production-grade, ad-free, privacy-first Android GPS Camera & Field Tagging Studio by SuPra Studios.**

</div>

## Highlights (v2.0.0)

- **On-Device LiteRT 1.4.1 AI + C++17 Vision Engine**: Bundled 16 KB-aligned Google LiteRT runtime running `geostamp_scene_ai.tflite` alongside `libgeostamp_vision.so` (16-feature perceptual extractor, 8×8 tile CLAHE-lite local shadow/contrast lift, separable Lanczos-3 resampling, and bilateral-gated clarity & flat-area micro-denoise) — keeping low-KB exports (`100 KB`, `200 KB`, `500 KB`, `1 MB`, or `Custom KB`) and full-res photos tack-sharp.
- **Authentic Split Dual-Card Real Map GPS Strip (100% Parity)**: Left standalone rounded **Satellite (Esri World Imagery)** or **Street (OpenStreetMap)** map tile centered on exact `(lat, lon)` with live blue compass FOV cone & red teardrop pin (plus crisp offline **GPS Radar** fallback); right smoky glass card with **Bold City, State, Country + Flag**, **2-line Full Reverse-Geocoded Address + Plus Code**, **Decimal / DMS / UTM** coordinates, **Weekday Timestamp**, and **Note** — identical across live camera, clicked photos, live video, and imported gallery photos.
- **Optional Internet & 100% Manual Editability**: Toggle **Online Map & Address Lookup** ON/OFF anytime in Settings; every metadata field remains fully editable offline or online.
- **Full Portrait & Landscape Adaptive Camera UI**: `fullSensor` rotation with a dedicated landscape shutter rail, bottom-left docked GPS card, rotation-remapped compass & high-contrast horizon spirit level, all-lens discovery (`0.6×`, `1×`, `2×`, selfie + persistent mid-video switching), 50 Hz antibanding, and Volume-key shutter.
- **Field & Surveyor Toolkit**: WYSIWYG Gallery Photo Import with 1-tap original EXIF loader, **Batch GPS-Tag (up to 30 photos)**, offline scannable `geo:` **QR Code**, and **1-tap offline A4 PDF Site Report** export.
- **Security & Hardening**: R8 Full Mode obfuscation, 16 KB page-size aligned NDK 27 C++17 anti-tamper module (`libgeostamp_shield.so`), HTTPS-only (`usesCleartextTraffic="false"`), zero ad SDKs, and zero legacy storage permissions.

## Build & Release

GitHub Actions (`.github/workflows/build-apk.yml`) builds the signed release APK automatically on every push to `main`, audits scoped permissions, verifies the bundled `geostamp_scene_ai.tflite` model, and enforces **16 KB ELF alignment (`2**14`)** across all `arm64-v8a/*.so` libraries.
