# J.A.R.V.I.S. Floating Orb + Claude Agent Plan

## Goal
Extend the existing Android J.A.R.V.I.S. app with an optional system-level floating orb and a Claude-powered agent layer, while preserving the current app and its working capabilities.

## Preserve
- Existing Qwen hybrid routing and Qwen2.5 3B offline model path.
- Existing Anthropic provider support and encrypted API-key storage.
- ElevenLabs voice configuration and Android TTS fallback.
- Existing Memory Centre, conversation history, taught skills, dashboard, media controls, notification access and CastPlay.
- Existing application ID, package identity, signing configuration and release workflow.

## Architecture
1. Android client: retain the current dashboard and Aurelia visualizer; add an optional floating overlay service with explicit user enable/disable controls, Android overlay permission flow, foreground-service notification where required, and tap-to-open / tap-to-listen behavior.
2. Agent layer: add a Claude/Anthropic agent adapter behind the existing Brain routing interface. Keep provider selection configurable and retain Qwen as the offline fallback. Never require a Claude.ai login cookie or scrape the Claude website; use a user-supplied Anthropic API key through the existing secure settings pattern.
3. Skills: implement a permissioned skill registry for web search, file actions, reminders and Android intents. Each skill declares required Android permissions and whether confirmation is required. No autonomous sending, deletion, purchases, installation, or sensitive device actions without confirmation.
4. Memory: reuse the current Store and memory context. Add only backward-compatible settings or records; do not wipe or migrate existing user memories destructively.
5. Voice: retain ElevenLabs and device TTS fallback. Target a natural en-GB female voice; voice availability and quality must be tested on the physical device.
6. Privacy and controls: clear microphone state, visible listening indicator, optional wake-word capability only after explicit opt-in, and an immediate stop control. Do not claim background listening until implemented and tested.

## Delivery sequence
- Phase 0: baseline review and branch isolation.
- Phase 1: floating orb UI and overlay permission lifecycle.
- Phase 2: Claude agent adapter, provider selection and Qwen fallback.
- Phase 3: skill registry, confirmation gates and memory context.
- Phase 4: voice polish, accessibility and device compatibility.
- Phase 5: GitHub Actions lint, unit tests and APK build; install/test on the user's Android device before considering release.

## Acceptance criteria
- Existing features and saved memory remain intact.
- Overlay can be enabled/disabled and does not start listening silently.
- Claude works only when configured and online; Qwen/local commands remain available offline.
- Sensitive or consequential actions require explicit user confirmation.
- Android lint, unit tests and APK assembly pass.
- Do not replace or uninstall the user's currently installed APK until the new build passes testing and signing compatibility is confirmed.

## Current baseline observations
- The repository already has an AureliaView animated in-app voice visualizer.
- The README describes Qwen hybrid/local inference and an optional Anthropic backup provider.
- The manifest already requests microphone and internet permissions and declares notification/media services.
- The README says an always-on wake-word engine is not yet implemented.
