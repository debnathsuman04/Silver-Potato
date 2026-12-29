<p align="center">
  <img src="docs/banner.svg" alt="GeoStamp by SuPra Studios" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/debnathsuman04/Silver-Potato/releases/latest">
    <img src="https://img.shields.io/github/v/release/debnathsuman04/Silver-Potato?style=flat-square&color=E84A27&label=Release" alt="Latest Release" />
  </a>
  <a href="https://github.com/debnathsuman04/Silver-Potato/actions/workflows/build-apk.yml">
    <img src="https://github.com/debnathsuman04/Silver-Potato/actions/workflows/build-apk.yml/badge.svg" alt="CI Build" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026–35)-1E242D?style=flat-square&logo=android&logoColor=34D399" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.0%20%7C%20Compose-1E242D?style=flat-square&logo=kotlin&logoColor=A78BFA" alt="Kotlin 2.0" />
  <img src="https://img.shields.io/badge/Internet%20Permission-NONE-0F291E?style=flat-square&labelColor=1E242D&color=10B981" alt="Zero Internet" />
  <img src="https://img.shields.io/badge/16%20KB%20Page%20Size-Verified-1E242D?style=flat-square&color=3B82F6" alt="16 KB Page Size" />
</p>

<p align="center">
  <a href="https://github.com/debnathsuman04/Silver-Potato/releases/latest"><strong>Download Latest APK</strong></a>
  &nbsp;·&nbsp;
  <a href="CHANGELOG.md">Changelog</a>
  &nbsp;·&nbsp;
  <a href="SECURITY.md">Security Policy</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/debnathsuman04/Silver-Potato/issues">Report Issue</a>
</p>

---

**GeoStamp** is a privacy-hardened, 100% offline Android GPS camera and photo-tagging studio built by **SuPra Studios**. It combines full-resolution photography, live-stamped video, multi-lens support, manual metadata verification, gallery photo stamping, and perceptual file-size optimization—without requesting the `INTERNET` permission or bundling any ad/tracking SDKs.

## Core Capabilities

| Category | Features |
| :--- | :--- |
| **Camera & Quality** | Full-res `CAPTURE_MODE_MAXIMIZE_QUALITY` JPEG (98/100) or **Lossless PNG**, real-time stamped MP4 video (`CameraX 1.4.2` + `OverlayEffect`), **50 Hz indoor antibanding**, **Volume-key shutter**, **3×3 grid**, and live **horizon spirit level** |
| **Multi-Lens Engine** | Auto-discovers logical zoom stops (`0.5×`/`0.6×`, `1×`, `2×`, `3×`, `5×`), standalone physical rear lenses (Macro/Aux), and Front Selfie camera with persistent mid-video switching |
| **GPS & Metadata** | **Live GPS**, **Lock Fix**, or **Full Manual Override** for Latitude, Longitude, Altitude, Place Name (with offline recent chips), **Project / Site Note**, and custom Date & Time; supports **Decimal**, **DMS**, and surveyor **UTM** |
| **Stamp Layouts** | Iconic **Standard GPS Pill** (offline vector topo mini-map + teardrop pin + optional scannable offline `geo:` **QR code**), **Editorial Strip**, and **Compact Corner** |
| **Gallery Import & Reports** | Zero-permission Android Photo Picker with live WYSIWYG preview, 1-tap original EXIF loader, **batch tagging up to 30 photos**, and **1-tap offline A4 PDF Site Report** export (`Downloads/GeoStamp`) |
| **Smart File-Size Export** | Choose **Full**, **1 MB**, **500 KB**, **200 KB**, **100 KB**, or **Custom KB (50–10240)** in both Import Studio and the live GPS Verify sheet |

## Perceptual Smart-Quality Compression

Instead of crushing JPEG quality into blocky artifacts at 12 MP, `SmartImageCompressor` runs a 4-stage offline pipeline:

1. **Progressive Halving Downscale** — steps down cleanly to an optimal megapixel budget without aliasing or jagged edges.
2. **Noise-Gated Edge Clarity** — applies a fast 3×3 luminance unsharp mask with a noise floor so buildings, faces, and details stay sharp while flat skies/walls stay smooth and compressible.
3. **Post-Resize Vector Stamping** — renders the GPS card, mini-map, and QR code *after* resizing so text stays 100% pixel-sharp at any KB target.
4. **EXIF-Aware Quality Search** — binary-searches JPEG quality (`78–95` floor) while reserving EXIF headroom so the saved file stays cleanly under your target KB.

## Privacy & Security Architecture

| Hardening Layer | Implementation |
| :--- | :--- |
| **Network Isolation** | Zero `INTERNET` permission—enforced by an automated `aapt2` CI gate on every build |
| **Scoped Storage** | Zero legacy `READ_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES` permissions; uses Android Photo Picker & `MediaStore` |
| **Code Shrinking** | R8 Full Mode with custom obfuscation dictionary, stripped logs, and stripped Kotlin debug assertions |
| **Native Anti-Tamper** | 16 KB page-aligned C++17 NDK vault (`libgeostamp_shield.so`) with `RegisterNatives`, compile-time XOR strings, APK v2/v3 cert SHA-256 verification, and anti-debug/anti-hook checks |

<details>
<summary><strong>Project Structure &amp; Build Instructions</strong></summary>

```text
app/src/main/
├── cpp/
│   ├── CMakeLists.txt                # 16 KB ELF alignment & symbol stripping
│   └── geostamp_shield.cpp           # Native APK v2/v3 cert & runtime integrity
└── java/com/suprastudios/geostamp/
    ├── MainActivity.kt               # CameraX photo/video, lenses, sensors, volume shutter
    ├── camera/LensDiscovery.kt       # Logical & physical multi-lens discovery
    ├── location/OfflineLocationController.kt
    ├── model/                        # StampMetadata (Decimal/DMS/UTM), PrefsStore
    ├── security/ShieldBridge.kt      # JNI bridge
    ├── storage/
    │   ├── MediaStorageManager.kt    # MediaStore, EXIF 2.3, A4 PDF Site Report
    │   └── SmartImageCompressor.kt   # Offline perceptual KB-target engine
    ├── ui/                           # LiveStampPill, MetadataEditorSheet, ImportPhotoStudio, WelcomeOverlay
    └── watermark/StampRenderer.kt    # Vector GPS pill, offline mini-map & ZXing QR code
```

### GitHub Actions Signing Secrets (Optional)
CI auto-signs an installable release APK by default. To sign with your own permanent release keystore, add these 4 secrets under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

</details>

---

<p align="center">
  Built with precision by <strong>SuPra Studios</strong> · 100% Offline · Zero Telemetry
</p>
