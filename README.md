# Notification History (Android)

An offline-first Android app built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room (FTS4)**, and `NotificationListenerService` to track and search your notification history privately on-device.

## Features

- **Full Lifecycle Tracking**: Captures `POSTED`, `UPDATED`, `DISMISSED`, and app-recalled (`DELETED`) notifications with removal reasons.
- **Rich Content**: Extracts titles, expanded text (`EXTRA_BIG_TEXT`), inbox lines, `MessagingStyle` conversations, and notification action labels.
- **Fast Search & Filters**: Room FTS4 full-text prefix search, event-type chips, date presets + custom `DateRangePicker`, app filter chips/picker, pinned-only filter, and ongoing-notification hiding.
- **Detail Actions**: Pin important entries, inspect a notification's chronological lifecycle timeline, copy text, open the source app, or mute/block noisy apps.
- **Noise Control & Privacy**:
  - Blocklist or Allowlist mode across installed apps
  - Option to ignore ongoing notifications at capture time
  - Biometric / device PIN lock (`BiometricPrompt`)
  - Screen privacy (`FLAG_SECURE` to block screenshots and Recents previews)
- **Analytics, Retention & Export**:
  - 7-day activity chart, event breakdown, and top notifying apps
  - Periodic `WorkManager` retention cleanup (`Keep Forever`, `7d`, `30d`, `90d`) that preserves pinned records
  - Export visible history to **JSON** or **CSV** via Android's document picker

## Privacy & Permissions

- **100% Offline**: No `INTERNET` permission, no remote servers, no analytics SDKs, and no API keys.
- `BIND_NOTIFICATION_LISTENER_SERVICE`: Required by Android to observe posted/removed notifications locally.
- `QUERY_ALL_PACKAGES`: Used on Android 11+ to resolve app names and icons locally.
- `USE_BIOMETRIC`: Used when enabling optional app lock.
- `android:allowBackup="false"` and database backup exclusions prevent Android cloud backup/device transfer of saved notifications.

## Download & Install

Grab the latest `.apk` from the [Releases](https://github.com/ugchorode-alt/NotificationHistory/releases) page, install it on Android 8.0+ (API 26+), open **Notification History**, tap **Open Notification Access Settings**, and enable **Notification History Tracker**.

## Build & Test

1. Open the project in **Android Studio** (or set `ANDROID_HOME` / `sdk.dir` in `local.properties` with JDK 17+).
2. Run unit tests and build the debug APK:

```bash
./gradlew testDebugUnitTest assembleDebug
```

3. Install on a connected Android device (Android 8.0+ / API 26+):

```bash
./gradlew installDebug
```

4. Open **Notification History**, tap **Open Notification Access Settings**, and enable **Notification History Tracker**.
