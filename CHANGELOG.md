# Changelog

All notable changes to **AV Download Manager** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0] - 2026-12-30

### Added
- **Parallel segmented download engine** (`SegmentedDownloader`):
  - Splits resumable files into dynamic byte ranges (`256 KB` minimum, up to `160` parts scaled by `connections × 6`).
  - Configurable connections per file: `1`, `2`, `4`, `8` (default), `16`, or `32`.
  - Shared work queue so slower sockets never block remaining slices.
  - Adaptive worker step-down when servers return `403`, `429`, or `503`.
  - Single-stream fallback for servers without HTTP `Range` / `206 Partial Content` support.
  - `If-Range` validation with `ETag` / `Last-Modified` and `Content-Range` offset checks on resume.
  - Configurable automatic retries (`0–15`, default `5`) with exponential backoff up to `15 s`.
  - Instant socket cancellation on pause or delete.
- **Queue management & network controls** (`DownloadEngine`):
  - Concurrent file queue (`1–8` files at once, default `3`).
  - Global bandwidth speed limiter (`No limit`, `256 KB/s` to `10 MB/s`).
  - Wi-Fi only mode with live `ConnectivityManager.NetworkCallback` gating.
  - Offline detection and automatic resume after reconnection or app restart.
  - Replace expired link flow preserving downloaded parts when the server validator matches.
  - Batch link extraction and pre-download link probing (file size, RFC 5987 `filename*=`, MIME fallback, resume capability).
  - Multi-select batch actions (resume, pause, select all, delete with optional device file removal).
- **Built-in browser & link capture** (`BrowserScreen`, `MainActivity`):
  - Persistent `WebView` browser with DuckDuckGo search fallback and curated start-page bookmarks.
  - Passive file/media detection sheet listing downloadable assets loaded on the current page.
  - `ACTION_VIEW` and `ACTION_SEND` intent filters with browser header extraction (`User-Agent`, `Referer`, `com.android.browser.headers`).
- **Background service & storage export** (`DownloadService`, `FileExporter`):
  - Foreground `dataSync` service with partial `WakeLock`, live progress notification, **Pause all** action, and Android 15+ `onTimeout` handling.
  - Atomic `MediaStore` export to `Download/AV Download Manager` on Android 10+ (and legacy folder/app-storage export on Android 7–9) with duplicate filename handling.
  - Pre-flight free-space validation and on-device **SHA-256 checksum** calculator.
  - Open and share finished files through `FileProvider`.
- **UI & Insights** (`DownloadsScreen`, `DetailScreen`, `InsightsScreen`, `SettingsScreen`):
  - Material 3 design with `System`, `Light`, and `Dark` themes and edge-to-edge layout.
  - Live speed panel with animated scrolling speed graph, segmented progress bars, and visual Part Map grid.
  - Search, sort (`Newest`, `Oldest`, `Name`, `Largest`), and status/file-type filters.
  - 7-day download insights bar chart, all-time total, average speed, category breakdown, and device storage indicator.
- **Security hardening**:
  - Disabled cloud/ADB backups (`allowBackup="false"`).
  - Stripped `Cookie` and `Authorization` headers on cross-host redirects and HTTPS→HTTP downgrades.
  - Cleared stored headers automatically on download completion.
  - Disabled `WebView` file and content URI access and restricted navigation to HTTP/HTTPS.
  - Externalized release signing configuration into git-ignored `signing.properties` / environment variables (no hardcoded keystore secrets).
- **Verification**:
  - Added JUnit test suite (`SegmentedDownloaderTest`) covering parallel reconstruction, dropped connections, connection-cap step-down, fast pause/resume, non-range fallback, redirects, and filename parsing.
- **Initial signed release APK**:
  - `AV-Download-Manager-v1.0.apk` (APK Signature Scheme v2, Android 7.0+ / API 24–36).

[1.0]: https://github.com/aajadv3rma/av-download-manager/releases/tag/v1.0
