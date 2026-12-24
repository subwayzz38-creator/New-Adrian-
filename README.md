# ADRIAN — Phase 7 (v1.4.1): releases 7.1–7.5, wake name, gestures, VOLT starter, VAULT starter

Version: **1.4.1** · versionCode **13** · applicationId remains `com.adrian.assistant`.

This project is upgraded directly from the supplied, working Phase 6 source. Existing Phase 6 Kotlin files, manifest services, notification database, reminder receiver, app/file/WhatsApp commands, gesture studio and Compose screens are retained. The compact floating panel from the earlier Phase 7 preview is included.

## What's new in 0.8.0 (UNCOMPILED: GitHub Actions is the first build)

- **Wake on just "Adrian"** (More → AI Intelligence → Wake & Automation). "Adrian, open WhatsApp" works in one sentence. Strict "Hey/Hi Adrian" mode is a toggle. Counters for activations, empty (likely false) wakes, missed wakes, restarts and listening time.
- **Gesture Commands**: 10 hand signs x left/right hand, each mapped to an app, preset or custom command. Gesture screen -> "Commands" mode, hold a sign (0.5-2 s) to fire. "That was wrong" button measures false positives. Works only while the Gesture screen is open.
- **7.2 Screen understanding**: MediaProjection consent every session, foreground notification with Stop, capture only on request (button, "Adrian, what's on my screen", bubble Screen tile), on-device ML Kit OCR, secrets masked, cloud text/image only after separate confirmation.
- **7.3 Visual**: "Look Around" on-device object detection (EfficientDet-Lite0), camera banner and Stop, cloud visual Q&A after confirmation.
- **7.4**: ActionPolicy (no gesture/routine/schedule can call, message or pay; settings changes ask first), scheduled routines (notification, tap to confirm), optional start-on-app-open.
- **7.5**: workspace projects, notes, task grouping, export/import JSON, delete all. No cloud sync.
- **Extras**: "add task ...", "note ...", "brief me".

## Must test on a device
Android 13-16 screen-share consent/Stop; wake in noise; gesture false positives; schedule after reboot; notification permission. A dedicated wake-word model is NOT included.

## Decisions implemented

- **Hybrid AI:** OpenAI-compatible Chat Completions client with configurable endpoint/model. The API key is encrypted with an AES/GCM key held in Android Keystore. If cloud AI is not configured or unavailable, ADRIAN falls back to its existing local command engine and help response.
- **Always-ready wake mode:** retains the existing foreground microphone service and repeated “Hey Adrian” / “Hi Adrian” recognition loop while the user has started the service. The service shows an ongoing notification and can be stopped from that notification. Android requires the user to start a microphone foreground service while the app is visible; this build does not silently start microphone capture after reboot or bypass OS microphone indicators/restrictions.
- **Adaptive floating assistant:** retains the smaller Phase 7 action dock with Talk, Chat, Apps, Files, Alerts and Reminders. It can expand while the service is active and displays recent conversation context.
- **Memory:** opt-in, off by default. Users can enable it, explicitly say “remember …”, inspect entries and delete/clear them. Saved memory text is encrypted using Android Keystore. “memory off” disables new saves; it does not erase existing saved entries.
- **Smart routines:** users can save command sequences and manually run them after an on-screen confirmation. Routines do not run automatically in the background.
- **Personal workspace:** local task list with add, complete and remove actions.
- **Screen understanding:** adds the product entry point and privacy/permission design notes. **The MediaProjection consent, capture, OCR/vision and AI handoff pipeline is not implemented yet.** The screen explicitly says so rather than pretending it can read the screen.
- **Visual intelligence:** adds an entry point to the existing Phase 6 camera/MediaPipe gesture studio. Advanced object/scene recognition and live visual Q&A are not implemented in this build.

## How to configure cloud AI

