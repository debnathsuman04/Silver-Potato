# Changelog

All notable changes to **GeoStamp** are documented here.

## [1.1.0] - 2026-12-29
### Added
- **Smart Quality Target File-Size Export**: Choose `Full`, `1 MB`, `500 KB`, `200 KB`, `100 KB`, or `Custom KB (50–10240)` in both Import Photo Studio and the live GPS Verify sheet, powered by `SmartImageCompressor`.
- **Pro Camera Upgrades**: `HIGHEST_AVAILABLE_STRATEGY` + `CAPTURE_MODE_MAXIMIZE_QUALITY`, optional Lossless PNG export, 50 Hz indoor LED antibanding, hardware Volume-Up/Down shutter, 3×3 rule-of-thirds grid, and live precision horizon spirit level.
- **Surveyor & Field Tools**: Offline WGS84 → **UTM** coordinates, scannable offline `geo:` **QR code** inside the Standard GPS Pill, **Project / Site Note** field, **batch tagging up to 30 photos**, and **1-tap offline A4 PDF Site Report** export.

### Fixed
- Resolved Kotlin release compilation issues in `OfflineLocationController`, `StampModels`, and `MetadataEditorSheet`.
- Guarded hardware volume-button shutter against key-hold repeats and fixed gallery viewer MIME selection across Photo/Video switches.
- Added sequential suffixes (`_01`–`_30`) to prevent filename collisions during batch imports.

## [1.0.0] - 2026-12-28
### Added
- Initial offline GPS Camera release with Photo + live-stamped Video (`CameraX 1.4.2` + `OverlayEffect`), all-lens discovery, Standard GPS Pill with offline vector mini-map, manual GPS/Place/Date-Time override, WYSIWYG gallery photo import, Swiss geometric icon, reticle-lock welcome animation, and 16 KB page-aligned C++ NDK anti-tamper protection.
