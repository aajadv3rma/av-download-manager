<div align="center">

# AV Download Manager

**A fast, modern, multi-connection Android download manager built with Kotlin & Jetpack Compose.**

[![Release](https://img.shields.io/github/v/release/aajadv3rma/av-download-manager?style=flat-square&color=0F6350)](https://github.com/aajadv3rma/av-download-manager/releases/latest)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--36)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/aajadv3rma/av-download-manager/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square)](https://developer.android.com/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=flat-square)](LICENSE)

[**Download Latest APK**](https://github.com/aajadv3rma/av-download-manager/releases/latest) · [**Changelog**](CHANGELOG.md) · [**Security**](SECURITY.md) · [**Contributing**](CONTRIBUTING.md)

</div>

---

## Overview

**AV Download Manager** splits downloadable files into small parallel byte ranges and pulls them across multiple concurrent HTTP connections—so you get faster speeds, instant pause/resume, automatic recovery from dropped connections, and real-time visibility into every part of your file.

Everything runs cleanly on-device with no ads, no trackers, and no analytics SDKs.

---

## Features

### Parallel Segmented Download Engine
- **Up to 32 parallel connections per file** — choose `1`, `2`, `4`, `8` (default), `16`, or `32` connections per download.
- **Dynamic work-stealing range queue** — splits files into small byte ranges (`256 KB` minimum, up to `160` parts scaled to `connections × 6`) pulled from a shared queue so a slow socket never stalls a large slice of the file.
- **Adaptive connection step-down** — automatically reduces worker count if a server responds with `403`, `429`, or `503` to limit concurrent requests.
- **Smart single-stream fallback** — seamlessly downloads files as a single stream when a server does not support HTTP `Range` / `206 Partial Content`.
- **Integrity-checked resume** — sends `If-Range` with `ETag` / `Last-Modified` validators and verifies every `Content-Range` response offset so resumed downloads never silently corrupt if a remote file changes.
- **Automatic retries with exponential backoff** — configurable `0–15` retries per part (default `5`), capped at 15 s delay, resetting retry count whenever new bytes arrive.
- **Instant pause & cancel** — coroutine watchers immediately disconnect blocking sockets instead of waiting for timeouts.

### Queue Management & Traffic Control
- **Multiple files at once** — run `1–8` downloads simultaneously (default `3`) with FIFO queueing.
- **Global speed limiter** — throttle combined bandwidth across all connections (`No limit`, `256 KB/s`, `512 KB/s`, `1 MB/s`, `2 MB/s`, `5 MB/s`, or `10 MB/s`).
- **Wi-Fi only mode** — automatically pauses downloads on mobile data and resumes them when Wi-Fi or Ethernet returns.
- **Auto-resume after restart** — restores unfinished downloads and their saved byte progress when the app reopens.
- **Replace expired links** — swap in a fresh signed URL (`401`/`403`) while keeping every byte already downloaded if the server validator matches.
- **Batch link import** — paste text containing multiple `http://` or `https://` links to add them all at once.
- **Pre-download link probing** — inspects file size, server filename (including RFC 5987 `filename*=` decoding and MIME fallback), and whether parallel parts & resume are supported before you start.
- **Full queue controls** — save for later, pause/resume individual or all downloads, rename before completion, start over/download again, multi-select batch actions, and clear finished entries (optionally deleting the file from device).

### Built-in Browser & Link Interception
- **Persistent built-in WebView browser** — pages survive tab switches, with DuckDuckGo search fallback and curated start-page links (Internet Archive, Project Gutenberg, F-Droid, Wikimedia Commons, LibriVox).
- **Automatic file & media detection** — catches tapped downloads and passively lists media, archive, document, and app files loaded on the current page in a **Files found** sheet.
- **System share & link interception** — handles `ACTION_SEND` (shared links/text) and `ACTION_VIEW` for `http`/`https`/`content`/`file` links, common MIME types, and 27+ file extensions (`.mp4`, `.mkv`, `.mp3`, `.zip`, `.rar`, `.7z`, `.apk`, `.pdf`, `.iso`, and more).
- **Context-aware header forwarding** — passes `User-Agent`, `Cookie`, and `Referer` headers strictly to the matching download link so authenticated downloads work smoothly.

### Real-Time Monitoring, Insights & Verification
- **Live speed dashboard** — deep-green hero panel displaying aggregate throughput, active file/connection counts, and an animated scrolling speed graph.
- **Segmented progress bars & Part Map grid** — watch every byte range fill at its real position on the list screen, or inspect individual chunk states pulsing live on the detail screen.
- **On-device SHA-256 checksum** — verify downloaded file integrity with progress feedback and one-tap copy.
- **Insights dashboard** — 7-day daily download bar chart, all-time total downloaded, finished file count, average speed, breakdown by file type (Video, Audio, Images, Documents, Apps, Archives, Other), and free device storage meter.
- **Search, sort & filter** — filter by status (`All`, `In progress`, `Finished`, `Failed`) and file type, sort by `Newest`, `Oldest`, `Name`, or `Largest`, and search by file name.

### Background Reliability & Scoped Storage
- **Foreground `dataSync` service** — keeps downloads alive in the background with a partial `WakeLock`, ongoing progress notification, and **Pause all** quick action, plus clean Android 15+ `onTimeout` handling.
- **Atomic MediaStore export** — writes finished files to `Download/AV Download Manager` using `IS_PENDING` on Android 10+ (or public Downloads / app storage on Android 7–9) with automatic duplicate filename handling.
- **Pre-flight storage check** — warns before downloading if there isn't enough free space to buffer and export the file.
- **Material 3 UI** — supports `System`, `Light`, and `Dark` themes with edge-to-edge display and tabular numerals.

---

## Download & Installation

1. Open the [**Releases**](https://github.com/aajadv3rma/av-download-manager/releases/latest) page.
2. Download **`AV-Download-Manager-v1.0.apk`**.
3. Open the APK on your Android device (Android 7.0 / API 24 or newer) and allow **Install unknown apps** if prompted.

### Verify Release Integrity (Optional)

| Field | Value |
| --- | --- |
| **Version** | `1.0` (`versionCode 1`) |
| **Package ID** | `com.avtech.avdownloadmanager` |
| **APK File** | `AV-Download-Manager-v1.0.apk` |
| **APK SHA-256** | `3352a17e0e5a3ece0fd33bf7c192a9ce5f356f483acb3d184424120db48cf25a` |
| **Signing Scheme** | APK Signature Scheme v2 |
| **Cert SHA-256** | `12065ba6b4c4fb59a6ed68f051f4cc14ba9e51077b350a10d495c74920856637` |

Verify with `sha256sum AV-Download-Manager-v1.0.apk` (Linux/macOS) or `Get-FileHash AV-Download-Manager-v1.0.apk` (PowerShell).

---

## Privacy & Security Highlights

- **No telemetry, ads, or trackers** — all download history, settings, and usage totals stay locally on your device.
- **Backups disabled** (`android:allowBackup="false"`) — prevents cloud or ADB backups from extracting temporary session headers stored for unfinished downloads.
- **Safe redirect handling** — manual redirect follower (up to 12 hops) strips `Cookie` and `Authorization` headers on cross-host redirects and HTTPS→HTTP downgrades.
- **Automatic header cleanup** — clears stored request headers as soon as a download completes.
- **Hardened built-in browser** — disables `file://` and `content://` access inside `WebView` and blocks non-HTTP(S) navigation schemes.
- **Private components** — `DownloadService` and `FileProvider` are both `exported="false"`.

For vulnerability reporting and full security notes, see [SECURITY.md](SECURITY.md).

---

## Permissions Explained

| Permission | Why it is used |
| --- | --- |
| `INTERNET` | Download files and browse web pages. |
| `ACCESS_NETWORK_STATE` | Detect offline state and enforce the Wi-Fi only setting. |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` | Keep downloads running reliably in the background. |
| `POST_NOTIFICATIONS` | Show live progress and completion alerts (Android 13+, optional). |
| `WAKE_LOCK` | Prevent CPU sleep while actively transferring data. |
| `WRITE_EXTERNAL_STORAGE` (max SDK 28) | Save files to `Download/AV Download Manager` on Android 7–9. |
| `REQUEST_INSTALL_PACKAGES` | Allow opening downloaded `.apk` files from within the app. |

> **Note:** `android:usesCleartextTraffic="true"` is enabled so users can download from plain `http://` links when needed.

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| **Language** | Kotlin `2.2.21` (JVM target `17`) |
| **UI** | Jetpack Compose (BOM `2026.01.01`), Material 3, Material Icons Extended |
| **Navigation & Lifecycle** | Navigation Compose `2.9.7`, Lifecycle `2.10.0`, Activity Compose `1.12.2` |
| **Networking** | `HttpURLConnection` with custom parallel `SegmentedDownloader` & `RateLimiter` |
| **Persistence** | Jetpack DataStore Preferences `1.2.0` & `AtomicFile` + `kotlinx-serialization-json 1.9.0` |
| **Build System** | Android Gradle Plugin `8.10.1`, Gradle `8.11.1`, `compileSdk 36`, `targetSdk 36`, `minSdk 24` |
| **Testing** | JUnit `4.13.2` with embedded local HTTP test server (`SegmentedDownloaderTest`) |

---

## Project Structure

```text
app/src/main/java/com/agon/app/
├── AvApplication.kt             # App init, notification channels, engine bootstrap
├── MainActivity.kt              # Edge-to-edge host, navigation, VIEW/SEND intent handling
├── data/
│   ├── DownloadEngine.kt        # Queue scheduler, persistence, network gate, traffic sampling
│   ├── SegmentedDownloader.kt   # Parallel range engine, adaptive step-down, retries, rate limiter
│   ├── Http.kt                  # Safe redirect handling, probing, filename/URL extraction
│   ├── FileExporter.kt          # Scoped MediaStore / legacy storage exporter
│   ├── SettingsStore.kt         # DataStore-backed preferences
│   └── Models.kt                # DownloadItem, Part, Category, AppSettings, Traffic
├── service/
│   └── DownloadService.kt       # Foreground dataSync service & notifications
├── ui/
│   ├── Format.kt                # Byte, speed, duration, and date formatters
│   ├── components/              # AddSheet, SegmentedBar, PartMap, SpeedGraph, shared UI
│   ├── screens/                 # Downloads, Browser, Detail, Insights, Settings
│   └── theme/                   # Material 3 light/dark palettes & speed-panel colors
└── viewmodel/
    └── AppViewModel.kt          # UI state, link probing, SHA-256 hashing, open/share intents
```

---

## Building from Source

### Prerequisites
- **JDK 17** or **JDK 21**
- **Android SDK** with Build-Tools `36.0.0` and Platform `36`

### Build & Test

```bash
git clone https://github.com/aajadv3rma/av-download-manager.git
cd av-download-manager

# Run unit tests (parallel range assembly, drops, step-down, pause/resume, fallback, redirects)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build unsigned release APK
./gradlew assembleRelease
```

### Signed Release Build (Optional)

Release signing is read from a **git-ignored** `signing.properties` file (or environment variables) so secrets are never stored in version control:

```bash
cp signing.properties.example signing.properties
# Edit signing.properties with your own keystore path, alias, and passwords
./gradlew assembleRelease
```

Supported environment variables (useful for CI):
`RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.

---

## Limitations

- Servers that do not support HTTP `Range` requests download on a single connection without resume.
- Blob/MSE/DRM-protected browser streams generated dynamically in JavaScript cannot be downloaded directly.
- R8 code shrinking is currently disabled in `v1.0` (`isMinifyEnabled = false`), keeping release builds straightforward while increasing APK size (~13.5 MB).

---

## Developer

Made by **Aajad Verma**
- GitHub: [@aajadv3rma](https://github.com/aajadv3rma)
- Instagram: [@aajadv3rma](https://www.instagram.com/aajadv3rma/)

## License

Licensed under the [MIT License](LICENSE). Third-party open-source library notices are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
