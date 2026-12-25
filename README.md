# CHECKER

CHECKER is an Android chess practice and position-review app.

## Version 0.6.0

- Select a saved chessboard image from the device.
- Preview the selected image before analysis.
- Use Gemini vision to recognize the board and produce a FEN position.
- Validate the basic FEN structure before requesting analysis.
- Request up to three cached Stockfish evaluation lines from the Lichess Cloud Evaluation API.
- Show the engine's first move in UCI notation, evaluation, depth, node count, and principal variation when available.
- Report clearly when the exact position has no cached engine evaluation; CHECKER does not invent a move.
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

## Analysis limitations

Gemini is used only to read the saved board image. The move recommendation comes from Lichess's cached Stockfish evaluations, not from Gemini. The cloud endpoint only has evaluations for positions already in its cache; an uncached position returns no recommendation. This release does not run a fresh Stockfish search locally.

A board image cannot reliably reveal castling rights, en-passant state, or sometimes whose turn it is. CHECKER asks the vision model not to guess unknown rights, but the resulting FEN still needs to be checked against the original puzzle or study. A syntactically valid FEN is not proof that every position detail was recognized correctly. UCI notation (for example, e2e4) identifies a move by its starting and ending squares.

## Privacy and credential handling

The Gemini key is encrypted using an AES-GCM key held by Android Keystore. The plaintext key is only read into memory when a request is made and is sent to Google over HTTPS. The key is not stored in GitHub or the APK. Keep the key private and restrict it to the Gemini API.

The selected image is sent to Google's Gemini API for board recognition. The recognized FEN is sent to Lichess for cached evaluation. Do not select private images or images you do not have permission to share.

## Build

GitHub Actions builds a debug APK on pushes to `main`.

- Application ID: `com.imnotseyren.checker`
- Minimum Android: 8.0 (API 26)
- Compile / target SDK: 35
- Java: 17
