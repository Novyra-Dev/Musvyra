# Contributing

- Open an issue before large changes.
- Build: Android Studio (JDK 17). Run `gradle :app:testDebugUnitTest` before sending a PR (there is no Gradle wrapper).
- Rules that will not change: **no INTERNET permission, no analytics, no proprietary services in the core app.**
- Keep logic that can be pure Kotlin out of Android classes so it stays unit-testable.
- If you change the database, bump the version, add a migration and a `MigrationTest` case, and commit the new `app/schemas/*.json`.

## Developer notes
- Search uses FTS4 via Room (`@Fts4`). Room has no FTS5 annotation, and platform FTS5 is not guaranteed on all API levels.
- F-Droid: ML Kit is a proprietary dependency and is flagged as NonFreeDep. OCR sits behind the `OcrEngine` interface (`di/AppModule.kt`), so an F-Droid flavor can bind a Tesseract implementation. The manifest strips INTERNET and ACCESS_NETWORK_STATE in case a library merges them in. Verify with `aapt dump permissions app-release.apk`.
- Database schema is v7 with real migrations (tested in `MigrationTest`). Schema JSONs are exported to `app/schemas`.
