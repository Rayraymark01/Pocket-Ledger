# Pocket Ledger — Android APK Project

Package ID: `com.studio.pocketledger`  
Version: `1.0.0` (code `1`)

## Option 1: Build APK in the Cloud (No Android Studio Required)

1. Create a new repository on [GitHub](https://github.com/new) (public or private).
2. Extract this ZIP and push (or upload) all files — including the hidden `.github/workflows/build-apk.yml` file — to the repository.
3. Open the **Actions** tab in your GitHub repository.
4. Wait ~2–3 minutes for **Build Android APK** to finish with a green checkmark.
5. Download the **pocket-ledger-debug-apk** artifact, unzip it on your Android phone, and tap `app-debug.apk` to install.

## Option 2: Build Locally in Android Studio

1. Open [Android Studio](https://developer.android.com/studio).
2. Choose **Open** and select this extracted project folder.
3. Wait for Gradle Sync to complete.
4. Connect your Android phone (with USB Debugging enabled) and click **Run**, or choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

## What's Included

- `app/src/main/assets/www/` — Your web app source files
- `app/src/main/java/com/studio/pocketledger/MainActivity.java` — Native Android WebView wrapper with file upload, back navigation, and permissions
- `app/src/main/AndroidManifest.xml` — Permissions, orientation, hardware acceleration, and theme settings
- `app/src/main/res/mipmap-*/` — Launcher icons generated at every Android density
- `.github/workflows/build-apk.yml` — Ready-to-run cloud APK compiler