1. Install the APK built by the GitHub Actions workflow.
2. Open **AI Intelligence → Hybrid AI Setup**.
3. Enter an HTTPS OpenAI-compatible `/v1/chat/completions` endpoint, model name and API key.
4. Save. The key is encrypted with Android Keystore and is not included in this source ZIP.
5. Open Chat and ask a question that is not one of the existing phone commands. The app sends the current message and up to ten recent chat messages to the configured provider. Saved memory is sent only if you separately enable “Include saved memory in cloud prompts”; that option is off by default.

Cloud requests require internet access and may incur provider charges. Only configure a provider you trust. Do not send passwords, PINs, OTPs, payment credentials or other sensitive information. The app does not upload notifications or files as background context.

## Memory and routines

- Memory is disabled by default. Turn it on in **AI Intelligence → Memory** before saving.
- Explicit examples: `remember that I prefer concise answers`, `what do you remember`, `memory off`.
- Routines are manual and confirmation-gated. Start with benign commands such as `study mode`, `work mode` and `sleep mode`. The routine runner passes commands through the existing Phase 6 command engine.
- Workspace tasks remain local to the app's private storage.

## Build on GitHub

1. Upload/push this folder's contents to the ADRIAN repository (keep the root `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `app/` and `.github/`).
2. Open **Actions → Build ADRIAN Phase 7.1 debug APK → Run workflow** or push to `main`.
3. Wait for both MediaPipe model download steps and `gradle assembleDebug` to pass.
4. Download the artifact named `ADRIAN-phase7.1-debug-apk` and install `app-debug.apk`.

The project does not include `gradlew`; the workflow installs Gradle 8.9 and builds with Java 17. No local Android SDK/Gradle build was run in this workspace, so GitHub Actions is the required compilation check before installation.

## Verification still required

- Confirm GitHub Actions compiles the new Kotlin sources and downloads both MediaPipe assets.
- Test the configured AI provider, network failure fallback, encrypted key persistence and chat history behavior.
- Test memory enable/disable, explicit save, list and delete.
- Test routine confirmation and each chosen command on-device.
- Test floating dock sizing/dragging, wake recognition, battery use and notification controls on the target Android version.
- Screen capture/understanding and advanced visual recognition are explicitly future implementation work, not completed features in v0.7.1.

## Android behavior and limitations

“Always ready” means the foreground microphone service keeps listening while active, subject to the Android speech recognizer, battery management, microphone permission, notification visibility and device support. It cannot guarantee detection in every environment. Android may stop/restrict background microphone service starts; users must start ADRIAN while it is visible. The OS privacy indicator remains in control.

The existing Phase 6 phone integrations remain unchanged. Existing behavior still determines which actions open an app or hand off to the dialer/SMS/WhatsApp. Verify sensitive-action confirmation behavior on-device before relying on it.


## Version 0.9.0 — feature upgrade from the user's requested specification

Implemented in this source update:

- **VOLT foundation:** parses supported M-PESA sent/received confirmation formats from newly observed notification text; extracts transaction ID, amount, counterparty, account/reference, date/time, resulting balance and transaction fee; ignores daily transaction limit and promotional URLs; encrypts the local transaction store using the existing Android Keystore AES/GCM utility; deduplicates by transaction ID.
- **M-PESA privacy:** M-PESA notifications are never spoken. Notification history stores a shortened transaction summary that omits the balance and all subsequent content. VOLT separately stores the parsed balance and fee.
- **Per-app spoken notification controls:** users can enable the master setting and individually select launcher apps. M-PESA remains excluded. Study/Work mode VIP announcements have a separate opt-in.
- **Notification centre:** double-tap a notification to open details; Notification Preferences shortcut; confirmation-gated clear of ADRIAN's own notification history.
- **VAULT starter:** encrypted, device-local private notes behind a user-created password. Password verifier uses PBKDF2-HMAC-SHA256. This release does not yet import photos/videos/files, save passwords, or offer biometric unlock.
- **Reminders:** choose a calendar date and clock time; exact alarm is attempted with an inexact fallback if Android disallows exact alarms. Recurrence, editing, listing/cancellation and reboot restoration are not yet implemented.
- **Phone Guard:** performs a real permission review of installed apps visible to Android. It flags apps requesting several sensitive permission groups for manual review; this is not an antivirus engine and cannot certify a device is malware-free.
- **Homepage:** direct VOLT, VAULT, Workspace and Reminders shortcuts.
- **Chat layout:** keyboard icon now focuses the text field and opens the software keyboard; IME padding helps keep the composer visible.

