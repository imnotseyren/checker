# check

A personal Android practice and learning assistant for the TECNO POVA 7.

## Current MVP
- Small movable floating widget.
- Opens a dedicated practice screen when tapped.
- Practice question and multiple-choice input.
- Gemini-powered answer reasoning, displaying a concise choice letter.
- Gemini API key is read from local Gradle configuration and is never committed.

## Planned next
1. Add user-initiated screen capture with Android MediaProjection consent.
2. Extract visible text with Google ML Kit Text Recognition.
3. Parse the question and choices for the practice screen.
4. Add capture/OCR error handling, accessibility sizing, and device testing.

## Build setup
- Android Studio / Android Gradle Plugin
- Kotlin
- Android SDK 35
- JDK 17

Create a `local.properties` file in the project root (do not commit it) and add:

```properties
GEMINI_API_KEY=your_api_key_here
```

Then build the `:app:assembleDebug` Gradle task.

**Use note:** This app is intended for practice, revision, and learning outside active tests or assessments. Screen capture will require an explicit Android permission prompt.
