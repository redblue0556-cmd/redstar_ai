# RedStar AI (v2.0.0)

RedStar AI is a modular native Android AI assistant rebuilt from scratch with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **DataStore**, **Firebase AI Logic** (no manual API keys required), **Firebase Firestore**, **Google Sign-In (Credential Manager)**, **MediaProjection**, **Storage Access Framework**, **SpeechRecognizer/TTS**, and **SYSTEM_ALERT_WINDOW** floating overlay.

## Architecture
- `ai/` — Firebase AI Logic engine (`gemini-4-hydrogen` with `ThinkingLevel.LOW` + automatic failover to `gemini-3.5-flash-lite` with `ThinkingLevel.MINIMAL`, streaming, vision, structured JSON schemas).
- `core/` — Obsidian/Crimson/Purple Material 3 theme, bundled Google Fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`), Markdown/code renderer, App Check helper, error mapper, document helper.
- `data/` — Room local database, DataStore preferences + daily guest limit, Firestore zero-trust repository (`users/{uid}/...`), Credential Manager Google Sign-In.
- `domain/` — Assistant modes, multi-model catalog, featured tools, study & settings models.
- `feature/` — Auth, Dashboard, Chat, History, Tools, Study Center, Vision, Documents, Voice, Research, Profile, Settings.
- `floating/` — Official `SYSTEM_ALERT_WINDOW` dark glassmorphic floating bubble + mini chat panel.
- `screenshot/` — Explicit-consent `MediaProjection` foreground capture service + in-memory store.
- `voice/` — On-device `SpeechRecognizer` (STT) and `TextToSpeech` (TTS).
- `security/` — Android Keystore AES-256-GCM helper. Zero provider API keys are stored in the APK.

## Identity
When asked who created it, the assistant answers: `"redblue0556 yang membuat saya."`

## GitHub Actions Setup
1. Open `app/google-services.json` from this project (or download it from Firebase Console project `gen-lang-client-0505586940` for `com.redstar.ai`).
2. Add its full JSON contents to GitHub → **Settings → Secrets and variables → Actions → New repository secret** named **`GOOGLE_SERVICES_JSON`**.
3. The workflow automatically restores `debug.keystore.base64` to `$HOME/.android/debug.keystore` so the APK matches the SHA-1 already registered in Firebase for Google Sign-In. (Optional: override with `DEBUG_KEYSTORE_BASE64` and `FIREBASE_APPLET_CONFIG_XML` secrets.)
4. For Firebase AI Logic App Check on a debug APK installed from GitHub Releases, copy the debug token from Logcat (`DebugAppCheckProvider`) and register it in **Firebase Console → App Check → Apps (`com.redstar.ai`) → Manage debug tokens**.


## GitHub Actions Setup
1. Open `app/google-services.json` from this project (or download it from Firebase Console project `gen-lang-client-0505586940` for `com.redstar.ai`).
2. Add its full JSON contents to GitHub → **Settings → Secrets and variables → Actions → New repository secret** named **`GOOGLE_SERVICES_JSON`**.
3. The workflow automatically restores `debug.keystore.base64` to `$HOME/.android/debug.keystore` so the APK matches the SHA-1 already registered in Firebase for Google Sign-In. (Optional: override with `DEBUG_KEYSTORE_BASE64` and `FIREBASE_APPLET_CONFIG_XML` secrets.)
4. For Firebase AI Logic App Check on a debug APK installed from GitHub Releases, copy the debug token from Logcat (`DebugAppCheckProvider`) and register it in **Firebase Console → App Check → Apps (`com.redstar.ai`) → Manage debug tokens**.

