# RingFlow – Smart Call Queue

**Version 0.4.0 – RingFlow test build**

A free, local-first Android project for sequentially calling a user-managed list of contacts. Contact data is stored in a local SQLite database. No account, paid API, cloud service, or subscription is used by the app. Normal mobile carrier charges may apply.

## Included
- Manual contact entry.
- UTF-8 CSV import (Name,Phone columns). Native .xlsx import is not included; save Excel sheets as CSV UTF-8.
- Local SQLite contact storage.
- Start and pause queue.
- Call outcomes: Pending, Calling, Connected, Not Answered, Busy, Failed and Needs Review.
- Tap any contact to manually correct its call outcome.
- Completed call attempts are marked Needs Review instead of being incorrectly labelled Attempted.
- Telecom-based outgoing calls using TelecomManager.placeCall.
- InCallService call lifecycle callbacks; queue advancement is intended to follow the queue-originated Telecom call's removal.
- Tracks multiple Telecom calls and pauses rather than starting another queued call while any call remains active.
- Incoming calls pause the queue.
- CSV parser supports quoted commas and escaped double quotes.
- Default-dialer role request, dial-pad entry and basic incoming/ongoing call UI.

## Build status
This repository contains an engineering preview and a GitHub Actions workflow to assemble a debug APK. It is not yet a production-ready dialer. The build has not yet been verified by a completed CI run. A successful compilation would still not prove real SIM-call behaviour.

## Build configuration
- Android Gradle Plugin 8.7.3
- Kotlin Gradle plugin 2.0.21
- Gradle 8.9 in CI
- JDK 17 in CI
- compileSdk 35, targetSdk 35, minSdk 29 (Android 10)

## First-run test procedure
1. Install only on a spare/test phone or emulator with telephony support.
2. Open the app and grant the phone-call permission.
3. Tap **Set as default dialer** and accept the Android system prompt only if comfortable replacing the current phone app.
4. Add one test number belonging to you or a consenting tester.
5. Test one call first. Verify incoming-call UI, answer/decline, end-call handling and queue pause behaviour before adding more contacts.
6. Test dual-SIM selection, call waiting and reboot/process recovery separately.

## Safety and privacy
Use only for people and numbers you are authorised to call. Follow applicable Indian telecom, privacy, consent and Do-Not-Disturb/telemarketing rules. Do not use for unsolicited bulk calling. The app does not bypass Android call controls. Stop the session if call state is uncertain.

## Remaining engineering work
- Run CI build and fix any compiler or packaging errors.
- Review default-dialer qualification against Android requirements.
- Verify notification and full-screen intent behaviour across Android versions.
- Add explicit SIM selection and test dual-SIM devices.
- Improve call-outcome detection: Android does not reliably expose answered, busy and no-answer results to a non-default dialer, so manual outcome confirmation is currently provided.
- Add robust queue recovery after process death, call failure and permission changes.
- Add native .xlsx import, editing/removal, outcomes and consent/follow-up fields.
- Test on Infinix GT 30 Pro and representative cross-brand devices before claiming compatibility.

## CI build
See [BUILD_ON_GITHUB.md](BUILD_ON_GITHUB.md). On pushes to main, GitHub Actions attempts to build the debug APK and uploads it as a 14-day artifact if successful.
