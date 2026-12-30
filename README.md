# Musvyra

An offline music player for Android. It plays the audio files already on your phone and has no network permission.

## Features
- Home screen with cards for Library, Folder, Favorite, Recent Play and Most Play, plus your playlists.
- Songs, albums, artists and folders with local search and sorting.
- Playlists: create them with +, add songs with the ⋮ button on a song. On a playlist screen, use + to add many songs, the search button, and the ⋮ menu: Select, Shuffle all, Play next, Sort by, Rename, Add to queue, Add to playlist, Add to home screen and Delete list. Drag the handle on a song to reorder the playlist.
- Android MediaStore discovery of audio in shared storage (Music, Download and other indexed folders), with automatic refresh when new files appear. You can also pick extra folders.
- Background playback with the standard media card in the notification shade and on the lock screen.
- Now Playing page with seek bar, repeat, shuffle, favorite and playback speed (0.5x to 2x, with an optional nightcore-style pitch change).
- Queue screen: jump to a song, remove songs, drag to reorder, clear upcoming songs.
- Sleep timer (15 to 60 minutes, or end of the current song) with a short fade-out.
- Title, artist, album and composer shown when the file has those tags.
- Album art from Android's media library, when available.
- Synced lyrics: choose a `.lrc` file for a song.
- Light and dark theme, motion effects switch and default sorting in Settings.

## Limitations
- Files inside another app's private storage are not visible to Android's shared media index. Copy them to Music or Download.
- Playback depends on the codecs of your device and Media3. MIDI and some rare formats may be listed but not play.
- Not implemented yet: editable tags and equalizer.
- The app is English only for now.

## Privacy
No network permission, no analytics, no account. See [PRIVACY.md](PRIVACY.md).

## Download

[![Latest release](https://img.shields.io/github/v/release/Novyra-Dev/musvyra?label=latest%20APK&logo=android&color=3DDC84)](https://github.com/Novyra-Dev/musvyra/releases/latest)

- **If a release exists** (the badge above shows a version): download [`musvyra.apk`](https://github.com/Novyra-Dev/musvyra/releases/latest/download/musvyra.apk) from the [latest release](https://github.com/Novyra-Dev/musvyra/releases/latest) and open it.
- **If there is no release yet**: open the [Actions](https://github.com/Novyra-Dev/musvyra/actions/workflows/build.yml) tab, open the latest successful run, and download the `musvyra-apk` artifact (a zip that contains `musvyra.apk`). Unzip it and open the APK.

Android may ask you to allow installing from your browser or file manager.

**Updating:** every build is signed with the same key, so a new APK installs over the old one as an update. Your data stays. Do not uninstall first. (An APK built before the key was fixed was signed with a different key. Remove that one once, then future updates install normally.)

## Build

Push to GitHub. The workflow in `.github/workflows/build.yml` installs JDK 17 and Gradle 8.9, runs the English-only check and the unit tests, builds a signed APK, uploads it as the `musvyra-apk` artifact and publishes it to the GitHub Release `v<versionName>`.

To build locally you need JDK 17, the Android SDK (platform 35) and Gradle 8.9 (there is no Gradle wrapper in the repo): `gradle :app:assembleRelease`. The APK is created in `app/build/outputs/apk/release/`. Minimum Android version is 8.0 (API 26).

**Signing:** the private key is not in the repository. Add these repository secrets (Settings > Secrets and variables > Actions): `KEYSTORE_B64` (the keystore as base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Use the same key in every build and never change it once people have installed the app. Without the secrets the build still works, but it is signed with a temporary debug key and no release is published.

**New release:** raise `versionCode` and `versionName` in `app/build.gradle.kts`, add a line to `CHANGELOG.md`, and push to `main`.

Developer notes are in [DEVELOPERS.md](DEVELOPERS.md). Older release notes are in [CHANGELOG.md](CHANGELOG.md).

## License
MIT. See [LICENSE](LICENSE).

From Novyra.
