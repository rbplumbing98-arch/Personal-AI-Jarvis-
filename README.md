# J.A.R.V.I.S. Android — Quantum Core

Android voice assistant with Quantum Core, persistent Memory Centre, local Qwen GGUF inference, hybrid QwenCloud + offline Qwen routing, optional NVIDIA/Anthropic backup providers, ElevenLabs speech, voice recognition, notification reading, media controls, navigation, and CastPlay.

## Hybrid Qwen brain

The offline model is Qwen2.5 3B Instruct in Q4_K_M quantization (approximately 1.93 GB). Allow at least 3 GB of free storage for the download and app overhead; runtime memory needs depend on the phone and context size.

- **Default mode: Hybrid.** JARVIS tries QwenCloud first, then configured NVIDIA/Anthropic backups, then the on-device Qwen2.5 3B GGUF model.
- **Offline mode.** Select `local` in Settings or disconnect the network. Local commands, saved memories, and the downloaded GGUF model continue to work without an API key.
- **Online Qwen.** Add a QwenCloud / Alibaba Model Studio API key in Settings. The key is encrypted with Android Keystore AES-GCM and is never stored in the repository.
- **Regional endpoint.** Singapore is prefilled: `https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1`. API keys are region-specific; use the matching regional endpoint for your key.
- **Default online model:** `qwen3.7-plus`. Change it in Settings if your account exposes another model.
- **Offline model:** The existing model manager downloads Qwen2.5 3B Instruct Q4_K_M GGUF (about 1.93 GB) to private app storage. It is not bundled in the APK.
- **Memory and conversation:** Existing Memory Centre entries and recent conversation history are passed as context to both brains. Existing stored memories are preserved.
- **Friday voice:** Qwen generates text only. It does not replace or modify ElevenLabs or Android offline speech settings.

## Configure Qwen

1. Open J.A.R.V.I.S. → Settings.
2. Set AI mode to `hybrid`.
3. Paste your QwenCloud API key. Keep it private.
4. Confirm the base URL matches the region where the key was created (Singapore is prefilled).
5. Keep model `qwen3.7-plus`, or select a model enabled for your account.
6. Install the offline Qwen model from the AI / MODELS screen for automatic fallback.

A QwenCloud API key and online inference may be subject to account quotas, billing, or free-tier limits. The offline GGUF model does not require an API key.

## Build

Open in Android Studio with JDK 17 and Android SDK 35, or run the GitHub Actions workflow **Build and release JARVIS Android APK**. A successful workflow uploads a `jarvis-debug-<run>` or `jarvis-release-<run>` APK artifact. Stable in-place updates require the same release signing key used for the installed app; without configured signing secrets, GitHub Actions builds a debug APK that cannot update a separately signed release installation.

## Voice setup

Open J.A.R.V.I.S. Settings, enter your ElevenLabs API key and voice ID, then use the online voice test. Keep the API key private. When ElevenLabs is unavailable, Android text-to-speech remains the fallback. Qwen integration does not change the selected Friday-inspired voice.

## Existing capabilities

Local commands, notes, saved memories, taught phrases, recent conversation context, voice recognition, notification reading, media controls, navigation/dialler shortcuts, optional NVIDIA NIM and Anthropic providers, ElevenLabs speech, and CastPlay are retained. Speech recognition uses the Android speech provider with en-GB locale. Offline recognition depends on installed language packs. Notification reading requires Notification Access. An always-on Hey J.A.R.V.I.S. wake-word engine is not yet implemented.
