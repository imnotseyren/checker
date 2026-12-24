# check

A personal Android practice and revision assistant designed for the TECNO POVA 7.

## Current implementation

- Movable floating blue stick-figure widget, kept separate from the control-center activity.
- Tapping the figure launches a transparent capture-only activity alias; it does not display the check control-center UI or navigate the user into it.
- After Android's required MediaProjection consent, the capture-only activity moves behind the app the user was viewing and closes after the result or an error is delivered.
- User-initiated, one-frame Android screen capture using MediaProjection.
- Screenshot is saved briefly in the app's private cache directory; only its file path is passed between app components.
- Gemini vision request analyzes the screenshot itself, including the page or quiz title, subject context, instructions, question number, question, and lettered answer choices.
- The model must return a visible choice and matching choice text; the app checks that the selected letter and text agree.
- A compact floating answer bubble appears for three seconds; capture and API failures are also surfaced there instead of being hidden in the control-center screen.
- Manual practice-question and multiple-choice text entry is also supported.
- Android capture errors and Gemini request failures display an in-app message.

## Build requirements

- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- Android SDK 35
- JDK 17
- Gradle 8.9 (the GitHub Actions workflow installs this version)

Create a `local.properties` file in the project root (do not commit it) and add:

```properties
GEMINI_API_KEY=your_api_key_here
```

Then run:

```bash
gradle --no-daemon :app:assembleDebug
```

## Important security and privacy notes

- MediaProjection requires the user to approve screen capture through Android's system prompt. Android may require renewed approval for a later capture session.
- A screenshot is sent to the configured Gemini API for analysis only after the user initiates capture. Avoid capturing private or sensitive information.
- The API key is currently compiled into the personal-use APK and can be extracted by someone who obtains the APK. Do not distribute this build or use a valuable/shared API key; a secure backend is needed before public release.
- The app is intended for practice, revision, and learning outside active tests or assessments.

## Verification status

GitHub Actions verifies that the debug APK compiles. Actual screen capture, live Gemini responses, overlay behavior, and response time still require testing on a physical Android device with a valid API key.
