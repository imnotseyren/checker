# CHECKER Changelog

## 0.6.0 — 2026-12-25

### Added
- Gemini vision extracts a FEN position from a saved chessboard image instead of directly guessing a move.
- Basic FEN structure checks before requesting analysis.
- Lichess Cloud Evaluation lookup for cached Stockfish analysis.
- Results show the top UCI move, evaluation, depth, node count, and up to three principal variations when available.
- Clear handling for uncached positions, rate limits, and malformed analysis responses.

### Changed
- Move recommendations now come from cached Stockfish analysis rather than a general vision-language model.
- CHECKER explicitly reports when no cached engine evaluation is available.

### Limitations
- This release does not run Stockfish locally or calculate fresh evaluations for uncached positions.
- Image recognition cannot reliably infer all historical position metadata, especially castling rights and en-passant state.
- No live screen capture, floating overlay, or active-match move assistance.

## 0.5.0 — Saved-position practice analyzer

- Added saved chessboard image selection and preview.
- Added Gemini vision analysis for saved practice positions.
- Added encrypted on-device Gemini API-key storage using Android Keystore.
- Added oversized-image handling, progress state, and readable errors.
- Removed live screen capture and floating overlay functionality.

## 0.4.0

- Added Gemini image-analysis integration.
- Added on-device encrypted API-key storage.
- Added initial Android setup UI and capture workflow (later removed in 0.5.0).
