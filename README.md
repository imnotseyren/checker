# CHECKER

CHECKER is an Android chess **practice and puzzle** image analyzer. It uses Google Gemini 3.8 Flash for image reasoning and displays only the move notation when analysis succeeds.

## Version 0.2.0

- Native Android/Kotlin project.
- Import a saved JPG, PNG, or WebP chessboard image.
- Choose White or Black to move.
- Send the selected practice image to Gemini.
- Display a single SAN move (for example, `Nf6`) or a clear error.
- Network calls run off the main thread.
- API key is excluded from Git through `.gitignore`.

## Configure Gemini locally

1. Create a Gemini API key in Google AI Studio.
2. In the project root, create `local.properties`.
3. Add:

```properties
GEMINI_API_KEY=YOUR_GEMINI_API_KEY
```

4. Keep `local.properties` private. Never commit or share it.

**Credential warning:** this personal-build configuration injects the key into the APK at build time. Anyone who obtains the APK may be able to extract it. Use only for a private test build; do not publish or distribute this APK. A public release needs a protected backend or another supported credential design.

## Build

Open the repository in Android Studio, allow Gradle sync, and run the `app` configuration on an Android device or emulator.

A GitHub Actions workflow also attempts a debug build on pushes to `main`.

- Application ID: `com.imnotseyren.checker`
- Minimum Android: 8.0 (API 26)
- Compile / target SDK: 35
- Java: 17

## Scope and limitations

This version is for saved chess puzzles and offline practice positions. It does not capture another app's live screen, show a floating move recommendation over a chess app, or provide move suggestions during active online matches.

Gemini is a vision-language model, not a chess engine. Its suggested move can be mistaken or illegal. Verify positions and moves when studying; this version does not independently validate legality with a chess rules engine.
