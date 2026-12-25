# CHECKER

A small Android chess-practice helper.

## Current milestone: 0.1.0

- Android project structure initialized.
- Practice-position image picker added.
- Minimal move-only result area added.
- No AI model is bundled; the intended design is to call an existing AI provider.

## Current limitations

- AI image analysis is not connected yet. The app does not invent a move or display a fake recommendation.
- This milestone uses a saved practice/puzzle image selected by the user. It does not capture another app's live screen, create a floating overlay, or provide move suggestions during active online games.
- An AI provider and its secure credential strategy must be selected before network analysis can be implemented. Never commit API keys to this repository.

## Build

Open the repository in Android Studio (recent version with Android Gradle Plugin 8.7.3 support), allow Gradle sync, then run the `app` configuration on an Android device or emulator.

Package: `com.imnotseyren.checker`
Minimum Android: 8.0 (API 26)
Target SDK: 35
