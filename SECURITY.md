# Security & Privacy Policy

## Privacy Guarantees
- **Opt-In, HTTPS-Only Network**: `INTERNET` and `ACCESS_NETWORK_STATE` are used strictly when **Online Map & Address Lookup** is enabled in Settings to fetch Satellite/Street map tiles (Esri World Imagery / OpenStreetMap) and reverse-geocoded street addresses. Toggle it OFF anytime for 100% offline operation. Cleartext HTTP is disabled (`android:usesCleartextTraffic="false"`).
- **100% On-Device AI**: Scene classification (`geostamp_scene_ai.tflite` via LiteRT 1.4.1) and image enhancement (`libgeostamp_vision.so`) run entirely locally on your device — photos are never uploaded anywhere.
- **Zero Tracking or Ads**: No analytics, crash-reporting, telemetry, or advertising SDKs (`AD_ID` is blocked by CI).
- **Scoped Storage Only**: Zero legacy `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` permissions (enforced automatically via `aapt2` on every GitHub Actions build). Gallery imports use Android's system Photo Picker (`PickVisualMedia`).

## Binary & Runtime Hardening
- Built with **R8 Full Mode** obfuscation, resource shrinking, and stripped debug logging.
- All `arm64-v8a` native & LiteRT `.so` libraries are verified **16 KB (`2**14`) ELF page-size aligned** on every CI build for Android 15+.
- Includes a native C++17 integrity module (`libgeostamp_shield.so`) that verifies the APK v2/v3 signing certificate SHA-256 fingerprint directly from `base.apk` at launch.

## Reporting a Vulnerability
If you discover a security or privacy issue, please open a private security advisory or report it via [GitHub Issues](https://github.com/debnathsuman04/Silver-Potato/issues) with reproduction steps and device/Android version details.
