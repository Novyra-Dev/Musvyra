# Musvyra 1.3.0 source audit

## Fixes applied

- A failed or null MediaStore query now falls back to the Room snapshot instead of being interpreted as an empty library and deleting cached tracks.
- Library refreshes are serialized to prevent overlapping scan/database synchronization work.
- Playback queue entries carry stable MediaStore IDs; player transitions no longer assume the current queue index still matches the most recent library scan.
- The existing `novyra_music.db` database filename is retained. Room migration 1→2 adds `dateAddedSeconds` without discarding the user's existing library.
- `Recently added` sorting now uses MediaStore's actual `DATE_ADDED` field.
- Video media are filtered out of the audio library, even when a container extension is shared with audio-only files.
- Audio permission denial has a visible re-request action.
- Media playback requests audio focus and handles noisy audio-route changes.
- Splash fade alpha is applied to the rendered layer; previously the alpha animation did not affect the layer itself.
- Duration formatting handles negative values, tracks longer than an hour, and uses locale-independent digits.
- Grouped album/artist/folder rows no longer show an individual track's duration as if it were the group's duration.
- Unused Stash-era libraries were removed from the app dependencies.
- CI builds a release variant only when a repository signing key is configured; otherwise it publishes the debug APK artifact.

## Checks completed

- XML resources and manifest parsed successfully.
- GitHub Actions workflow YAML parsed successfully.
- Kotlin source passed a compiler parser scan with no syntax/parser diagnostics. Full compilation was unavailable because this environment has no Android SDK or Gradle installation and therefore cannot resolve Android/Compose dependencies.
- Production duration formatter tests: 4/4 passed.
- Static consistency checks passed for version, database migration, preserved database filename, stable player IDs, permission UI, video filtering, offline manifest configuration, and CI signing fallback.

## Not claimed

A complete Android Gradle build, APK installation, emulator run, and physical-device playback test have not been performed in this environment. Run the included GitHub Actions workflow or build with Android Studio before publishing a release APK.


## 1.3.2 maintenance pass

- Search metadata is normalized and indexed once per track-list update; queries reuse that index.
- Search result ranking now favors title matches, and same-named albums by different artists remain distinct.
- Search misses have their own UI state instead of showing the empty-library prompt.
- Folder filtering now uses MediaStore RELATIVE_PATH on Android 10+ and DATA-derived parent paths on Android 8/9, with segment-boundary matching.
- CI concurrency no longer cancels an active build/upload when a newer run is queued.
- This source pass has not been validated with an Android Gradle build in this environment.
