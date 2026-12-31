# Third-Party Notices

**AV Download Manager** is licensed under the [MIT License](LICENSE) (`Copyright (c) 2026 Aajad Verma`).

Its builds and source code use the following open-source libraries, each remaining under its own respective license.

## Runtime & Build Dependencies

| Component | Version | License |
| --- | --- | --- |
| **AndroidX Compose** (`bom`, `ui`, `foundation`, `animation`, `runtime`, `material3`, `material-icons-*`, `material-ripple`) | `2026.01.01` (`1.10.2`, `material3:1.4.0`, `icons:1.7.8`) | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **AndroidX Activity / Core / Lifecycle / Navigation / SavedState / Window** | `activity:1.12.2`, `core-ktx:1.15.0` (resolved `1.16.0`), `lifecycle:2.10.0`, `navigation:2.9.7`, `savedstate:1.4.0`, `window:1.5.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **AndroidX DataStore** (`datastore`, `datastore-preferences`, `datastore-core*`, `datastore-preferences-proto`) | `1.2.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **AndroidX DataStore External Protobuf** (`datastore-preferences-external-protobuf`) | `1.2.0` | [BSD-3-Clause](https://opensource.org/license/bsd-3-clause) |
| **Other AndroidX Support Artifacts** (`annotation`, `appcompat-resources`, `arch.core`, `autofill`, `collection`, `concurrent-futures`, `customview-poolingcontainer`, `documentfile`, `dynamicanimation`, `emoji2`, `exifinterface`, `graphics-path`, `interpolator`, `legacy-support-core-utils`, `loader`, `localbroadcastmanager`, `navigationevent`, `print`, `profileinstaller`, `startup-runtime`, `tracing`, `transition`, `vectordrawable`, `versionedparcelable`) | As resolved in release dependency metadata | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **Kotlin Standard Library & Coroutines** (`kotlin-stdlib*`, `kotlinx-coroutines-*`) | `2.2.21` / `1.10.2` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **kotlinx.serialization** (`kotlinx-serialization-json`, `core`) | `1.9.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **JetBrains Compose / Lifecycle / SavedState Multiplatform Artifacts** (`org.jetbrains.compose.*`, `org.jetbrains.androidx.*`) | `1.8.2`–`1.9.2` / `2.9.5` / `1.3.5` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **JetBrains Annotations** (`org.jetbrains:annotations`) | `23.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **Coil 3** (`io.coil-kt.coil3:*`) — *declared in Gradle; currently unused in app code* | `3.3.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **OkHttp & Okio** (`com.squareup.okhttp3:okhttp`, `com.squareup.okio:okio`) — *transitive via Coil 3 / DataStore* | `4.12.0` / `3.15.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **Accompanist Drawable Painter** (`com.google.accompanist:accompanist-drawablepainter`) — *transitive via Coil 3* | `0.37.3` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **Guava ListenableFuture** (`com.google.guava:listenablefuture`) | `1.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **JSpecify** (`org.jspecify:jspecify`) | `1.0.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **Gradle Wrapper** (`gradle/wrapper/gradle-wrapper.jar`) | `8.11.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |

## Test-Only Dependencies (Not Bundled in Release APK)

| Component | Version | License |
| --- | --- | --- |
| **JUnit 4** (`junit:junit`) | `4.13.2` | [EPL-1.0](https://www.eclipse.org/legal/epl-v10.html) |

## Assets & External Links

- **Launcher icon** (`ic_launcher_foreground.xml`, `ic_launcher_legacy.xml`): original 3-path geometric vector drawable; no third-party bitmap or vector assets are bundled.
- **UI icons**: provided by `androidx.compose.material:material-icons-extended` (Apache-2.0).
- **Fonts**: system default (`FontFamily.Default`); no custom font files are bundled.
- **Browser start-page bookmarks & test file button**: plain hyperlinks to public websites (`archive.org`, `gutenberg.org`, `f-droid.org`, `commons.wikimedia.org`, `librivox.org`, `duckduckgo.com`, `proof.ovh.net`); no third-party logos or content are redistributed.
