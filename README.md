<div align="center">

<img src="docs/banner.svg?v=2" alt="GeoStamp — Android GPS Camera & Field Tagging Studio" width="100%" />

<br />
<br />

<a href="https://github.com/debnathsuman04/Silver-Potato/releases/latest">
  <img src="https://img.shields.io/badge/DOWNLOAD_APK-v2.0.1-E84A27?style=for-the-badge&logo=android&logoColor=white" alt="Download GeoStamp v2.0.1 APK" />
</a>
<a href="https://github.com/debnathsuman04/Silver-Potato/actions">
  <img src="https://img.shields.io/github/actions/workflow/status/debnathsuman04/Silver-Potato/build-apk.yml?style=for-the-badge&label=CI%20BUILD&logo=githubactions&logoColor=white" alt="CI Build Status" />
</a>
<img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026–35)-16A34A?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
<img src="https://img.shields.io/badge/LiteRT_1.4.1-AI_+_C++17-2563EB?style=for-the-badge" alt="LiteRT 1.4.1 AI + C++17" />
<img src="https://img.shields.io/badge/16_KB_ELF-Aligned-0F766E?style=for-the-badge" alt="16 KB Page-Size Aligned" />
<img src="https://img.shields.io/badge/Ads_&_Trackers-ZERO-111827?style=for-the-badge" alt="Zero Ads" />

<br />
<br />

**Production-grade, ad-free, privacy-first Android GPS Camera & Field Tagging Studio by SuPra Studios.**  
Real satellite & street map overlays, on-device LiteRT neural scene AI, native C++17 perceptual compression, full landscape UI, and 100% visual parity across live camera, video, and imported gallery photos.

