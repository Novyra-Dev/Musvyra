# Changelog

## 1.9.1 - Performance and polish
- Smoother scrolling: library counts, the Home song lists and the selected-songs list are no longer recalculated on every redraw.
- Shortcut cards on Home have stable keys, so they update without rebuilding.
- Softer motion: press feedback, icon swaps and the Now Playing cover settle without bouncing as much.
- Consistent colors and spacing across screens, from one set of shared design values.
- Home shows the 3 newest and 3 most played songs below Browse.
- Repeat and shuffle are remembered.
- More motion: Play all, Shuffle, Home cards and song groups animate.
- Soft fade at the top and bottom edges of every screen.
- New optional Glass theme in Settings: clear blue, translucent panels.
- Gentler entrance motion.
- Better search in playlists, favorites and Add songs: several words, accents and Arabic spelling variants now match.
- Refresh and Add folder now say how many songs were found.
- Playlists: Play and Shuffle buttons, total length, Back closes search or selection first, Select all in Add songs.
- Fixed: the playlist Play button now plays in order even if shuffle was left on.
- Fixed: going back after deleting a playlist no longer opens the deleted list.
- Fixed: the play button on Now Playing did nothing for the last song after reopening the app.

## 1.9.0 - Home actions
- Play all and Shuffle buttons on Home; matching style for Settings cards and Queue rows.

## 1.8.0 - Remembers where you were
- The queue, current song, position, shuffle and repeat are restored when the app is opened again.

## 1.7.1 - Fixes
- Rows no longer fade again while scrolling.
- Light covers no longer hide text in dark mode.
- Seek bar works in right-to-left layouts.

## 1.7.0 - Polish
- Greeting header, highlighted current song with animated bars, cleaner rows, pill search and category chips.

## 1.6.0 - Motion
- Animated screens, lists, buttons, mini player, player and lyrics. All follow the motion effects switch.

## 1.5.0 - New look
- Background tinted from the current album cover.
- Home shows songs, large playlist cards and browse cards.
- Floating bar with Home, mini player and Search.
- Redesigned player with dotted seek bar, artist and album chips and Player / Lyrics / Up next tabs.
## 1.4.0 - Sleep timer and cleanup
- Sleep timer on Now Playing: 15, 30, 45 or 60 minutes, or at the end of the current song. The music fades out over a few seconds, then pauses. The timer runs inside the playback service, so it keeps working with the screen off.
- Ringtones, notification sounds, alarms and files that are still being written no longer appear in the music library.
- Settings now shows the real app version (it was stuck on 1.3.6).
- Playback keeps the CPU awake while a song plays with the screen off (adds the normal WAKE_LOCK permission), and the player is told it plays music.
- Code: MainActivity.kt (1,360 lines) is split into MainActivity, LibraryComponents, SettingsScreen, NowPlayingScreen, Splash and Theme. Behaviour is unchanged.
- Tests: the lyrics parser, info edits, playlist and play-count storage and the sleep timer are now covered by unit tests.

## 1.3.13 - Queue, reorder and speed
- New Queue screen (button on Now Playing): see what plays next, tap a song to jump to it, remove songs, drag the handle to reorder, and Clear upcoming.
- Playlists: drag the handle on a song to change its position. Handles show when the sort is Custom order and there is no search.
- Playback speed from 0.5x to 2x on Now Playing, with a switch to make the pitch follow the speed (nightcore style). The choice is remembered.

## 1.3.12 - Playlist menu
- Playlist screens now have the + (add songs), search and ⋮ buttons. The menu has Select, Shuffle all, Play next, Sort by, Rename, Add to queue, Add to playlist, Add to home screen and Delete list.
- Select mode lets you play next, queue, copy to another playlist or remove several songs at once.
- Add to home screen pins a shortcut that opens the playlist directly.
- Build: the CI now has the same English-only check as Shelf, and the repository has DEVELOPERS.md and a Download section in the README.

## 1.3.11 — Home screen
- New home screen with cards: Library, Folder, Favorite, Recent Play, Most Play, and your Playlists (create with +).
- Tap ⋮ on a song to add it to favorites or a playlist; a heart on the Now Playing page also toggles favorite.
- Back from the home screen exits; back from anywhere else returns to the previous page.

