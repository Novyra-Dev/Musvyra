# Changelog

## 1.3.0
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