Important limitations still requiring later implementation and real-device tests:

- Voice-note recording/playback and sending audio attachments are not implemented; the existing microphone remains the voice-command entry point.
- Calling still hands off to Android's dialer and requires the user to press Call. Per-SIM selection inside ADRIAN is not implemented.
- M-PESA ingestion uses notification access and only processes newly posted notifications that contain a supported full confirmation. It does not read the SMS inbox, import historical messages, or access the user's M-PESA account.
- Full file/media/password vault and biometric authentication are not implemented.
- Full Kiswahili language selection and mixed-language conversational handling are not implemented by this update.
- A custom wake-name engine, reliable volume-key interruption, advanced emotion/routine inference, and complete notification scheduling controls still require additional work.
- Reminder recurrence, edit/delete UI and boot restoration are not implemented.
- No successful Android Gradle build or device test has been performed in this environment. The archive does not contain `gradlew`, and this environment has no Android SDK or Gradle installation. Use the included GitHub Actions workflow as the first complete build check.

Do not treat the version as production-ready until GitHub Actions succeeds and the listed real-device checks pass.


## Version 1.4.0 — Voice & Conversation Upgrade

- Chat microphone now records an AAC voice note locally and adds it to the conversation for playback.
- Voice-note files remain in ADRIAN's private app storage; they are not uploaded or transmitted to a cloud service.
- Voice & Language settings offer Auto/device language, English (Kenya), and Kiswahili (Kenya) recognition preferences. Text-to-speech uses the selected locale when the installed TTS engine supports it.
- Wake & Automation supports a user-configured wake name; restart the assistant service after changing it.
- Volume up/down stops text-to-speech while the ADRIAN activity is in the foreground. Android does not provide ordinary apps a universal way to intercept hardware volume keys when another app is foreground.
- Contact calls open the system dialer. On dual-SIM devices, SIM choice remains in the OEM/system dialer because Android does not expose a reliable cross-device SIM picker for ACTION_DIAL.

Build status: source updated; Gradle/Android SDK are not installed in this build environment, so an APK build has not been verified here.


## ADRIAN Phase 7 — v1.4.0 bundled intelligence upgrade

This release bundles the v1.1–v1.4 conversational upgrades:
- Improved cloud AI system instructions for concise, accurate, context-aware assistance.
- Conversation context now includes up to 16 recent text messages; local voice-note placeholders are excluded.
- Better English/Kiswahili code-switching guidance for configured cloud AI, plus common offline greetings and help responses in both languages.
- A local user profile with explicit “call me …”, “what is my name?”, and “forget my name” commands.
- Explicit memory management commands: “memory on/off”, “remember …”, “what do you remember”, and “clear all memories”.
- Profile and saved memory are shared with cloud AI only when the existing Share Memory preference is enabled.

Limitations:
- English/Kiswahili code-switching quality depends on the configured AI provider and model. Android speech recognition still follows the selected language setting and may not transcribe mixed-language speech consistently.
- Existing voice notes remain local recordings for playback. This release does not claim to transcribe audio files or upload recordings to AI.
- Cloud AI still requires the user to configure a compatible HTTPS endpoint and API key.
- Build verification must be performed by GitHub Actions or Android Studio; this environment does not have the Android SDK/Gradle toolchain.
