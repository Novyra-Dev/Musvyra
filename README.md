# Musvyra

**Musvyra** is an offline-first Android music player built with the same Kotlin/Compose/Room/Hilt toolchain and project conventions as the supplied Stash v0.4.5 source. Stash capture features have been replaced with a local music library and Media3 playback.

## Features
- Adaptive Musvyra launcher icon and animated opening screen.
- Refined violet visual system, hero library panel, album-like track tiles, mini-player and full now-playing screen.
- Songs, albums, artists and folders with local search.
- Android MediaStore discovery for audio files in shared storage, including indexed Downloads and Music folders.
- Automatic debounced library refresh when MediaStore reports new files.
- Metadata display for title, artist, album and composer when Android exposes those tags.
- Media3 background playback through MediaSessionService.
- Persistent appearance, motion, composer visibility and sorting settings.
- No INTERNET permission, accounts, ads, analytics or tracking.

## Build
Open in Android Studio or use the included GitHub Actions workflow. CI uses Java 17 and Gradle 8.9. Android Gradle Plugin 8.6.1 is configured for compile/target SDK 35. Minimum Android version is 8.0 (API 26).

For repeatable release updates, configure repository secrets `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`. Without them, CI builds a debug-signed APK artifact only.

## Version history

### 1.3.0 — visual refinement and reliability
- Redesigned library, settings, mini-player, splash and now-playing screens.
- A failed MediaStore query no longer appears as an empty library and cannot clear saved Room entries. The existing v1 database filename is retained so the Room 1→2 migration preserves users’ library cache.
- Overlapping scans are serialized.
- Playback transitions resolve by stable MediaStore ID instead of relying on queue position.
- MediaStore added-date metadata is persisted, with a Room 1→2 migration for existing installations.
- Recently added sorting uses the actual MediaStore date-added value.
- Duration formatting handles long tracks and negative/unknown durations; unit tests exercise the production formatter.
- Removed unused Stash-era libraries to reduce dependency and build overhead.

### 1.2.0 — broader file discovery
- Scans Android's shared media file index instead of filtering only `IS_MUSIC`.
- Includes supported audio files indexed in public `Download`, `Music` and other shared folders.
- Recognizes common extensions including MP3, M4A/M4B, AAC, FLAC, WAV, OGG, OPUS, AMR, 3GP, MP4 audio, MKA, WebM, AIFF, AC3/E-AC3 and DTS.
- Uses filename as a fallback title when metadata is missing.

### 1.1.0 — Musvyra identity
- Added Musvyra branding, adaptive launcher icon, splash animation and persistent settings.
- Added library browsing and a Media3 playback service.

## Download behavior and codec notes
Files saved by Snaptube or another downloader into Android's shared `Download`/`Music` storage should appear after Android indexes them. Files inside another app's private directory are protected by Android scoped storage; copy/export them to shared storage or use a future SAF import flow. Discovering an extension does not guarantee decoding: playback still depends on the Media3 extractors and codecs available in the app/device. MIDI and some less common formats may appear in the scan but may not play.

## Current scope
Genre extraction, embedded album-art decoding, editable tags, playlists, equalizer controls, lyrics and sleep timer are not yet implemented.

## Privacy
Musvyra reads local audio indexed by Android MediaStore, including supported files in shared Download and Music folders. It observes MediaStore change notifications to refresh the local library. It does not access another app's private storage. The manifest removes INTERNET and network-state permissions.

## License
MIT.
