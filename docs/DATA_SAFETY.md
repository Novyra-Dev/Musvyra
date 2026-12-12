# Data safety: answers for the Google Play form

Stash keeps all data on the device. Use these answers in Play Console > App content > Data safety.

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | **No** |
| Is all of the user data collected by your app encrypted in transit? | Not applicable (no data leaves the device) |
| Do you provide a way for users to request that their data be deleted? | Not applicable (no data is collected). Users delete items in the app or uninstall it |
| Data types collected | **None** |
| Data types shared | **None** |

Notes for the review:
- The APK declares no INTERNET permission (CI checks this on every build).
- No advertising ID, no analytics SDK, no crash-reporting SDK.
- OCR uses the bundled ML Kit model, which runs fully on the device.
- Permissions: `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, biometrics (`USE_BIOMETRIC`, added by the AndroidX Biometric library).
- Privacy policy URL: link to `PRIVACY.md` in the repository (or its rendered GitHub page).
