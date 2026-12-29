# Changelog

All notable changes to **GeoStamp** are documented here.

## [2.0.1] - 2026-12-29
### Fixed
- **Duplicate Plus Code Removed**: Auto-detects existing local/global Plus Codes returned by Android `Geocoder` before prepending a Plus Code.
- **Instant Full-Res Photo Save (~1s)**: Kept LiteRT on-device scene classification on full-res captures while keeping JPEG quality at 94 (~2–3 MB) and running heavy C++17 CLAHE/Lanczos-3 passes on Smart-KB target exports, plus added a live saving indicator on the Gallery thumbnail button.
- **Gimbal-Lock-Free Horizon Spirit Level**: Switched camera roll computation from `getOrientation()` to gravity/accelerometer `atan2(gx, gy)` remapped across portrait & landscape — snaps accurately to 0.0° green when held upright.
- **Portrait Live Title + Flag Fit**: Tuned portrait `LiveStampPill` typography and map width so `City, State, Country 🇮🇳` displays cleanly without truncation.
- **Welcome Subtitle Sync**: Updated splash status to `LITERT AI · GPS ENGINE READY`.

## [2.0.0] - 2026-12-29
### Added
- **On-Device LiteRT 1.4.1 AI Quality Engine**: Bundled 16 KB-aligned Google LiteRT runtime + `geostamp_scene_ai.tflite` neural network paired with an upgraded C++17 native vision engine (`libgeostamp_vision.so`: 16-feature perceptual extractor, 8×8 tile CLAHE-lite local shadow/contrast lift, separable Lanczos-3 resampling, and bilateral-gated edge clarity & flat-area micro-denoise) for razor-sharp low-KB and full-res exports.
- **Authentic Split Dual-Card Real Map GPS Strip**: Optional online **Satellite (Esri World Imagery)** and **Street (OpenStreetMap)** map tiles centered on exact `(lat, lon)` with LRU + disk caching and graceful **GPS Radar** offline fallback, paired with live blue compass FOV cone, sculpted red teardrop pin, **Bold City, State, Country + Flag**, 2-line **Full Reverse-Geocoded Address + Plus Code**, Coordinates, Weekday Timestamp, and Note — with 100% parity across clicked photos, live video, and imported gallery photos.
- **Full Portrait & Landscape Adaptive Camera UI**: Enabled `fullSensor` rotation with a dedicated landscape studio rail, bottom-left docked GPS card, real-time `targetRotation` on `ImageCapture` & `VideoCapture`, and rotation-remapped compass & horizon sensors.
- **Optional Internet Toggle & Full Manual Editability**: Toggle online maps & reverse geocoding ON/OFF anytime; every field (Title, Full Address, Lat/Lon, Altitude, Note, Date/Time, Map Layer, Export KB) remains 100% manually editable.
- **Studio UX Polish & Redesigned App Icon**: Bold adaptive viewfinder + GPS pin launcher icon, visual shutter blink + haptic feedback, real last-photo Gallery thumbnail, high-contrast shadow-cased horizon spirit level, actionable "Location OFF" banner + 1-tap GPS Refresh button, zero permission-screen flash, `navigationBarsPadding()` + `imePadding()` on all sheets, and auto-scroll to Custom KB input.

## [1.2.0] - 2026-12-29
### Added
- Compiled C++17 `libgeostamp_vision.so` Lanczos-3 resampling and Sobel complexity scoring.
- Upgraded animated reticle welcome overlay (`WelcomeOverlay.kt`) and Plus Code encoding.

## [1.1.0] - 2026-12-29
### Added
- **Smart Quality Target File-Size Export**: `Full`, `1 MB`, `500 KB`, `200 KB`, `100 KB`, or `Custom KB (50–10240)`.
- **Pro Camera & Field Tools**: 50 Hz indoor antibanding, Volume-key shutter, 3×3 grid, horizon spirit level, UTM coordinates, offline `geo:` QR code, batch 30-photo tagging, and 1-tap offline A4 PDF Site Report.

## [1.0.0] - 2026-12-28
### Added
- Initial offline GPS Camera release with Photo + live-stamped Video (`CameraX 1.4.2` + `OverlayEffect`), all-lens discovery, manual metadata override, WYSIWYG gallery photo import, and 16 KB page-aligned C++ NDK anti-tamper protection.
