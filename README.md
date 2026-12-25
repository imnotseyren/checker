# CHECKER

CHECKER is a personal Android chess-position assistant powered by Google's Gemini 3.8 Flash vision model.

## Version 0.3.0

- Android/Kotlin app with a draggable floating pawn widget.
- Android MediaProjection screen-capture session.
- Tap the pawn to capture the latest screen frame without opening CHECKER or leaving the foreground app.
- Send the captured image to Gemini for board recognition and move analysis.
- Display only the returned chess move in a small floating bubble.
- Choose whether you are playing White or Black in the setup screen.
- Network analysis runs off the main thread.
- API key is read from local.properties and excluded from Git.

## Setup

1. Open this repository in Android Studio.
2. Create a Gemini API key in Google AI Studio.
3. Create `local.properties` in the repository root (do not commit it) and add:

```properties
GEMINI_API_KEY=YOUR_GEMINI_API_KEY
```

4. Sync Gradle and build/run the app on your Android device.
5. Grant "Display over other apps" permission.
6. Choose your side and start a screen-capture session.
7. Approve Android's screen-capture prompt. Return to your chess app; the pawn stays on top.
8. Tap the pawn to request analysis. The move bubble disappears after a few seconds.

## Android permission behavior

- Overlay permission is a one-time app setting and can remain enabled.
- Android requires explicit MediaProjection consent for each new capture session. The operating system does not provide a permanent "always allow screen capture" grant. One approval keeps the capture session active until it is stopped or revoked.
- Android shows an ongoing foreground-service notification while screen capture is active. Reopen CHECKER and press Stop CHECKER, or stop screen sharing from Android's system screen-capture controls.

## Important credential warning

This personal-build setup injects the Gemini API key into the APK at build time. Someone who obtains the APK may be able to extract the key. Keep the APK private, restrict the key to the Gemini API, and monitor its usage. Do not publish this build. A distributable app should route requests through a protected backend or another supported credential design.

## Limitations

Gemini is a general vision-language model, not a dedicated chess engine. It can misread pieces, board orientation, whose turn it is, or recommend an illegal/suboptimal move. Treat the returned move as AI output, not guaranteed chess truth.

## Build

A GitHub Actions workflow builds a debug APK on pushes to `main`.

- Application ID: `com.imnotseyren.checker`
- Minimum Android: 8.0 (API 26)
- Compile / target SDK: 35
- Java: 17
