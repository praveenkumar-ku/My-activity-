# Life Manager Android app

This is a native Android client with offline SQLite storage for daily reports, savings, income and expenses, skills, education, study plans, timetables, tasks, events and goals. It also includes progress/history, profile preferences, JSON backup/restore, calendar handoff and local reminders. The supplied backend currently supports only account authentication and savings transactions.

## Build

Run `./gradlew clean test assembleDebug` from this directory or open it in Android Studio. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The repository's Android APK workflow also uploads this file as a downloadable build artifact.

Prebuilt debug APK: [`app-debug.apk`](app/build/outputs/apk/debug/app-debug.apk). It supports Android 8.0 (API 26) and newer.

## Connect to the backend

Cloud sign-in is optional. Enter a backend HTTPS base URL on the sign-in screen:

- Use the backend's HTTPS URL, such as `https://api.example.com`.

The app rejects cleartext traffic. The backend must be deployed behind HTTPS and configured with its database and JWT secret. The access token is encrypted with Android Keystore; local planner records remain on-device and are not uploaded to the backend.

## Reminders and backups

Grant notification permission when asked to receive scheduled reminders. Events can be handed to the device's calendar app. Export or restore JSON backups from **More → Export local data / Restore local data**; backups exclude cloud credentials and the backend URL. Restoring a backup leaves the current backend URL unchanged.

## Release builds

Android Studio can build a release APK after configuring a private signing key in the app's `signingConfigs`. Keep release keys and passwords out of source control. The checked-in debug APK is debug-signed and is not a Play Store release.
