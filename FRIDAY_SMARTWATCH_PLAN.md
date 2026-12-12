# Friday Smartwatch Assistant — Build and Compatibility Plan

## Product decision
- Product name: Friday.
- Default visual theme: Future (midnight navy, electric blue and violet).
- Alternate visual theme: Classic (black, silver and restrained gold).
- Assistant voice: feminine British English (en-GB); prefer a configured high-quality voice provider when available, otherwise Android TTS using an en-GB voice.
- Phone: Cubot KingKong Power 3 (Android).
- Watch: HARSTCOM T11B, FCC ID supplied as 2BC3X-T11D.
- Companion app: HryFine.

## Current repository foundation
The existing Android application already includes conversational AI routing, saved memory, voice input, text-to-speech integration, notification access, media controls, local model support and online model providers. The first Friday branch rebrands the main app header and application label and changes the primary palette toward the Future theme. Existing AI provider credentials are configured by the user in app settings; no secrets are committed.

## Hardware integration constraints
HryFine is the companion application, not a documented public SDK. The watch's Bluetooth LE advertisement and service characteristics, GATT write/read behaviour, notification relay and firmware capabilities have not yet been verified for this exact T11B hardware revision. The FCC ID/radio band alone does not prove third-party app installation, a public BLE protocol, microphone access, speaker access or Wear OS compatibility.

Do not claim direct watch-side Friday installation until the device is positively identified as supporting a third-party application runtime. Initial supported architecture is phone-hosted Friday with HryFine continuing to manage the watch. Investigate BLE only after capturing device advertisements and GATT services on the user's own watch, and only use documented/verified characteristics. Avoid disrupting HryFine's existing pairing.

## Implementation milestones
1. Phone app identity and Future theme foundation (started in this branch).
2. Add explicit Future / Classic theme selection, persist selection, and verify contrast/accessibility.
3. Configure feminine en-GB speech output and add in-app voice preview; fallback to Android TTS if a provider is not configured.
4. Add a dedicated Friday conversation screen and compact watch-friendly response cards on the phone.
5. Verify Android notification access, microphone, speech recognition and battery optimisation behaviour on the Cubot device.
6. Inspect HryFine pairing and the T11B BLE services using a controlled diagnostic session. Confirm whether the watch supports notification relay or any third-party data exchange.
7. Implement only verified watch capabilities; provide a phone-side companion mode when the firmware does not expose an integration API.
8. Build debug APK, run automated checks, install and test on the Cubot KingKong Power 3, then validate with the paired watch.

## Acceptance criteria
- App launches as Friday.
- Future theme is the default; Classic remains selectable.
- Speech recognition uses en-GB.
- Spoken responses use a feminine en-GB voice where an installed/provider voice supports it, with a graceful fallback.
- AI conversation and memory remain functional without exposing API keys.
- Watch compatibility claims are limited to functions tested on the exact T11B device.
- Existing HryFine pairing and watch functions remain intact.

## Build and release
Use the repository's Android Gradle build workflow. A CI debug APK is for installation/testing and is not a signed Play Store release. A release update requires the same signing key as any existing installed release.