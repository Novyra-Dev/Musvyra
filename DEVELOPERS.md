# Notes for developers

## Language policy: English only

The entire app is English. This is a deliberate decision, not a missing feature.

- **UI text** is English only.
- **Code** is English only: identifiers, comments, log messages, test names, commit messages and docs.
- **No translations.** Do not add `values-xx/` folders (for example `values-ar`). The CI build fails if one exists (`values-night` is allowed).
- **No non-English characters in source files** under `app/src` (`.kt`, `.xml`, `.kts`, `.pro`). The CI build checks this too. Symbols such as the check mark and the three-dot menu sign are fine.
- The manifest keeps `android:supportsRtl="true"` so that song titles in Arabic or Hebrew are laid out correctly. The UI language is still English.
- Song titles, artists and albums come from file tags and may be in any language. That is user content and is displayed as is.

If this policy ever changes, update this file, the CI check in `.github/workflows/build.yml`, and the manifest together.

## Project layout

- `ui/MainActivity.kt`: state (settings, favorites, recent, play counts, playlists, sleep timer), navigation with the back stack, playback calls (`play`, `enqueue`) and the home-screen shortcut for playlists.
- `ui/LibraryComponents.kt`: header, library tiles, search box, song rows (`TrackCard`), mini player and the empty / no-result states.
- `ui/SettingsScreen.kt`, `ui/NowPlayingScreen.kt`, `ui/Splash.kt`, `ui/Theme.kt`: the Settings page, the Now Playing page, the splash and the shared colors.
- `ui/SleepTimerDialog.kt`: the choices for the sleep timer.
- `ui/HomeScreen.kt`: home tiles, `CollectionScreen` (Favorites, Recent, Most played and one playlist, with the ⋮ menu `PlaylistMenuActions`) and the playlist dialogs.
- `ui/PlayerExtras.kt`: `ReorderController` (drag to reorder, shared by the queue and playlists), `QueueScreen` and `SpeedDialog`.
- `ui/DurationFormatter.kt`: duration text. Covered by unit tests.
- `data/`: `MusicScanner` (MediaStore), Room database (`TrackEntity`, `TrackDao`, `MusicDatabase`) and `TrackSearchIndex`.
- `player/PlaybackService.kt`: Media3 `MediaSessionService`; it also runs the sleep timer.
- `player/SleepTimer.kt`: the fade and tick helpers and `SleepTimerState`, the in-memory timer state.
- `di/MusicModule.kt`: Hilt module.

## Playlists

- Playlists are stored in SharedPreferences (`playlists`, JSON). A playlist is a name and a list of MediaStore ids, so there is no database migration.
- The name is the key. Renaming also updates the open screen and the back stack (`renamePlaylist` in `MainActivity.kt`).
- A pinned home-screen shortcut starts `MainActivity` with the extra `dev.novyra.music.PLAYLIST`. The shortcut finds the playlist by name, so renaming a playlist breaks its old shortcut.
- "Play next" inserts after the current item and "Add to queue" appends, both on the Media3 controller.

## Queue and speed

- The queue is read from the Media3 controller (`syncQueue` in `MainActivity.kt`) on every timeline or item change. Each entry gets a key made of the media id and its occurrence number, because the same song can be in the queue twice.
- Reordering changes only a local copy while dragging. When the finger lifts, one `moveMediaItem(from, to)` (queue) or `reorderPlaylist` (playlist) is called.
- Speed uses `PlaybackParameters(speed, pitch)`. It is saved in SharedPreferences (`speed`, `pitch_linked`) and applied again when the controller connects.

## Sleep timer

- The activity sends the custom session command `dev.novyra.music.SLEEP_TIMER` with `minutes` (more than 0 = timed, -1 = end of this song, 0 = off). `PlaybackService` accepts it in `onConnect` and handles it in `onCustomCommand`.
- A timed timer checks itself with a `Handler`, fades the volume over the last 8 seconds, then pauses and restores the volume. "End of this song" uses `setPauseAtEndOfMediaItems(true)` and turns itself off when the song ends.
- The state is only in memory (`SleepTimerState`). If the app process dies, the timer is gone, and so is the service that ran it. The Now Playing page reads the state once a second while it is open.

## Build

CI installs Gradle 8.9 (there is no Gradle wrapper in the repo). It runs the English-only check and the unit tests, builds the debug and release APKs, checks that the APK has no `INTERNET` permission, then publishes the release APK (or the debug APK if release fails) to the GitHub Release `v<versionName>`.

Builds are signed with the key from the secrets `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`, so new APKs install over old ones. Without them the debug key is used and nothing is published. Never change the key after people installed the app.

The release tag comes from `versionName` in `app/build.gradle.kts`. Pushing the same version again replaces the APK of that release, so raise the version for every release people should update to.
