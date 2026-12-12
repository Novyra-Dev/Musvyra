<p align="center"><img src="docs/icon.png" width="120" alt="Stash icon"></p>

# Stash

**Save code, errors, commands and secrets from any app. Offline, no account, no tracking.**

![build](https://github.com/Novyra-Dev/stash/actions/workflows/build.yml/badge.svg)
![license](https://img.shields.io/badge/license-MIT-blue)
![permissions](https://img.shields.io/badge/INTERNET%20permission-none-brightgreen)

Stash is an offline-first capture vault for programmers and creators. Share anything to it from any app, and find it again with instant full-text search.

## Features
- **Share from any app**: send text or images to Stash, add a note, and pick a board.
- **Instant search**: full-text search with highlighted matches and filters by type, date and board.
- **Auto tags**: code (with syntax highlighting), commands, URLs, errors and ideas are classified on your device with simple rules.
- **OCR**: text in screenshots is recognized on device and becomes searchable (Latin script for now).
- **Secrets**: API keys and private keys are detected and stored encrypted with AES-256-GCM and an Android Keystore key. Unlock with biometrics or screen lock. Copied secrets are cleared after 45 seconds.
- **Quick capture**: Quick Settings tiles and launcher shortcuts to type or paste, or save the clipboard in one tap.
- **Reminders**: per-item reminders that survive reboot. They use only the notification and boot permissions.
- **Boards and export**: group items and export a board to Markdown (secrets are never exported).
- **Encrypted backup**: password-based AES-256-GCM (PBKDF2-HMAC-SHA256, 600k iterations).
- **Themes**: Terminal dark, Light and AMOLED.

## Privacy
Stash collects nothing and shares nothing. The APK has **no INTERNET permission**, and CI fails the build if one is added. See [PRIVACY.md](PRIVACY.md) and [docs/DATA_SAFETY.md](docs/DATA_SAFETY.md).

## Download

[![Latest release](https://img.shields.io/github/v/release/Novyra-Dev/stash?label=latest%20APK&logo=android&color=3DDC84)](https://github.com/Novyra-Dev/stash/releases/latest)

- **If a release exists** (the badge above shows a version): download [`stash.apk`](https://github.com/Novyra-Dev/stash/releases/latest/download/stash.apk) from the [latest release](https://github.com/Novyra-Dev/stash/releases/latest) and open it.
- **If there is no release yet**: open the [Actions](https://github.com/Novyra-Dev/stash/actions/workflows/build.yml) tab, open the latest successful run, and download the `stash-apk` artifact (a zip that contains `stash.apk`). Unzip it and open the APK.

Android may ask you to allow installing from your browser or file manager.

**Updating:** every build is signed with the same key, so a new APK installs over the old one as an update. Your data stays. Do not uninstall first. (An APK built before the key was fixed was signed with a different key. Remove that one once, then future updates install normally.)

Stash has no cloud backup. Export an encrypted backup first if you ever have to uninstall.

## Build

Push to GitHub. The workflow in `.github/workflows/build.yml` installs JDK 17 and Gradle 8.9, runs the checks and unit tests, builds a signed APK, uploads it as the `stash-apk` artifact and publishes it to the GitHub Release `v<versionName>`.

To build locally you need JDK 17, the Android SDK (platform 35) and Gradle 8.9 (there is no Gradle wrapper in the repo): `gradle :app:assembleRelease`. The APK is created in `app/build/outputs/apk/release/`.

**Signing:** the private key is not in the repository. Add these repository secrets (Settings > Secrets and variables > Actions): `KEYSTORE_B64` (the keystore as base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Use the same key in every build and never change it once people have installed the app. Without the secrets the build still works, but it is signed with a temporary debug key and no release is published.

Tests: `gradle :app:testDebugUnitTest` for unit tests and `gradle :app:connectedAndroidTest` for database migrations (needs a device). See [CONTRIBUTING.md](CONTRIBUTING.md).

## Changelog
See [CHANGELOG.md](CHANGELOG.md).

## Contributing and security
See [CONTRIBUTING.md](CONTRIBUTING.md). Report vulnerabilities privately as described in [SECURITY.md](SECURITY.md).

## License
MIT. See [LICENSE](LICENSE).

## Secret items: threat model
- Protects data at rest (database file, backups, search index) and casual access to an unlocked phone. The Keystore key is deliberately not biometric-bound, so enrolling a new fingerprint never destroys your secrets. The prompt gates the UI.
- Does not protect against root or malware that can call the app's code while it runs.
- Converting an existing item leaves old plaintext until the database is scrubbed (FTS merge, WAL truncate and `secure_delete`, done right after conversion). Use "Save as secret" at capture time to avoid this entirely.
