# Life Manager Android app

This is a native Android client for the authentication and savings endpoints in `life-manager-backend.zip`. It supports account registration/sign-in, savings totals, listing transactions, and adding or deleting transactions.

## Build

Open this `android` directory in Android Studio and build the `app` debug variant. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Prebuilt debug APK: [`app-debug.apk`](app/build/outputs/apk/debug/app-debug.apk). It supports Android 8.0 (API 26) and newer.

## Connect to the backend

On the sign-in screen, enter the backend base URL:

- Android emulator: `http://10.0.2.2:8080`
- Deployed backend: its HTTPS URL, such as `https://api.example.com`

The app stores the URL and access token on the device. The backend must be running and configured with its database and JWT secret. The app only accepts plain HTTP for the Android emulator's `10.0.2.2` address; use HTTPS for all other servers.
