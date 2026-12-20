# Phase 2 — Development Package 1
## Milestones 1–3: Performance baseline, Qwen2.5 3B optimisation, hybrid routing

**Target branch:** `jarvis-ultron-2.0`  
**Scope:** performance diagnosis, dependable local inference, deterministic hybrid routing and recovery.  
**Release rule:** do not merge into `main` until automated checks and physical-device acceptance tests pass.

## 0. Repository facts and guardrails

The branch README currently documents:
- Qwen2.5 3B Instruct Q4_K_M GGUF, approximately 1.93 GB, downloaded to private app storage rather than bundled in the APK.
- `dev.ffmpegkit-maintained:llama-android:0.1.1` as the current llama Android dependency.
- Hybrid mode currently tries QwenCloud, then configured NVIDIA/Anthropic providers, then local Qwen.
- Local mode is intended to use local commands, saved memories, recent conversation context and the downloaded GGUF model without an API key.
- QwenCloud credentials are encrypted using Android Keystore AES-GCM.
- JDK 17, compileSdk 35, minSdk 26, and JUnit 4 are configured.

**Critical product requirement:** when the user selects Offline mode, no cloud provider may be contacted. In Hybrid mode, the router must not let an unreachable or slow cloud endpoint prevent local inference from starting within a bounded deadline. Preserve current API-key encryption, model location, app identity, signing setup, voice configuration, memory data, personality selection and dashboard.

Do not replace the existing inference library, model format, settings schema or memory implementation until repository inspection and benchmark evidence show a necessary migration. Prefer adapting existing classes.

## 1. Milestone 1 — Performance diagnosis and baseline

### Tasks
1. Trace the complete request path from UI/voice submission through intent handling, provider selection, model invocation, response rendering and TTS.
2. Add structured, privacy-safe timing events with a correlation ID:
   - request accepted / UI acknowledgement;
   - intent classification start/end;
   - network capability and validated-internet state;
   - provider selection and connection start;
   - cloud time-to-first-byte / first-token and total duration;
   - local model file validation, load start/end, prompt evaluation, first token and generation completion;
   - response rendered and TTS playback started.
3. Use monotonic elapsed time (e.g. Android SystemClock.elapsedRealtimeNanos) for durations. Do not log prompts, responses, API keys, memory contents or personal data.
4. Record cold-start separately from warm requests; record model-loaded state, model file size, available memory, device ABI, thread count, Android version and thermal state where available.
5. Ensure timing instrumentation is asynchronous and cannot block UI or inference.
6. Add a repeatable benchmark harness/test scenario for: simple local command, short local Qwen prompt, longer local Qwen prompt, hybrid online success, cloud timeout, no network, and app process restart.
7. Capture a baseline report before optimisation. Use median and p95 over at least 30 repetitions where the scenario is repeatable; disclose sample count and device conditions.

### Likely existing areas to inspect before editing
- MainActivity / conversation UI and request submission callback.
- AI/provider orchestration and provider interface.
- Local llama/Qwen inference wrapper and model lifecycle.
- Model download/verification manager.
- Network connectivity monitor.
- Voice/TTS response pipeline.
- Existing settings and memory repositories.

Do not assume these filenames exist; locate the current implementation first and extend it.

### Acceptance criteria
- Every request has a traceable timing record with a correlation ID.
- Cold and warm local inference are reported separately.
- No sensitive prompt, response, memory or credential data appears in logs.
- Instrumentation does not introduce main-thread disk/network/model work.
- A baseline report documents device, model, mode, sample count, median and p95.

### Checkpoint 1
Commit instrumentation and benchmark documentation independently. Run unit tests and the debug build. Attach baseline results to the Phase 2 tracking issue.

## 2. Milestone 2 — Qwen2.5 3B local inference reliability and speed

### Tasks
1. Audit the current llama Android integration and actual model invocation path. Confirm supported ABI, JNI/native library packaging, context configuration, token generation, cancellation and error propagation.
2. Verify the downloaded GGUF file:
   - expected model identity and quantisation;
   - non-zero and plausible file size;
   - SHA-256 where a trusted expected digest is available;
   - download completion marker only after successful validation;
   - safe handling of partial, corrupt and interrupted downloads.
