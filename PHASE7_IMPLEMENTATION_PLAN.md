# ADRIAN Phase 7 implementation plan

## Product goal
Make ADRIAN a useful hybrid personal assistant while preserving the working Phase 6 Android app and its existing package identity, notification database, reminder receiver, voice commands, app launcher, file assistant, WhatsApp hand-off, floating service and camera/gesture screens.

## Release 7.1 — foundation included in this source package

1. **Hybrid AI connection**
   - OpenAI-compatible HTTPS chat-completions client.
   - User-configurable endpoint and model.
   - API key encrypted using an Android Keystore AES/GCM key.
   - Recent conversation context (up to 16 text messages in v1.4.0) sent only when cloud AI is configured and enabled.
   - Local command parser remains the fallback when no key, no network or a provider error is present.
   - No automatic upload of notifications, files, screen contents or camera frames.

2. **Memory**
   - Disabled by default; explicit user opt-in.
   - Explicit “remember …” intent only; view, delete and clear controls.
   - Memory content encrypted at rest with Android Keystore.
   - Cloud prompt receives a limited memory context only when memory is enabled, cloud AI is configured, and the separate “share memory with cloud” setting is enabled (off by default).

3. **Routines**
   - User-created named command sequences.
   - Manual run only, with an on-screen confirmation before execution.
   - No automatic background triggers in this release.

4. **Personal workspace**
   - Device-local task list: add, complete, remove.
   - No external synchronization or account sharing in this release.

5. **Adaptive floating assistant and wake**
   - Keep the compact Phase 7 floating dock and existing quick actions.
   - Keep the wake-word recognition loop active while the user-started microphone foreground service remains active.
   - Persistent notification provides service status and stop control.
   - No silent microphone start on boot; Android foreground microphone restrictions and privacy indicators must be respected.

6. **Screen and visual intelligence entry points**
   - Screen understanding UI explains the consent-first workflow and accurately marks capture as not yet wired.
   - Visual intelligence routes to the existing Phase 6 MediaPipe gesture studio and lists next capabilities; no false claim of object recognition.

## Release 7.2 — screen understanding

1. Add a `MediaProjectionManager` consent flow launched from a visible ADRIAN activity.
2. Start a dedicated media-projection foreground service only after the user's system consent.
3. Display an always-visible sharing state and a clear Stop Sharing control.
4. Capture only on an explicit user request; pause/stop on service destruction, revoke or user stop.
5. Add on-device OCR first. Do not capture secure/password surfaces; exclude sensitive apps where practical and warn before cloud analysis.
6. Only send a user-selected frame to cloud vision after a separate explicit confirmation. Never stream screen frames continuously by default.
7. Acceptance: consent appears every new session; stop reliably ends projection; no frame is uploaded without an explicit action; test on Android 13–16.

## Release 7.3 — visual intelligence

1. Preserve the current MediaPipe hand landmark and face detector implementation.
2. Add stable gesture classification and a user-configurable gesture-to-action mapping.
3. Add object/scene recognition using an on-device model, with model-size and battery tradeoffs documented.
4. Keep camera capture scoped to the visible Gesture/Visual screen; show camera-in-use status.
5. Add visual question answering only after a user presses Capture/Ask; do not continuously upload camera frames.
6. Acceptance: camera permission is requested in context; inference can be stopped; no camera access in the background; gesture false-positive rate is measured on-device.

## Release 7.4 — wake reliability and automation

1. Measure wake-word false activations, missed activations, battery use and thermal impact on target phones.
2. Consider a dedicated on-device wake-word model only after licensing, model size and battery tests.
3. Add a user-visible auto-start option only where Android permits it; do not bypass microphone foreground-service restrictions.
4. Add routine scheduling only with explicit opt-in, visible schedule, cancellation and action-by-action confirmation for sensitive operations.
5. Add a confirmation policy for calls, messages, payment-related navigation, settings changes and other high-impact actions; never automate payment PIN entry or final send/pay taps.

