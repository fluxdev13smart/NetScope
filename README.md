# NetScope Android project

This is a native Android Studio project for NetScope, a privacy-focused local network information app.

## Build an APK
1. Install Android Studio on a computer.
2. Open this folder as an existing project.
3. Allow Gradle to sync and install Android SDK Platform 35 if prompted.
4. Choose Build > Build Bundle(s) / APK(s) > Build APK(s).
5. The debug APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

## Privacy notes
- No analytics, ads, account system, or cloud upload code is included.
- The app reads Wi-Fi connection details locally.
- Device discovery attempts local reachability checks. Android and router settings can prevent some devices from responding.
- No speed-test feature is included in this initial build because a speed test necessarily contacts a remote test endpoint. It should be added only with a clearly disclosed, selectable test server.

## Current limitations
- Wi-Fi scan lists and signal/channel analysis are not implemented yet.
- Android version, permission state, router isolation, and device firewall rules affect discovery.
- The project has not been compiled or tested on a physical device in this environment.
