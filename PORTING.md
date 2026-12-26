# Meteora Music Beta — porting plan

Separate KMP iOS port of the Android app (`meteora-music-android`).

- Bundle ID: `com.thomaswiebe.jellytune.beta`
- Display name: **Meteora Music Beta**
- Codename: `beta`
- Do not replace the original Meteora Music app or modify the existing repos.

## Status

- [x] New Compose Multiplatform iOS/Android project scaffold
- [x] Distinct app name and bundle ID
- [x] iOS Kotlin compilation succeeds
- [x] Shared Jellyfin models (`commonMain`)
- [x] Shared Jellyfin client (Ktor, commonMain)
- [x] Shared LibraryStore
- [x] Shared SessionStore (Keychain persistence on iOS)
- [x] Playback snapshot model/validation/store
- [x] Lyrics parser/cache and Fmt time formatter
- [x] Player controller/state (shared PlaybackEngine abstraction)
- [x] iOS AVPlayer-based PlaybackEngine implementation
- [x] Shared PlaybackReporter (KMP clock/Random)
- [x] Shared Android theme + AppBackground (Compose Multiplatform)
- [x] Shared Navigation, Snowfall, SantaGameLogic, Components, QueueMenu/QueueFeedback
- [x] Shared library screens: Home, Albums, Artists, Songs, Search, Album/Artist detail
- [x] Shared QueueSheet, SantaGameDialog, HolidayGreeting
- [x] Shared NowPlayingScreen UI (iOS playback engine + native audio-output picker)
- [x] Shared SettingsScreen and update dialogs
- [x] Shared LoginScreen + DebugLogin model
- [x] Main app root/navigation host wiring and replace template App screen
- [x] Shared Santa minigame, snowfall, What’s New, update flow
- [x] Shared AppSettings preferences with iOS NSUserDefaults actual
- [x] Session/credential persistence (Keychain)
- [x] iOS AVPlayer playback engine, settings, remote images, NSUserDefaults storage
- [x] LaunchSplash + root launch flow (splash, holiday greeting, UpdateHost)
- [x] iOS native audio-output picker (AVRoutePickerView)
- [x] iOS lock-screen / Control Center playback controls
- [x] Keychain-backed credential persistence (multiplatform-settings)
- [x] Runtime login, Home/library load, Restore queue, Now Playing navigation
- [x] End-to-end playback: restore queue, advancing timer, Pause icon, automatic next-track
- [x] iOS audio interruption/route-change handling
- [x] Runtime verification of Search (query “aurora” → 1 album + 5 songs)
- [x] Runtime verification: Settings page, Santa game dialog, QueueSheet/queue next

## Toolchain

Kotlin 2.0.21, Compose Multiplatform 1.7.3, AGP 8.7.3, Gradle 8.14.9.