## Release 7.5 — workspace and synchronization

1. Add project folders, notes and task grouping.
2. Add export/import before any cloud sync.
3. If sync is later added, require user sign-in, encryption in transit, clear retention controls and per-category opt-in.
4. Acceptance: users can export, delete and restore workspace data; no hidden background upload.

## Build and test gate

- GitHub Actions uses Java 17 and Gradle 8.9, downloads the two MediaPipe assets, and runs `gradle assembleDebug`.
- Install the artifact on the same Android device used for Phase 6.
- Test all Phase 6 regression paths before testing Phase 7 additions.
- Test cloud AI with a non-sensitive prompt, then disable network and confirm local fallback.
- Test API key persistence after force-stop/relaunch and confirm the key is not present as plaintext in preferences/logs.
- Test memory opt-in/off, explicit save, encrypted persistence, delete and clear.
- Test routine confirmation/cancel and task persistence.
- Test wake loop, stop notification, overlay permission, battery settings and behavior after process death.
- Do not mark screen understanding or advanced visual AI complete until the 7.2/7.3 acceptance tests pass.

## Current honest status

Release 7.1 source includes the hybrid API client, secure API-key storage, opt-in encrypted memory, manual confirmation-gated routines, local workspace, compact popup and navigation entry points. Screen capture/OCR/vision handoff and advanced object/scene recognition remain future work. A successful GitHub Actions build and on-device regression run are required before this source package should be treated as a verified APK.


## Status update (v0.8.0)

Source now includes 7.2-7.5 features, name-only wake and gesture-to-action mapping. Still unverified: no compile or device test has been run. Not implemented: dedicated wake-word model, cloud sync, boot-time microphone start (not allowed by Android).


## Version 0.9.0 source update

The 0.9.0 update adds the first implementation slice for VOLT, VAULT, notification controls, date/time reminders, Phone Guard permission review, and homepage shortcuts. See `README.md` for exact implemented behavior and limitations. These are source-level changes only; a successful Gradle build and real-device validation are still required.


## v1.4.0 — Voice & Conversation Upgrade

Implemented in source:
- Chat microphone records AAC voice notes to ADRIAN private app storage; completed recordings appear as playable chat bubbles.
- Chat text entry remains available through the keyboard button and now supports multi-line entry.
- English (Kenya), Kiswahili (Kenya), and device-default speech language preferences are exposed in Voice & Language settings. TTS checks locale availability and falls back to the device locale if unsupported.
- User-configurable wake name is stored in WakeSettings and used by the foreground assistant's wake phrase matcher. Restart the assistant service after changing the wake name.
- Volume up/down stops ADRIAN TTS while MainActivity is foreground. Android does not expose a reliable global hardware-key interception mechanism to ordinary apps while other apps are foreground.
- Contact calls continue through ACTION_DIAL; the system/OEM dialer owns SIM selection and the user confirms the call. A universal in-app SIM picker is not provided because the available Android APIs and OEM dialers vary.

Verification: source and workflow metadata reviewed. APK compilation is not verified in this environment because Gradle and Android SDK are unavailable. Run the GitHub Actions workflow to build and inspect the debug APK.


## v1.4.0 bundled conversational intelligence

Includes improved cloud assistant instructions and recent text context, English/Kiswahili conversational guidance, local profile commands, and explicit memory clearing. Audio-file transcription remains unimplemented and is not represented as complete.


## v1.4.0 bundled intelligence updates
- Cloud assistant system prompt now gives explicit English/Kiswahili code-switching and continuity guidance.
- Up to 16 recent text messages are included in chat requests; audio placeholders are excluded.
- User-controlled local profile commands and explicit memory-clear commands are available.
- Cloud sharing of the profile and saved memory follows the separate personal-context sharing toggle; saved memory must also be enabled.
