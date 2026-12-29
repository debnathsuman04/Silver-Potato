# GeoStamp (v1.0.0)

Offline-first, zero-bloat, zero-`INTERNET` Android GPS Camera by SuPra Studios.

## Features
- **Photo + Real-Time Stamped Video** (CameraX `1.4.2` + `OverlayEffect` + `ExifInterface`).
- **All-Lens Switcher**: Auto-discovers logical zoom lenses (`0.5×`/`0.6×`, `1×`, `2×`, `3×`, `5×`) + backward-compatible physical auxiliary/macro lenses + Front Selfie camera (with persistent mid-video switching).
- **Standard GPS Camera Pill** (plus Editorial Strip & Compact Corner styles) with offline vector mini-map badge.
- **Full Manual Metadata Override**: Edit Latitude, Longitude, Altitude, Place Name (with offline recent-places chips), and Date & Time anytime—or lock live GPS.
- **Zero-Bloat Security**: R8 Full Mode + custom obfuscation dictionary + 16 KB page-aligned C++ NDK anti-tamper module (APK v2/v3 cert SHA-256 verification, encrypted strings, anti-debug & anti-hook checks).

## GitHub Actions Secrets (Optional for Signed Release)
Add these 4 repository secrets under **Settings -> Secrets and variables -> Actions**:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`
