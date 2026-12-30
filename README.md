# TwoWay Talk

Free, ad-free Android app for live two-way voice translation, face to face.
You speak your language, the other person hears theirs, and back again.

- Kotlin + Jetpack Compose, Android 8.0 (API 26) and newer
- Listening: Android's built-in speech recognizer (offline where the phone has the pack)
- Translation: Google ML Kit on-device translation (one-time pack download per language)
- Speaking: natural offline voices with the open-source sherpa-onnx engine (Piper voices), with the phone's own text-to-speech as backup
- No account, no ads, no tracking

## Build

GitHub Actions builds the APK and AAB on every push (`.github/workflows/android.yml`).
The sherpa-onnx library (Apache 2.0) is downloaded during the build.

Release signing uses these repository secrets when they exist:
`TWT_KEYSTORE_BASE64`, `TWT_KEYSTORE_PASSWORD`, `TWT_KEY_ALIAS`, `TWT_KEY_PASSWORD`.
Without them the workflow builds unsigned release files.

BYK · All Rights Reserved · bkar.dev@gmail.com
