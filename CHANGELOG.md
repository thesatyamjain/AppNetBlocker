# Changelog

## [0.1.0] - 2026-12-30

### Added
- Initial Android app (`AppNetBlocker`) with per-app internet blocking via `VpnService` (`NetBlockerVpnService`), `SharedPreferences` persistence (`BlockedAppsStore`), Material 3 app list UI with search and system-app filter (`MainActivity`), and unit tests (`BlockedAppsStoreTest`).
- Added IPv4/IPv6 DNS blackhole servers in `NetBlockerVpnService` and `BootReceiver` to restore blocking automatically after device reboot.
