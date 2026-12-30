# Changelog

## [0.4.0] - 2026-12-30

### Changed
- Redesigned app UI in Apple HIG style: iOS grouped backgrounds (`#F2F2F7` light / `#000000` OLED dark), grouped rounded list container with 0.5dp inset hairline dividers, `12dp` search bar, iOS System Blue/Red semantic accents, and iOS-styled switches.

## [0.3.2] - 2026-12-30

### Changed
- Redesigned app icon (`ic_launcher_background`, `ic_launcher_foreground`) using Apple HIG design language: luminous iOS blue vertical gradient backdrop, pure white sculpted SF-style shield, and crisp `wifi.slash` glyph with iOS System Red accent.

## [0.3.1] - 2026-12-30

### Changed
- Redesigned adaptive app logo (`ic_launcher_background`, `ic_launcher_foreground`) with a two-tone sculpted shield, sky-cyan gradient border, radial backdrop glow, and a high-contrast red block badge.

## [0.3.0] - 2026-12-30

### Added
- Quick Settings Tile (`FirewallTileService`) to pause/resume all app blocking in one tap from the notification shade.
- Pause / Resume button in the status card so you can temporarily allow internet without losing your blocked app list.
- Live download progress bar dialog during in-app OTA updates.
- Current app version displayed in the toolbar subtitle.

## [0.2.2] - 2026-12-30

### Changed
- Upgraded adaptive launcher logo (`ic_launcher_background`, `ic_launcher_foreground`) with concentric depth rings, inner shield bevel, and crisp cutout-halo block slash inside the 66dp safe zone.

## [0.2.1] - 2026-12-30

### Changed
- Upgraded Material 3 DayNight UI with semantic status card (`colorErrorContainer` when blocking), pill-shaped search bar with clear button, `Blocked only` & `System apps` filter chips, and per-row `Internet blocked` status indicator.

## [0.2.0] - 2026-12-30

### Added
- In-app OTA updater (`OtaUpdater`) checking GitHub Releases (`releases/latest`), downloading the APK, and launching the Android package installer via `FileProvider`.
- Toolbar `Update` action and automatic update check on launch.

### Fixed
- Persistent release signing via GitHub Secrets (`SIGNING_KEY_BASE64`) so future OTA updates install cleanly without package signature conflicts.

## [0.1.1] - 2026-12-30

### Added
- Custom adaptive app launcher logo (`ic_launcher`, `ic_launcher_round`) and status notification icon (`ic_stat_blocker`).

## [0.1.0] - 2026-12-30

### Added
- Initial Android app (`AppNetBlocker`) with per-app internet blocking via `VpnService` (`NetBlockerVpnService`), `SharedPreferences` persistence (`BlockedAppsStore`), Material 3 app list UI with search and system-app filter (`MainActivity`), and unit tests (`BlockedAppsStoreTest`).
- Added IPv4/IPv6 DNS blackhole servers in `NetBlockerVpnService` and `BootReceiver` to restore blocking automatically after device reboot.