[Download Latest APK](https://github.com/debnathsuman04/Silver-Potato/releases/latest) · [Features](#-core-features) · [Stamp Parity](#-100-stamp-parity) · [AI & Vision Engine](#-on-device-ai--c17-vision-engine) · [Security](#-privacy--security-hardening) · [Changelog](CHANGELOG.md)

</div>

<br />

## ✨ Core Features

| Capability | What GeoStamp Delivers |
| :--- | :--- |
| **Authentic Split Dual-Card GPS Strip** | Standalone rounded **Satellite** (Esri World Imagery) or **Street** (OpenStreetMap) tile centered on exact `(lat, lon)` with live blue compass FOV cone and sculpted red teardrop pin — paired with a smoky glass telemetry card (City/State/Country + flag, 2-line address, Plus Code, Lat/Long/DMS/UTM, weekday timestamp, and custom Note). |
| **Optional Internet, 100% Editable** | Toggle **Online Map & Address Lookup** ON or OFF anytime in Settings. Works 100% offline with a crisp dark GPS Radar fallback, and every single field (place title, street address, coordinates, altitude, date/time, note) is manually editable. |
| **Full Portrait & Landscape Studio UI** | True `fullSensor` rotation with a dedicated right-hand landscape shutter rail, bottom-left docked GPS strip, rotation-remapped compass bearing, and a gimbal-lock-free gravity horizon spirit level. |
| **Multi-Lens & Pro Camera Controls** | Automatic rear lens discovery (`0.6×`, `1×`, `2×`, `3×`, `5×`, aux lenses) + front selfie camera, persistent mid-video lens switching, 50 Hz indoor LED antibanding, pinch-to-zoom, tap-to-focus/meter, and hardware Volume-key shutter. |
| **Field & Surveyor Toolkit** | WYSIWYG **Gallery Photo Import** with 1-tap original EXIF loader, **Batch GPS-Tag** (up to 30 photos), **1-tap Offline A4 PDF Site Report**, offline scannable `geo:` QR Code, lossless PNG option, and optional unstamped clean original copy. |

<br />

## 🎯 100% Stamp Parity

GeoStamp uses a single shared rendering pipeline (`StampRenderer` + `OnlineGeoHelper` tile cache) so every surface produces the exact same crisp overlay:

| Surface | Satellite / Street Map Tile | Compass Cone & Pin | Full Address + Plus Code | Custom Notes & QR | EXIF GPS / Date |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **Live Camera Viewfinder** | ✅ | ✅ | ✅ | ✅ | — |
| **Captured Photos (Full Res & Smart-KB)** | ✅ | ✅ | ✅ | ✅ | ✅ |
| **Recorded Videos (Live Overlay)** | ✅ | ✅ | ✅ | ✅ | ✅ |
| **Imported Gallery Photos (Single & Batch)** | ✅ | ✅ | ✅ | ✅ | ✅ |

<br />

## 🧠 On-Device AI & C++17 Vision Engine

- **LiteRT 1.4.1 Neural Runtime**: Runs the bundled `geostamp_scene_ai.tflite` model directly on-device (16 KB page-size aligned for Android 15+) on 16 C++-extracted visual features to classify scenes (**Document**, **Low-Light**, **Outdoor**, **Standard**) in `< 15 ms`.
- **Native C++17 Vision (`libgeostamp_vision.so`)**: Separable **Lanczos-3** resampling, 8×8 tile **CLAHE-lite** local shadow/contrast lift, and bilateral-gated edge clarity & flat-area micro-denoise.
- **Smart-KB Target Sizing**: Pick **Full Res**, **1 MB**, **500 KB**, **200 KB**, **100 KB**, or any **Custom KB** limit (50–10,240 KB). GeoStamp resizes and enhances the photo first, then draws the vector GPS card at the final resolution so map details and text stay razor-sharp even at 100 KB.

<br />

## 🔒 Privacy & Security Hardening

| Layer | Implementation |
| :--- | :--- |
| **Zero Ads / Zero Tracking** | No ad SDKs, no analytics, no `AD_ID`, no telemetry, no account login. |
| **Scoped Storage Only** | Zero legacy `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` permissions — verified automatically on every CI build via `aapt2`. |
| **HTTPS-Only Network** | `android:usesCleartextTraffic="false"`. Network is used solely for opt-in map tiles and reverse geocoding. |
| **Native Integrity Shield** | `libgeostamp_shield.so` (NDK 27, C++17, 16 KB ELF aligned) verifies the APK v2/v3 signing certificate SHA-256 directly from `base.apk` at launch. |
| **R8 Full Mode** | Aggressive shrinking, obfuscation, and log stripping with strict JNI keep rules for LiteRT and native bridges. |

See [SECURITY.md](SECURITY.md) for the full security policy and verification details.

<br />

## 📲 Installation

1. Open the [**Latest Release (v2.0.1)**](https://github.com/debnathsuman04/Silver-Potato/releases/latest) and download the signed `.apk`.
2. Install on any **Android 8.0 – 15+** device (`arm64-v8a` / `armeabi-v7a`).
3. Grant **Camera** and **Location** permissions when prompted (and **Microphone** if recording video with audio).

<details>
<summary><strong>🛠️ Build from Source & CI Pipeline Details</strong></summary>

<br />

- **Toolchain**: Kotlin `2.0.21` · Gradle `8.11.1` · AGP `8.7.3` · Compile/Target SDK `35` · Min SDK `26` · CameraX `1.4.2` · NDK `27.2.12479018` · LiteRT `1.4.1`
- **Automated CI Gate** (`.github/workflows/build-apk.yml`): Every push to `main` compiles the R8-hardened Release APK, verifies scoped permissions (`aapt2`), checks `assets/geostamp_scene_ai.tflite`, and validates **16 KB (`2**14`) ELF alignment** across every `arm64-v8a/*.so` library via `llvm-objdump`.
- **Permanent Release Signing**: Configure `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` in repository secrets to sign every release with your permanent certificate and bake its SHA-256 fingerprint into `libgeostamp_shield.so`.

</details>

<br />

<div align="center">
  <sub>Built with precision by <strong>SuPra Studios</strong> · Ad-Free &amp; Privacy-First</sub>
</div>
