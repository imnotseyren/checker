# CHECKER

CHECKER is an Android chess practice analyzer. It uses Google's Gemini 3.8 Flash vision model to inspect an image that the user deliberately selects from saved files.

## Version 0.5.0

- Select a saved chessboard image from the device.
- Preview the selected image before analysis.
- Analyze saved puzzles, study positions, or completed-game positions with Gemini 3.8 Flash.
- Show one move in standard algebraic notation.
- Enter the Gemini API key in the app; it is encrypted locally with Android Keystore.
- Handle oversized images by decoding them at a reduced resolution.
- Show progress and readable errors.
- No screen capture, floating overlay, or live-match move assistance.

## First-time setup

1. Create a Gemini API key in Google AI Studio.
2. Install and open CHECKER.
3. Paste the key into the password field and tap **Save Gemini key**.
4. Choose **Choose saved chessboard image** and select a saved puzzle or study position.
5. Confirm the full board is visible, then tap **Analyze practice position**.

## Privacy and credential handling

The Gemini key is encrypted using an AES-GCM key held by Android Keystore. The plaintext key is only read into memory when a request is made and is sent to Google over HTTPS. The app does not put the key in GitHub or in the APK. Keep the key private and restrict it to the Gemini API.

The selected image is sent to Google's Gemini API for analysis. Do not select private images or images you do not have permission to share.

## Accuracy limitations

Gemini is a general vision-language model, not a dedicated chess engine. It can misread board orientation or pieces and may recommend an illegal or suboptimal move. If the board is unclear, CHECKER should report that it cannot determine a reliable move. Verify any suggested move with a chessboard or dedicated chess analysis tool.

## Build

GitHub Actions builds a debug APK on pushes to `main`.

- Application ID: `com.imnotseyren.checker`
- Minimum Android: 8.0 (API 26)
- Compile / target SDK: 35
- Java: 17

