# Security & Privacy Policy

## Privacy Guarantees
- **Zero Network Access**: GeoStamp does not declare `android.permission.INTERNET` or `ACCESS_NETWORK_STATE`. Every GitHub Actions build runs an automated `aapt2` check that fails the build if `INTERNET` is ever introduced.
- **Zero Tracking or Ads**: No analytics, crash-reporting, or advertising SDKs are included.
- **Zero Broad Storage Access**: Gallery imports use the system Android Photo Picker (`PickVisualMedia`), granting access only to the specific photos you choose.

## Binary & Runtime Hardening
- Built with R8 Full Mode obfuscation and stripped logging.
- Includes a 16 KB page-aligned native C++17 integrity module (`libgeostamp_shield.so`) that verifies the APK v2/v3 signing certificate SHA-256 fingerprint at launch.

## Reporting a Vulnerability
If you discover a security or privacy issue, please open a private security advisory or report it via [GitHub Issues](https://github.com/debnathsuman04/Silver-Potato/issues) with reproduction steps and device/Android version details.
