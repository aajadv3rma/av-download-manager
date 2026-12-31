<div align="center">

# AV Download Manager (v1.2)

**A fast, modern, multi-connection Android download manager & private browser with Extension Support built with Kotlin & Jetpack Compose.**

[![Release](https://img.shields.io/github/v/release/aajadv3rma/av-download-manager?style=flat-square&color=0F6350)](https://github.com/aajadv3rma/av-download-manager/releases/latest)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--36)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/aajadv3rma/av-download-manager/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square)](https://developer.android.com/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=flat-square)](LICENSE)

[**Download Latest APK**](https://github.com/aajadv3rma/av-download-manager/releases/latest)

</div>

---

## What's New in Version 1.2 🚀

- **Extension Store & Extension Support**: Built-in support for browser extensions (uBlock Origin / AdBlock Pro, Dark Reader, Privacy Shield & HTTPS Upgrade, YouTube Ad Skipper, Tampermonkey UserScript Injector, and custom extension loader).
- **Extension Store Search**: Live extension search filtering by name, description, and category.
- **Multi-Tab Support**: Create, switch, and close multiple tabs with live tab counter badge and grid tab switcher.
- **Configurable Search Engines**: Google set as default search engine (changeable to DuckDuckGo, Bing, Yahoo, or Ecosia in Settings & Browser).
- **Private Incognito Browsing by Default**: Zero browsing history saved. WebStorage & session history cleared automatically.
- **Essential Browser Features**: Desktop Site mode toggle, Find in Page search, Share Link, Copy Link, and File Sniffer FAB.

---

## Overview

**AV Download Manager** splits downloadable files into small parallel byte ranges and pulls them across multiple concurrent HTTP connections—so you get faster speeds, instant pause/resume, automatic recovery from dropped connections, and real-time visibility into every part of your file.

Everything runs cleanly on-device with no ads, no trackers, and no analytics SDKs.

---

## Key Features

### Built-in Browser & Extension Engine
- **Firefox/Chrome Extension Store**: Browse, search, and enable extensions with 1-tap installation.
- **Active Extension Script Injector**: Dynamically executes JavaScript/CSS content scripts on web pages.
- **Multi-Tab Manager**: Open multiple tabs concurrently, manage tabs with grid preview switcher.
- **Configurable Default Search Engine**: Google (default), DuckDuckGo, Bing, Yahoo, Ecosia.
- **Incognito & Private**: Does not store history or form data.
- **Desktop Site & Find in Page**: Desktop user-agent switcher and in-page text searching.

### Parallel Segmented Download Engine
- **Up to 32 parallel connections per file** — choose `1`, `2`, `4`, `8` (default), `16`, or `32` connections per download.
- **Dynamic work-stealing range queue** — splits files into small byte ranges (`256 KB` minimum) pulled from a shared queue.
- **Adaptive connection step-down** — automatically reduces worker count if a server responds with `403`, `429`, or `503`.
- **Smart single-stream fallback** — downloads files as a single stream when a server does not support HTTP `Range`.
- **Integrity-checked resume** — verifies every `Content-Range` response offset so resumed downloads never silently corrupt.
- **Automatic retries with exponential backoff** — configurable `0–15` retries per part (default `5`).
- **Instant pause & cancel** — coroutine watchers immediately disconnect blocking sockets.

### Firefox & System External Download Integration
- **Firefox Download Manager Detection**: Registered with `<activity-alias>` (`com.agon.app.DownloadLink`) to automatically appear in Firefox's *"Manage downloads with another app"* selection list.
- **Comprehensive Intent Filters**: Handles `ACTION_VIEW` and `ACTION_SEND` across `http`, `https`, `content`, and `file` schemes.

---

## Download & Installation

1. Open the [**Releases**](https://github.com/aajadv3rma/av-download-manager/releases/latest) page.
2. Download **`AV-Download-Manager-v1.2.apk`**.
3. Open the APK on your Android device (Android 7.0 / API 24 or newer) and allow **Install unknown apps** if prompted.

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

---

## Developer

Made by **Aajad Verma**
- GitHub: [@aajadv3rma](https://github.com/aajadv3rma)
- Instagram: [@aajadv3rma](https://www.instagram.com/aajadv3rma/)

## License

Licensed under the [MIT License](LICENSE).
