# Security Policy

## Supported Versions

| Version | Supported |
| --- | --- |
| `1.0` | ✅ Yes |

## Reporting a Vulnerability

If you discover a security vulnerability in **AV Download Manager**, please report it responsibly:

- Open a **private** report via GitHub Security Advisories (**Security → Report a vulnerability**) on this repository.
- Do **not** publish exploit details or sensitive credentials in a public GitHub issue.
- Include steps to reproduce, affected Android version, and potential impact.

## Security Design & Known Considerations

### Protections Built In
- **No backups (`android:allowBackup="false"`):** Prevents ADB/cloud backups from extracting `downloads.json`, which temporarily stores request headers (`Cookie`, `Authorization`, `Referer`) for active/paused downloads.
- **Credential-safe redirects:** `Http.open()` follows redirects manually and strips `Cookie` and `Authorization` headers when redirecting to a different host or downgrading from `https://` to `http://`.
- **Automatic header cleanup:** Request headers are cleared (`emptyMap()`) once a download completes.
- **Header scoping:** Browser/intent headers are forwarded only to the exact URL they came from.
- **Hardened `WebView`:** `allowFileAccess` and `allowContentAccess` are disabled, and `shouldOverrideUrlLoading` permits only `http://` and `https://` URLs.
- **Scoped component exposure:** `DownloadService` and `FileProvider` are marked `android:exported="false"`.
- **Signing hygiene:** Release keystores and credentials are excluded from version control via `.gitignore` and read from `signing.properties` or environment variables.
- **Release verification:** Official APKs published on GitHub Releases include SHA-256 checksums and signing certificate fingerprints.

### Known Considerations
- **`usesCleartextTraffic="true"`:** Enabled intentionally so users can download from plain `http://` URLs. Prefer `https://` links whenever available.
- **`REQUEST_INSTALL_PACKAGES`:** Declared so users can launch downloaded `.apk` installers. Always verify APK checksums/sources before installing.
- **External links & `VIEW` intent priority:** The `activity-alias` (`DownloadLink`) uses `priority="999"` for `http`/`https` links so browsers and apps can hand off downloads easily.
- **Local storage of headers:** While a download is unfinished, session headers needed for resume are persisted in app-private storage (`filesDir/downloads.json`). Deleting or finishing the download removes them.
