# CHECKER

CHECKER is a personal Android chess-position assistant powered by Google's Gemini 3.8 Flash vision model.

## Version 0.4.0

- Android/Kotlin app with a draggable floating pawn widget.
- Android MediaProjection screen-capture session.
- Tap the pawn to capture the latest screen frame without opening CHECKER or leaving the foreground app.
- Send the captured image to Gemini for board recognition and move analysis.
- Display only the returned chess move in a small floating bubble.
- Choose whether you are playing White or Black in the setup screen.
- Enter the Gemini API key inside CHECKER; it is encrypted with Android Keystore on the device.
- No API key is committed to GitHub or embedded in the APK.

## First-time setup

1. Create a Gemini API key in Google AI Studio. Restrict the key to the Gemini API.
2. Install and open CHECKER.
3. Paste the key into the password field and tap **Save Gemini key**. The key is encrypted locally with Android Keystore; it is not sent to GitHub.
4. Choose whether you are playing White or Black.
5. Grant **Display over other apps** permission.
6. Tap **Start capture session** and approve Android's screen-capture prompt.
7. Return to the chess app. The pawn remains on top; tap it to analyze the current board.
8. The floating result bubble shows only the move and disappears after a few seconds.

## Android permission behavior

- Overlay permission is an app setting and can remain enabled.
- Android requires explicit MediaProjection consent for each new capture session. Android does not offer a permanent "always allow screen capture" grant. One approval keeps the capture session active until it is stopped or revoked.
- Android shows an ongoing foreground-service notification while screen capture is active.
- Reopen CHECKER and press **Stop CHECKER**, or stop screen sharing from Android's system controls.

## Privacy and credential handling

The Gemini key is encrypted using an AES-GCM key held by Android Keystore. The plaintext key is only read into memory when a request is made and is sent to Google over HTTPS. Do not share your key with anyone. Restrict it to the Gemini API and monitor its usage.

## Limitations

Gemini is a general vision-language model, not a dedicated chess engine. It can misread pieces, board orientation, whose turn it is, or recommend an illegal/suboptimal move. Treat the returned move as AI output, not guaranteed chess truth.

## Build

A GitHub Actions workflow builds a debug APK on pushes to `main`.

- Application ID: `com.imnotseyren.checker`
- Minimum Android: 8.0 (API 26)
- Compile / target SDK: 35
- Java: 17
