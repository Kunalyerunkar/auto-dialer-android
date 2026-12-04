# RingFlow – Smart Call Queue

**Version 0.10.0 – Optional Office Mode preview**

A free, local-first Android app for sequentially calling a user-managed list of contacts. Contact data is stored locally in SQLite. No account, paid API, cloud service, or subscription is used. Normal mobile carrier charges may apply.

## Calling modes

- **Standard Mode:** The queue/contact workflow uses Android Telecom to place calls through the phone app already selected on the device. RingFlow does not need to be the default Phone app. Outgoing SIM preference can be set to System Default, Ask Every Time, SIM 1 or SIM 2 in Settings. For a specific SIM, RingFlow maps the active subscription to a Telecom `PhoneAccountHandle` and attaches `TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE` to the outgoing call intent. If the selected SIM is inactive or Android does not expose a matching call account, RingFlow stops that call rather than silently using another SIM. Ask Every Time relies on Android's own outgoing-call SIM preference; set that preference to Ask every time in Android SIM settings because apps cannot force the OEM SIM chooser on every device. Android 11+ exposes a public subscription-to-PhoneAccount lookup; Android 10 has no equivalent public lookup, so explicit SIM selection works only when that OEM exposes a numeric subscription ID in the account handle and otherwise fails safely.
- **Optional Office Mode preview:** The app now exposes an explicit Android `ROLE_DIALER` request. The user must approve the system prompt. A basic `ACTION_DIAL` keypad and an `InCallService` with incoming/ongoing call controls are registered for this role. To switch back, use the Office Mode tile and choose the original Phone app in Android's Default apps settings. RingFlow does not silently change the default app.
- Office Mode is a preview and still requires physical-device validation across Android 10–16 and OEM dialers before it should be relied on for everyday incoming calls. Emergency calls continue to use the phone's preloaded dialer.

## Included
- Manual contact entry with an optional name; a phone number alone is accepted.
- Paste multiple contacts copied from Excel (tab-separated rows) or WhatsApp text (name and number on the same or adjacent lines).
- Preview pasted contacts before import, remove individual entries from the preview, and skip duplicate numbers. Number-only pasted lists are accepted and displayed as Unknown.
- Remove individual contacts from the calling list; the contact currently being called is protected until the call ends.
- UTF-8 CSV import supports Name,Phone rows or number-only rows (with or without a header). Native .xlsx file selection is not included; copy cells from Excel and paste them directly, or save a workbook as CSV UTF-8.
- Remove individual contacts from the calling list at any time, except the contact currently in an active queued call.
- Local SQLite contact storage.
- Start and pause queue.
- Reset contact outcomes to Pending.
- Call outcomes: Pending, Calling, Connected, Not Answered, Busy, Failed and Needs Review.
- Tap any contact to manually correct its call outcome.
- Sequential outgoing calls initiated through Android's ACTION_CALL intent and the user's existing Phone app.
- Incoming calls pause the queue when Android reports the ringing state.
- Standard Mode records completed attempts as Needs Review when Android does not expose a reliable per-call result.
- The queue advances only after a call-start transition has been observed and the phone returns to idle. An unconfirmed attempt is marked Needs Review and pauses the queue instead of skipping ahead.
- Each Telecom Call object is associated with the contact ID active when Android reports that call. Late callbacks cannot write an earlier call's result to the next contact.
- The queue pauses rather than placing a queued call over an unrelated call already in progress.
- CSV parser supports quoted commas and escaped double quotes.
- Pasted-contact parser has unit tests for Excel rows, WhatsApp-style name/number lines and duplicate detection.
- Needs Review screen for manually confirming uncertain outcomes.
- Unit tests for the retained Telecom outcome-classifier utility.

## Build and compatibility
- Android Gradle Plugin 8.7.3
- Kotlin Gradle plugin 2.0.21
- Gradle 8.9 in CI
- JDK 17 in CI
- compileSdk 35, targetSdk 35, minSdk 29 (Android 10)
- Intended to work with the device's installed Phone app; RingFlow itself does not replace that app.
- Android 16 / OEM-specific behaviour still requires physical-device validation. A successful CI build does not prove real SIM-call behaviour.

## First-run test procedure
1. Install the APK on a test phone with an active SIM.
2. Open RingFlow and grant Phone permission and Phone state permission when Android asks.
3. Add one test number that belongs to you or a consenting tester, or import a CSV with Name and Phone columns.
4. Start with one contact. Android should hand the call to the phone app already selected on the device.
5. End or complete the call, return to RingFlow, and verify the outcome. If Android does not expose a reliable result, it should show Needs Review rather than claiming the call connected.
6. Test an incoming call during a queue, pause/resume, app process termination, dual-SIM selection and reboot recovery separately.

## Safety and privacy
Use only for people and numbers you are authorised to call. Follow applicable Indian telecom, privacy, consent and Do-Not-Disturb/telemarketing rules. Do not use for unsolicited bulk calling. RingFlow does not bypass Android call controls. Stop the session if call state is uncertain.

## Future update: optional Office Mode
A future version may reintroduce a complete, separately tested default-dialer implementation. It must be opt-in, must satisfy Android's full default-dialer requirements, must explain restricted call-log access clearly, and must never be required for Standard Mode. Do not enable or expose it until verified on supported Android and OEM devices.

## Known limitations / next engineering work
- Standard Android phone-state callbacks do not expose a dependable per-call disconnect reason to an ordinary third-party app. The app must not claim a call connected unless it can observe that reliably.
- Office Mode's `InCallService` outcome detection is more detailed, but some disconnect causes remain ambiguous and are marked Needs Review. The default-dialer role request can still be refused by Android or an OEM build.
- If an outgoing attempt never produces an OFFHOOK callback, the delayed recovery path marks it Needs Review and pauses rather than assuming it ended or advancing.
- Add robust queue recovery after process death, failed call launch and permission changes.
- Verify call outcome behaviour on Android 10–16 and Infinix XOS / GT 30 Pro.
- Verify dual-SIM selection (SIM 1, SIM 2, Ask Every Time and System Default) on physical devices and confirm OEM-specific SIM chooser behaviour. The app-side Telecom account mapping is implemented on the feature branch; device validation is still required.
- Handle Android 15+ edge-to-edge window insets for target SDK 35.
- Add native .xlsx file import, contact editing, and consent/follow-up fields.

## CI build
See [BUILD_ON_GITHUB.md](BUILD_ON_GITHUB.md). Pull requests and pushes to main run JVM unit tests and build the debug APK; successful builds upload a 14-day artifact.
