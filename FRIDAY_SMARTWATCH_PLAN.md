# Friday AI Smartwatch — HK21 Integration Plan

## Product and hardware
- App name: Friday AI Smartwatch.
- Phone: Cubot KingKong Power 3 (Android).
- Watch: HK21.
- Companion app: CO-FIT 2.0.8.
- Watch-to-phone link: CO-FIT Bluetooth data connection plus the watch's separate Bluetooth calling/audio connection where supported.
- Voice: British English (en-GB), feminine voice preferred; use a configured online voice when available and Android TTS as fallback.
- Visual direction: Future theme (midnight navy, electric blue and violet), with Classic as an optional alternative.

## What the HK21 supports (and what is not established)
The HK21 guide describes a phone-connected voice-assistant shortcut. The watch is paired through CO-FIT and may also require its separate Bluetooth calling/audio pairing. Pressing the watch's assistant orb currently opens Gemini on the Cubot and displays listening on the watch, which is direct evidence that this watch can invoke the phone's assistant pathway.

The available guide does not establish Wear OS, a third-party watch-app runtime, a public developer SDK, or a documented BLE protocol for installing/running Friday on the watch. Do not describe the phone APK as a watch APK and do not promise direct installation on the HK21.

## Intended working architecture
1. Friday runs on the Cubot as the AI engine and voice interface.
2. Friday registers as an Android VoiceInteractionService, so the user can choose Friday as the phone's default digital assistant.
3. The HK21 orb invokes the phone assistant over its existing Bluetooth connection. When Android routes that request to Friday, Friday opens in voice-assist mode and begins listening.
4. Friday processes the request on the phone and speaks the response. Audio routing to the HK21 speaker/microphone depends on the HK21's Bluetooth audio profile and the phone's active audio route; this must be tested on the actual devices.
5. CO-FIT remains installed and paired. Do not replace or interfere with its device-management connection.

## Implementation milestones
1. Keep the Friday application identity and Future/Classic theme.
2. Register and expose Friday's Android voice-interaction service and session service.
3. Add a clear in-app shortcut to Android's default voice-assistant settings.
4. Launch the Friday voice-assist flow when Android invokes Friday; request microphone permission on first use, then start listening automatically.
5. Verify on the Cubot that Friday appears in the digital-assistant selector and can be selected.
6. Verify that the HK21 orb launches Friday rather than Gemini while both Bluetooth links remain connected.
7. Verify microphone capture and spoken-response routing through the HK21. If the watch audio profile does not expose its mic/speaker to Android assistant audio, retain phone audio as the fallback and document the limitation.
8. Build and run automated checks; then install on the Cubot and complete the physical HK21 test.

## Acceptance criteria
- Android app is labelled Friday AI Smartwatch.
- Friday appears in Android's default digital-assistant choices.
- Selecting Friday and pressing the HK21 orb launches Friday's listening flow.
- Friday hears a spoken request, responds, and speaks the answer.
- HK21 audio routing is only marked successful after testing on the actual watch.
- CO-FIT pairing and ordinary watch functions remain intact.
- No claim of direct APK installation on the HK21 unless its firmware is independently shown to support third-party apps.

## Build and release
CI debug APKs are for testing on the Cubot, not installation on the HK21. A Play Store/release APK requires the same signing key as any existing release installation.