## 1.3.10 — Now Playing controls
- Now Playing page now has a seek bar (drag to jump) with elapsed and total time, repeat (off / all / one) and shuffle buttons, and the title and artist at the top.

## 1.3.9 — Media card
- Shows the standard media card in the notification shade and lock screen (previous, play/pause, next, seek bar). Tapping it opens the app. Asks for notification permission on Android 13+ the first time you play a song.

## 1.3.8 — Back navigation
- The system back gesture/button now returns to the previous page instead of closing the app. It exits only from the main Songs screen.

# Musvyra 1.3.4

- Reduced home-screen density: compact horizontal library filters, tighter header/search spacing, and smaller track rows.
- Made selected-folder filtering fail-safe: when Android OEM SAF document IDs do not match MediaStore paths, the full indexed library remains visible rather than returning an empty screen.
- Preserved the existing library, search, artwork, settings, and Novyra sections.

# Changelog

## 1.3.6 — Playback queue correctness
- Playback now queues the currently visible list, so searches and album/artist/folder views do not unexpectedly continue through unrelated library tracks.

## 1.3.2
- Precompute normalized search fields once per library refresh instead of rebuilding them on each keystroke.
- Improve relevance ranking and make album grouping distinguish albums by artist.
- Show a dedicated no-results state instead of the empty-library prompt when a search has no matches.
- Filter selected music folders using MediaStore relative paths and complete path-segment matching.
- Preserve the existing screens, settings, From Novyra section, playback, and artwork support.


## 1.3.1
- Improved token-based, accent-insensitive library search with relevance ranking.
- Added selectable music folders using Android Storage Access Framework persisted permissions.
- Added album artwork in track rows and playback metadata.
- Added “From Novyra” section in Settings.

1.3.0
- Refined the visual design across library, settings, mini-player, now-playing screen and splash screen.
- Prevented transient MediaStore query failures from clearing the cached music library.
- Serialized overlapping library scans.
- Matched playback transitions to stable media IDs instead of queue indices.
- Added MediaStore date-added metadata and Room migration for accurate Recently added sorting.
- Improved duration formatting and added production formatter tests.
- Added a clear audio-permission request state when access is denied.
- Excluded video media from the audio library even when the container extension is shared.
- Configured audio focus and pause-on-headphone-disconnect behavior in the playback engine.
- Removed unused Stash-era libraries to reduce build and dependency overhead.
- Updated Android Gradle Plugin to 8.6.1 for API 35.


## 1.2.0
- Expanded discovery from the filtered Audio.Media music collection to MediaStore.Files, including downloaded audio not flagged as `IS_MUSIC`.
- Added extension-based discovery fallback for common audio containers and codecs.
- Added debounced MediaStore change observation to refresh the library automatically after new shared-storage downloads are indexed.
- Kept private app-specific download directories outside the scan, respecting Android scoped-storage protections.

## 1.1.0
- Renamed the app to Musvyra and added a custom adaptive launcher icon.
- Added animated opening splash and screen transitions.
- Added persistent appearance, animation, composer and sorting settings.
- Improved library refresh to sync changed tracks without clearing the whole database first.
- Refined library and mini-player interface.

## 1.0.0
- Initial local music library and Media3 playback implementation.

## 1.3.3 - Media discovery and contrast fixes
- Read tracks from Android's dedicated `MediaStore.Audio.Media` collection instead of the generic Files collection.
- Keep an existing cached library when MediaStore temporarily returns an empty result.
- Improve selected-folder path matching for SAF tree URIs and Android 8/9 absolute paths.
- Set an explicit Compose Scaffold content color so text and icons remain visible on dark backgrounds.
- Define explicit foreground colors for the light color scheme as well.

## 1.3.5 — Library visual refresh
- Refined the app's dark palette and top-level brand header.
- Reworked library entries into a cleaner, compact artwork-and-metadata list with subtle separators.
- Reduced excess spacing between tracks to make long libraries easier to scan.
- Kept the existing playback, scanning, search, folder, and settings flows intact.