3. Make downloads resumable where the server supports range requests; otherwise restart safely without marking partial files usable. Preserve the current app-private model destination.
4. Implement a single-owner model lifecycle (load/unload mutex or equivalent) so concurrent requests cannot initialise the same native model twice. Expose explicit states: missing, downloading, validating, ready, loading, loaded, unloading, failed.
5. Keep the model loaded for a bounded idle window when memory permits. Avoid permanent pinning that causes Android memory pressure. Unload on low-memory callbacks and recover on the next request.
6. Move model load, prompt evaluation and token generation off the main thread using structured coroutines/dispatchers. Ensure cancellation and Activity lifecycle do not leak native contexts.
7. Benchmark context size, batch size, thread count and generation settings on the actual target device. Choose conservative defaults from measured latency, memory and thermal behaviour rather than hard-coding maximum CPU threads.
8. Evaluate the current Q4_K_M model first. Do not download a different quantisation or change model identity unless tests show the current model is unsuitable for device RAM/storage.
9. Bound prompt length. Include only relevant recent conversation and retrieved memories; avoid repeatedly appending the entire conversation. Preserve the existing memory database and user data.
10. Add a deterministic local-only path that cannot instantiate or call cloud clients.
11. Return actionable typed errors (model missing, download incomplete, checksum mismatch, insufficient memory, native init failure, inference timeout, cancelled) instead of a generic “offline brain not responding”.
12. Add recovery: release failed native resources, retain the verified model file, permit retry, and never leave the UI in an indefinite thinking state.

### Acceptance criteria
- With a verified model installed and network disabled, a general knowledge prompt produces a generated Qwen response, not a canned command response.
- A simple local command remains available even when the model is missing.
- Two simultaneous requests do not load or use the native model unsafely; requests are queued or rejected with a clear busy state.
- Interrupted/corrupt model downloads are not treated as ready.
- App restart and process recreation recover the model state from disk safely.
- Low-memory and inference failures produce recoverable errors and release resources.
- No network request occurs in explicit Offline mode.
- Cold-load and warm-inference timings are captured on the target phone.

### Checkpoint 2
Commit model lifecycle, validation and inference changes separately from tuning changes. Run unit tests, instrumentation tests where available, debug APK build, and local inference tests with airplane mode enabled.

## 3. Milestone 3 — Hybrid router, deadlines and fallback

### Tasks
1. Introduce or refactor a single provider orchestrator around the existing provider interfaces. Avoid duplicated routing logic in Activities, voice handlers or UI callbacks.
2. Define explicit modes:
   - **Offline:** local commands and local Qwen only; cloud clients are never invoked.
   - **Hybrid:** route by intent/capability and user configuration; local fallback is always available when installed.
   - **Online/provider-specific mode (if already supported):** respect the user's explicit provider choice and existing settings.
3. Separate Android network capability from validated internet access. Use ConnectivityManager network callbacks and validated capability; treat DNS, TLS, captive portal, endpoint and authentication failures as distinct conditions.
4. Add per-provider connect/read/overall deadlines and cancellation. Derive conservative defaults from baseline measurements; do not use unbounded waits.
5. In Hybrid mode, race or stage local inference against cloud according to measured device/network conditions. At minimum, after a short bounded cloud-start deadline, start local inference so a slow cloud endpoint cannot leave the user waiting. Cancel losing work when safe, while ensuring local native inference cancellation is supported before relying on it.
6. Prevent duplicate visible answers if both paths finish. Use a request ID and a single response arbiter; prefer the configured routing policy and accept only one final response.
7. Add circuit-breaker/backoff for repeatedly failing cloud endpoints. Do not repeatedly incur long timeouts. Reset after validated recovery or a cooldown.
8. Classify failures: offline/no validated internet, timeout, DNS/TLS, HTTP 401/403, quota/rate limit, server 5xx, malformed response, provider disabled, local model unavailable, local inference failure.
9. Preserve configured provider priority and API-key storage. Never expose credentials in exceptions, logs or UI. Never silently change user-selected provider settings.
10. Make fallback visible but unobtrusive: indicate Local Qwen / Cloud provider / Local command in diagnostics, and show a useful explanation when neither engine is available.
11. Ensure UI acknowledgement is immediate, progress updates are cancellable, and every path reaches success, recoverable error or cancellation. No infinite spinner.
12. Add tests for online success, cloud timeout, cloud auth failure, quota/rate limit, no validated internet, network transition during request, local model missing, local model failure, simultaneous provider completion, cancellation and Offline mode network isolation.

