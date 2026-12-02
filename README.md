# RingFlow – Smart Call Queue

**Version 0.7.0 – Android 16 dialer readiness preview**

A free, local-first Android project for sequentially calling a user-managed list of contacts. Contact data is stored in a local SQLite database. No account, paid API, cloud service, or subscription is used by the app. Normal mobile carrier charges may apply.

## Included
- Manual contact entry.
- UTF-8 CSV import (Name,Phone columns). Native .xlsx import is not included; save Excel sheets as CSV UTF-8.
- Local SQLite contact storage.
- Start and pause queue.
- Call outcomes: Pending, Calling, Connected, Not Answered, Busy, Failed and Needs Review.
- Tap any contact to manually correct its call outcome.
- Standard Mode marks completed attempts Needs Review when Android does not expose a reliable per-call result.
- Sequential outgoing calls initiated through Android's ACTION_CALL intent.
- InCallService call lifecycle callbacks connected to the queue for matched outgoing calls.
- Telecom disconnect classification: Connected, Not Answered, Busy, Failed or Needs Review.
- Conservative outcome mapping based on whether the call reached Telecom STATE_ACTIVE.
- Unit tests for disconnect classification.
- Tracks multiple Telecom calls and pauses rather than starting another queued call while any call remains active.
- Incoming calls pause the queue.
- CSV parser supports quoted commas and escaped double quotes.
- Optional Android default-dialer role request through RoleManager (Office Mode).
- Standard Mode remains available without becoming the default dialer.
- Android Default apps settings guidance for switching back to the user's personal Phone app.
- Dial-pad entry and state-aware incoming/ongoing call UI for Office Mode.
- Read-only device call history screen, shown only after the user opts into Office Mode and Android grants call-log access.
- Standard Mode never requests call-log access.

## Build status
This repository contains an engineering preview and a GitHub Actions workflow that runs JVM unit tests and assembles a debug APK on pull requests and pushes to main. It is not yet a production-ready dialer. A successful compilation does not prove real SIM-call behaviour.

## Build configuration
- Android Gradle Plugin 8.7.3
- Kotlin Gradle plugin 2.0.21
- Gradle 8.9 in CI
- JDK 17 in CI
- compileSdk 35, targetSdk 35, minSdk 29 (Android 10)

## First-run test procedure
1. Install only on a spare/test phone or emulator with telephony support.
2. Open the app and grant the phone-call permission.
3. Standard Mode does not require changing the default Phone app. To test optional Office Mode, tap **Enable Office Mode** and accept Android's system role prompt only if you want RingFlow to become the default Phone app.
4. Add one test number belonging to you or a consenting tester.
5. Test one call first. Verify incoming-call UI, answer/decline, end-call handling and queue pause behaviour before adding more contacts.
6. Test dual-SIM selection, call waiting and reboot/process recovery separately.

## Safety and privacy
Use only for people and numbers you are authorised to call. Follow applicable Indian telecom, privacy, consent and Do-Not-Disturb/telemarketing rules. Do not use for unsolicited bulk calling. The app does not bypass Android call controls. Stop the session if call state is uncertain.

## Office Mode behaviour
- Office Mode is opt-in; the app requests `RoleManager.ROLE_DIALER` only after the user taps Enable Office Mode.
- To switch back, use Android **Settings → Apps → Default apps → Phone app** and select the personal dialer. Android owns the role selection; RingFlow cannot silently assign another app.
- The Office Mode UI is an engineering preview. Verify the full incoming/outgoing call experience and Android dialer qualification on physical devices before relying on it.

## Remaining engineering work
- Verify the new CI build and fix any compiler or packaging errors.
- Validate default-dialer qualification and full incoming/ongoing call UI on physical devices.
- Confirm whether Android 16 / Infinix XOS grants restricted call-log permission to an opted-in default dialer installed from a GitHub APK.
- Verify notification and full-screen intent behaviour across Android versions and OEMs; the app now checks Android 14+ full-screen-intent access and falls back to a normal call notification.
- Handle Android 15+ edge-to-edge window insets for the dashboard and in-call UI (target SDK 35).
- Add explicit SIM selection and test dual-SIM devices.
- Improve Standard Mode recovery when an outgoing attempt never produces an OFFHOOK callback; ambiguous outcomes must remain Needs Review.
- Add robust queue recovery after process death, call failure and permission changes.
- Add native .xlsx import, editing/removal, outcomes and consent/follow-up fields.
- Test on Infinix GT 30 Pro and representative cross-brand devices before claiming compatibility.

## CI build
See [BUILD_ON_GITHUB.md](BUILD_ON_GITHUB.md). Pull requests and pushes to main run unit tests and build the debug APK; successful builds upload a 14-day artifact.
