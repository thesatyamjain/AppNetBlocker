# AppNet Blocker

Android app (Kotlin, Material 3) to block or allow internet access per app without root, while keeping the device's internet active for all other apps.

## How it works

Uses Android's built-in `VpnService` as a local loopback firewall:
- Only apps toggled **ON** in the list are routed into the local TUN interface via `VpnService.Builder.addAllowedApplication(packageName)`, where their packets are dropped.
- All other apps bypass the VPN and continue using Wi-Fi / mobile data normally.
- When no apps are blocked, the VPN service stops automatically.

## Build & Run

1. Open `AppNetBlocker` in **Android Studio** (or build with JDK 17 + Gradle 8.9+).
2. Sync Gradle and run on an Android device or emulator (API 26+).
3. Toggle any app to block its internet and accept the one-time Android VPN permission prompt.
