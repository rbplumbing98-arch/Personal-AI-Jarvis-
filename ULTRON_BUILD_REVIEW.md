# Jarvis Ultron Build Review and Integration Plan

## Decision

Use the uploaded `code.design.Jarvis.sh` as a reference implementation only. Do not replace the existing Android app with the generated project.

The uploaded script creates a separate minimal Android application with the same package namespace/application ID family. It is not a safe drop-in update for the existing JARVIS installation: it resets versioning, has no release signing configuration, and would risk an incompatible install/update path.

## What the reference build contributes

- A compact native Kotlin command router.
- A simple Android app launcher and explicit action intents.
- A small arithmetic parser.
- A basic OpenAI-compatible chat client.
- A basic ElevenLabs text-to-speech path with Android TTS fallback.
- A concise Ultron-inspired system personality.

## Gaps and risks found in the reference build

1. **No embedded offline LLM.** Its offline brain is a fixed command router. Open-ended questions require a configured cloud API key.
2. **Speech recognition is not guaranteed offline.** Android `SpeechRecognizer` may rely on the installed recognition provider and network.
3. **Slow voice fallback.** ElevenLabs uses a 15-second connection timeout and 60-second read timeout before falling back to local TTS.
4. **Weak voice selection.** It selects an English voice using arbitrary name fragments and US locale; it does not reliably select a British voice.
5. **No durable conversation memory.** The reference app stores settings only and does not implement a memory database or contextual conversation history.
6. **Credential storage.** API keys are stored in ordinary SharedPreferences rather than Android Keystore-backed encryption.
7. **Network security.** `usesCleartextTraffic="true"` is enabled globally.
8. **Release/update compatibility.** It resets versionCode/versionName and provides no stable signing setup, so it must not be used as an in-place APK replacement.
9. **Concurrency/cache concern.** ElevenLabs audio is written to one shared cache filename, so overlapping requests can race.
10. **Limited assistant actions.** It has no proper confirmation layer for sensitive actions, tool schema, scheduled reminders, or broader device integration.

## Existing JARVIS capabilities to preserve

The integration target already contains:
- Qwen2.5 3B GGUF local inference and model management.
- Qwen hybrid routing with local fallback.
- Persistent memory, learned skills, notes, and recent conversation context.
- Android Keystore-backed encryption for provider and ElevenLabs keys.
- ElevenLabs voice with local Android TTS fallback and cached audio.
- Quantum Core/Aurelia dashboard, CastPlay, media controls, notification access, and diagnostics.
- Existing package identity, update verification, and GitHub Actions APK workflow.

These existing systems are the source of truth. Do not replace them with the simpler reference implementations.

## Implementation sequence

### Phase 1 — Personality and command architecture
- Add an optional Ultron personality profile without changing the default JARVIS/Friday experience.
- Keep personality instructions separate from system permissions and safety rules.
- Reuse the existing Brain/Store routing and persistence.

### Phase 2 — Response performance
- Profile first local-model load separately from warm inference.
- Keep local Qwen as the offline source of open-ended answers.
- Ensure cloud failures fall back promptly and never block the UI thread.
- Add regression tests for provider ordering and local fallback.

### Phase 3 — Voice reliability
- Preserve the existing ElevenLabs and Android TTS paths.
- Keep short network timeouts, per-request audio cache files, and deterministic fallback.
- Keep the British Friday voice as the default voice preference.

### Phase 4 — Verified Android build
- Run lint and unit tests.
- Assemble a debug APK first.
- Do not change release signing, package identity, or publishing behavior without an explicit migration plan.
- Report actual CI results; do not claim a device test unless performed.

## Branch safety

All work for this integration is isolated on `ultron-integration-phase1`, created from the current `main` head. Do not merge this branch into `main` automatically.
