# CHECKER
A lightweight Android floating screen-reading assistant. Tap the movable floating icon, approve Android's capture prompt, and CHECKER reads visible text with on-device ML Kit before sending the extracted question to Gemini.
## Features
- Dark minimal setup screen and compact floating gradient widget.
- Drag the widget around the screen.
- Android MediaProjection capture with system consent.
- On-device text recognition; screenshots are not saved by CHECKER.
- Gemini analysis for topic, question, choices, answer, and explanation.
- Temporary answer card.
## Setup
1. Open in Android Studio with JDK 17 and Android SDK 35.
2. Sync Gradle and build the app debug configuration.
3. Install on an Android device.
4. Open CHECKER and save your own Gemini API key.
5. Grant overlay permission and enable the floating widget.
6. Tap C and approve Android's screen-capture prompt.
## Build
With Gradle 8.9+ installed: `gradle assembleDebug`
## Privacy and limitations
Android's system consent prompt and capture indicator are mandatory and are not bypassed. OCR is on-device. Extracted text is sent to Google's Gemini API using the key you configure. Screen content may contain private information; do not capture sensitive material.
## Validation status
Initial source implementation committed. A successful Android build and real-device test have not yet been confirmed.
