# Meteora Music Mobile

> **⚠️ Very early beta testing — not ready for use.**
>
> Meteora Music Mobile is an experimental work in progress. Expect missing
> features, rough edges, and bugs. For a stable app today, use
> **[Meteora Music iOS](https://github.com/L3TY0UF4DE/meteora-music-ios)** or
> **[Meteora Music Android](https://github.com/L3TY0UF4DE/meteora-music-android)**.

## About this project

Meteora Music Mobile is the unified home for both builds:

- **iOS** — the Kotlin Multiplatform / Compose Multiplatform project at the
  repository root (`shared/`, `iosApp/`)
- **Android** — the Meteora Music Android source in [`android/`](android/)

The iOS build is based on the Android build in an attempt to combine both apps
into a shared codebase, making development easier and the experience more
unified across platforms. The old **Meteora Music Android** GitHub repository is
archived; its source has been moved into [`android/`](android/). It is the same
project continuing under a new unified name and platform.

The current iOS app is codenamed **Beta** and appears on-device as
**Meteora Music Beta**. It uses its own bundle ID
(`com.thomaswiebe.jellytune.beta`), so it can be installed alongside the stable
Meteora Music app.

## Help test the Beta

If you would like to help test Meteora Music Mobile, thank you! Please try the
app and **report any bugs you can find** by opening a GitHub issue:

**[Report a bug on GitHub →](https://github.com/L3TY0UF4DE/meteora-music-mobile/issues)**

Helpful reports include what you did, what you expected, what happened instead,
your iPhone/iOS version, and a screenshot or screen recording when possible.

## Building for iOS

### Requirements

- macOS with Xcode (the current build was verified with Xcode 27.3)
- JDK 21
- Android SDK platform 34 — the shared Gradle module still has its Android
  target while both codebases are being combined
- An Apple development team for running on a physical iPhone

### 1. Clone the repository

```sh
git clone https://github.com/L3TY0UF4DE/meteora-music-mobile.git
cd meteora-music-mobile
```

### 2. Set up the toolchain

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@21   # example: Apple silicon Homebrew
export ANDROID_HOME="$HOME/Library/Android/sdk"
export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer
export PATH="$JAVA_HOME/bin:$PATH"
```

### 3. Compile the shared iOS code

```sh
./gradlew :shared:compileKotlinIosSimulatorArm64
```

### 4. Run in the iOS Simulator

Open the Xcode project, select the **iosApp** scheme and an iPhone simulator,
then press Run:

```sh
open iosApp/iosApp.xcodeproj
```

Or build it from the command line:

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -configuration Debug -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath build/ios-derived build
```

### 5. Build for a physical iPhone

Edit [iosApp/Configuration/Config.xcconfig](iosApp/Configuration/Config.xcconfig)
and set `TEAM_ID` to your Apple developer team. Change `BUNDLE_ID` if your team
needs a different one. You can then select your iPhone in Xcode and press Run.

For a command-line device build, connect and unlock the iPhone, then run:

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -configuration Debug -destination 'platform=iOS,id=<UDID>' \
  -derivedDataPath build/device -allowProvisioningUpdates \
  OTHER_SWIFT_FLAGS=-disable-sandbox build

xcrun devicectl device install app --device <UDID> \
  "build/device/Build/Products/Debug-iphoneos/Meteora Music Beta.app"

xcrun devicectl device process launch --device <UDID> --terminate-existing \
  com.thomaswiebe.jellytune.beta
```

On first launch, allow **Local Network** access when iOS asks — it is needed to
reach a Jellyfin server on your LAN. The app connects to your Jellyfin server at
sign-in.

## Building for Android

The Meteora Music Android source is the standalone Gradle project in
[`android/`](android/). From the repository root:

```sh
cd android
./gradlew :app:assembleDebug
```

The APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.
See [`android/README.md`](android/README.md) for the Android project details.

## Current state

The Beta includes the shared Jellyfin client, library and session state, queue
and queue-restore support, AVPlayer playback, lock-screen/Control Center
controls, Search, Settings, the What’s New/update flow, snowfall, and the Santa
minigame. Core flows have been exercised in the iOS Simulator.

The [`android/`](android/) folder contains the same Meteora Music Android
source that produced the existing `Meteora.Music.1.6.3.apk` Android release.

The update check currently uses the Android GitHub release feed, and the app is
not yet ready for general use. Bug reports are very welcome while this project
is in beta.
