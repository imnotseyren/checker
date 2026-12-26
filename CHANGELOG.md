# Changelog
All notable CHECKER changes are documented here.
## [1.0.0] - Initial development build
### Added
- Dark minimal setup screen and Gemini API-key configuration.
- Movable floating gradient widget.
- Android MediaProjection consent and foreground notification.
- On-device ML Kit text recognition.
- Gemini 3.8 Flash analysis for topic, question, choices, answer, and explanation; API key sent in an HTTP header.\n- Safer MediaProjection cleanup to avoid repeated shutdown callbacks.
- Temporary floating answer card that disappears after 3 seconds.
### Notes
- Requires Android overlay and screen-capture permissions.
- Requires a user-supplied Gemini API key; no key is bundled.
- Initial implementation; build and physical-device validation remain required.
