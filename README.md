# ARROW AI — Personal AI Companion for Android

**Tagline:** *Think Faster. Go Further.*

ARROW AI is a native Android AI assistant built in **pure Java** and **Android XML layouts** (MVVM architecture), combining online Groq cloud inference (via a secure Node.js Express proxy) with offline on-device **Gemma 4 E4B-it** inference via **Google LiteRT-LM**, plus native voice input/output and Room SQLite persistence.

---

## Architecture & Key Features

- **Pure Java + XML (MVVM):** Zero Kotlin source files, zero Jetpack Compose, zero Flutter. Responsive layouts (`values-sw600dp`, `layout-sw600dp`) and edge-to-edge WindowInsets support.
- **Navigation & Workspace:**
  - **New Chat / Main Dashboard:** ChatGPT-inspired greeting, starter prompt cards, model & routing selector bottom sheet, live Online/Offline status pill, Markdown + Prism4j code syntax highlighting, copy, regenerate, stop generation, delete message, file attachments (SAF), voice input, and TTS playback.
  - **Library:** Saved conversations, uploaded documents, saved code snippets, and bookmarks organized into customizable folders with real-time search, rename, move, and delete.
  - **Recent Conversations:** Persisted in Room SQLite (`arrow_ai.db`) and restored automatically across app restarts.
  - **Settings:** General, AI Models (online selector + Gemma 4 E4B-it download/import/unload/delete), AI Configuration (proxy URL & live test + LiteRT-LM CPU/GPU/NPU backend), Voice (auto-speak, speed, language, TTS voice profile), Appearance (Obsidian Dark theme, Purple/Cyan accent, font scaling), Privacy (context memory toggle, clear history, delete all local data), and About (version, credits, open-source licences).
- **Hybrid AI Controller (`HybridAiController`):**
  - **Auto mode:** Routes to Groq when internet is available, seamlessly falls back to local Gemma 4 E4B-it on offline/Groq errors, or explains device compatibility/configuration clearly when offline AI is unavailable.
  - **Manual Online / Offline modes:** Instant switching without losing conversation history.

---

## Gemma 4 E4B-it Offline Compatibility & Artifact Notes

- **Required Format:** Google LiteRT-LM (`com.google.ai.edge.litertlm:litertlm-android:0.21.0`) **does not load `.gguf` files directly**. It requires the `.litertlm` bundle format.
- **Verified Official Artifact:** [`litert-community/gemma-4-E4B-it-litert-lm`](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm) (Apache 2.0, un-gated), distributing **`gemma-4-E4B-it.litertlm`** (~3.66 GB: ~2.24 GB text decoder + ~0.67 GB memory-mapped embeddings + on-demand vision/audio weights).
- **Loading Options in App:**
  1. **Direct Download:** **Settings → AI Models → Download** downloads `gemma-4-E4B-it.litertlm` with resume support directly into app-private storage (`files/models/`).
  2. **Sideload / Import:** **Settings → AI Models → Import File** imports a `.litertlm` bundle from device storage (`.gguf` files are explicitly rejected with guidance).
- **Converting Custom Checkpoints:** If converting from raw weights rather than using the official `.litertlm` bundle, export quantized LiteRT-LM weights using Google's `ai-edge-torch` / `litert-lm` converter toolchain into `.litertlm`.
- **Device RAM Guardrails:** Gemma 4 E4B-it requires 64-bit `arm64-v8a` (or `x86_64`) and ~5–6+ GB of runtime memory (8+ GB device RAM recommended). On 4 GB / 6 GB RAM phones (or 2 GB emulators), `DeviceCompatibilityChecker` blocks E4B loading with an explicit compatibility explanation rather than crashing, while keeping all online Groq, Room, Library, Settings, and Voice features operational.

---

## Setup & Build Instructions

### 1. Secure Groq Backend Proxy (Separate Repo: `arrow-ai-backend`)
The backend proxy lives in its own repository ([`arrow-ai-backend`](https://github.com/kirthikthiru2-netizen/arrow-ai-backend)). No API keys are embedded in the Android APK. The proxy reads `GROQ_API_KEY` or comma-separated `GROQ_API_KEYS` (with automatic rate-limit rotation) from `ENV_PATH` (or local `.env`):

```powershell
cd backend
npm install
npm start
```

Verify proxy health:
```powershell
Invoke-RestMethod http://127.0.0.1:3000/health
```

- Android Emulator reaches host proxy at `http://10.0.2.2:3000/`.
- Physical device on USB can use `adb reverse tcp:3000 tcp:3000` (with `http://127.0.0.1:3000/`) or your LAN IP in **Settings → AI Configuration → Backend URL**.

### 2. Build & Test Android App
Ensure `JAVA_HOME` points to Android Studio's JBR (`C:\Program Files\Android\Android Studio\jbr`) and `local.properties` points to your Android SDK:

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
.\gradlew.bat connectedDebugAndroidTest   # With emulator or device connected
```

### 3. Build & Verify Signed Release APK
Place your keystore file and gitignored `keystore.properties` at the repository root:

```properties
storeFile=keystore/arrow-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=arrow_release
keyPassword=YOUR_KEY_PASSWORD
```

Then build and verify:

```powershell
.\gradlew.bat assembleRelease
apksigner verify --print-certs app\build\outputs\apk\release\app-release.apk
```
