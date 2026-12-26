# Meteora Music Beta

A separate Kotlin Multiplatform / Compose Multiplatform iOS port of the Android Meteora Music app.

- App name: **Meteora Music Beta**
- Bundle ID: `com.thomaswiebe.jellytune.beta`
- Codename: `beta`
- This project is intentionally separate from Meteora Music; it must not replace the original app.

## Status

The Android app's shared logic, screens, and iOS platform integration are ported to
Kotlin Multiplatform + Compose Multiplatform for iOS.

Verified on the iOS simulator: login against the test Jellyfin server, Home/library,
Search, Settings, Santa game, queue sheet, Restore queue, AVPlayer playback,
advancing timer, and automatic next-track playback.

## Development notes

- Run `./gradlew :shared:compileKotlinIosSimulatorArm64` to type-check the shared iOS code.
- Build the app with `xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug -sdk iphonesimulator`.
- Debug auto-login can be launched with `METEORA_SERVER`, `METEORA_USER`, and `METEORA_PASS` environment variables.
- The update/What's New feed mirrors the Android app (GitHub releases for `meteora-music-android`).
- iOS-specific integrations include AVPlayer playback, AVRoutePickerView, lock-screen metadata,
  remote transport controls, AVAudioSession interruption handling, and Keychain session storage.
