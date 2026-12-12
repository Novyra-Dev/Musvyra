# Changelog

## 0.6.0
- Fix: copying two secrets within 45 seconds no longer clears the second one early. The clear timer always runs 45 seconds after the last copy.
- Clipboard tile in Quick Settings now shows as active when the clipboard has something to save.
- Settings are centred and limited to 640 dp wide, so they read well on tablets.
- Confirmation before deleting or archiving: swiping on Home asks first, and Delete in Archive and Delete forever in Trash ask first.
- Errors in background cleanup (trash, images, secret scrub) are now logged instead of silently ignored.
- Faster scrolling: code and search highlights are no longer recalculated on every redraw; the thumbnail cache follows the phone's memory size.
- Faster lists: new database index for the main list (database version 9, migrates automatically, no data changes).
- Fix: the clipboard button waits for the saved setting before it decides between one tap and review, so the first use after a restart follows the chosen mode.
- New setting: Settings > Capture > Clipboard button. "One tap" (default) pastes and saves straight away, as before. "Review first" opens the capture sheet with the clipboard text filled in, so you can edit it before saving.

## 0.5.0 - 2026-12-09
Note: the app ID is now `dev.stash.app`. Installs under the old ID are a separate app: export an encrypted backup first, then install this version and import it.
Versions 0.4.2 to 0.4.4 were not documented here.

- This version uses one fixed signing key for every build, kept in GitHub secrets. Each new APK installs over the previous one as an update. CI publishes the release APK to GitHub Releases. Fix: Hilt compiler artifact name.
- Fix: the release APK built without a signing key was unsigned and failed to install ("App not installed as package appears to be invalid"). It is now always signed (fixed key if set, otherwise the debug key).
- Opening animation; Settings > Storage > "Move to SD card" (opens Android app info; works only where the phone supports it); "from Novyra" at the bottom of Settings; smaller APK (ARM only).
- Trash: deleting an item moves it to the trash (Settings > Trash). Restore it, delete it for good, or empty the trash; items are removed automatically after 30 days. Items in the trash are not included in backups. Database schema v8.
- Builds can be signed with a fixed key kept in GitHub secrets, so a new APK installs over the old one; CI also publishes the optimized release APK.
- Renamed the app to Stash (applicationId `dev.stash.app`). New license text (MIT + name condition), PRIVACY.md and Play data-safety answers.
- Removed the unfinished local-AI (LLM) feature entirely. Database schema v7 drops its tables; leftover model files and settings are deleted on first launch.
- Share: saves text + title + link together, supports several images at once (and text with images, which used to drop the text), site-name tag for embedded links, "Paste copied post text" button.
- Quick capture: Quick Settings tile and launcher shortcut; "Save clipboard" tile and shortcut.
- Home: chat-style input bar at the bottom replaces the "+" button.
- Home: tidier search bar and filters; Settings regrouped.
- Fix: missing `Intent` import in `MainActivity`.

## 0.4.1
- Reminders, encrypted backup, secret items, OCR, boards, Markdown export, detail screen, archive, themes.
- Database schema v6.

Earlier versions were internal.