### Acceptance criteria
- Offline mode never contacts cloud endpoints, regardless of cached connectivity state.
- Hybrid mode returns a local answer within a bounded, tested deadline when cloud is unreachable and local Qwen is ready.
- Cloud success returns one response; local fallback does not produce duplicate output.
- Cloud timeout/auth/quota/server failures are distinguished and do not freeze the UI.
- Network restoration allows cloud routing to recover after circuit-breaker cooldown.
- User provider preferences and encrypted credentials remain unchanged.
- Every request terminates in success, error or cancellation; no indefinite thinking state.

### Checkpoint 3
Commit routing and fallback changes. Run the full automated test suite and debug APK build. Execute the offline/online transition matrix on a physical Android device.

## 4. Cross-milestone regression protection

The following must remain functional and unchanged unless a defect is directly relevant to these milestones:
- JARVIS and ULTRON selectable personalities and their prompt styles.
- Fusion Command dashboard, navigation and Settings.
- Existing Memory Centre entries and conversation history.
- Friday-style ElevenLabs voice selection and Android speech fallback.
- Speech recognition, app commands, notes and saved phrases.
- Media controls, Spotify integration and CastPlay.
- Notification access and navigation/dialler shortcuts.
- Existing QwenCloud/NVIDIA/Anthropic configuration and encrypted API keys.
- Existing application ID, package identity, release signing configuration and update compatibility.

Do not overwrite user data during migrations. Any settings migration must be additive, backward-compatible and covered by tests.

## 5. Release gates and device test matrix

### Automated gate
- Kotlin compilation and Android debug assembly succeed.
- Existing unit tests pass.
- New router, lifecycle, download validation and error mapping tests pass.
- Lint/static checks pass or documented pre-existing warnings are identified.
- No secrets or model binaries are committed.
- APK artifact is uploaded and build SHA is recorded.

### Physical-device gate
Test on the user's Android device, recording Android version, ABI, available RAM/storage, battery and thermal state:
1. Fresh install, no model downloaded.
2. Download model on stable Wi-Fi; interrupt and resume.
3. Verify model and run first offline question in airplane mode.
4. Run at least 30 warm offline prompts; report median and p95.
5. Force-stop and relaunch; verify model recovery.
6. Hybrid mode with good internet.
7. Hybrid mode with internet disconnected.
8. Cloud endpoint timeout and invalid/expired key.
9. Switch between JARVIS and ULTRON; verify both use the same routing and memory.
10. Verify voice fallback and existing feature smoke tests.

### Definition of done
Package 1 is complete only when all three milestones meet their acceptance criteria, the CI debug build is green, and physical-device offline and hybrid tests pass. A green compile alone is not sufficient. Do not merge to `main` or label the APK production-ready before these gates pass.

## 6. Suggested commit sequence

1. `phase2: add privacy-safe AI performance tracing and benchmark harness`
2. `phase2: harden GGUF validation and model download lifecycle`
3. `phase2: serialize Qwen model lifecycle and optimise inference dispatch`
4. `phase2: add deterministic offline inference and typed recovery`
5. `phase2: centralise hybrid provider routing and bounded deadlines`
6. `phase2: add fallback arbitration, circuit breaker and routing tests`
7. `phase2: document device benchmarks and regression results`

Keep commits small and independently buildable. If a change fails, revert only that change rather than resetting the branch.
