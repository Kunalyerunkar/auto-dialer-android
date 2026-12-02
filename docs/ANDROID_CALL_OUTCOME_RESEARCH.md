# RingFlow Android call-outcome research

Research checked: 2 December 2026. This note records the Android platform behaviour used for the call-outcome implementation. Re-check the official references when changing target SDK or Android Telecom integration.

## Findings from Android's public APIs

1. **Default Phone app / Office Mode**
   - Android exposes the dialer role as `RoleManager.ROLE_DIALER` (API 29).
   - A qualifying default phone app must handle `Intent.ACTION_DIAL` and provide a functioning `InCallService` with incoming and ongoing call UI. Merely declaring the service is not enough.
   - Source: https://developer.android.com/reference/android/telecom/InCallService
   - Source: https://developer.android.com/reference/android/app/role/RoleManager

2. **Per-call disconnect details**
   - `Call.Details.getDisconnectCause()` is available from API 23 for a disconnected Telecom call.
   - The cause includes a generic code such as BUSY, REMOTE, ERROR, LOCAL, CANCELED, MISSED, REJECTED, RESTRICTED, OTHER, UNKNOWN and additional codes.
   - Source: https://developer.android.com/reference/android/telecom/Call.Details
   - Source: https://developer.android.com/reference/android/telecom/DisconnectCause

3. **Android 14 full-screen notification access is conditional**
   - Android 14+ allows users and OEM policy to control USE_FULL_SCREEN_INTENT. The platform provides NotificationManager.canUseFullScreenIntent(); when access is unavailable, RingFlow must fall back to a normal high-priority call notification instead of assuming the screen can launch.
   - Source: https://source.android.com/docs/core/permissions/fsi-limits
   - Source: https://developer.android.com/about/versions/14/behavior-changes-14

4. **Android 15 edge-to-edge affects this app's target SDK**
   - RingFlow targets SDK 35. On Android 15+, system bars can overlap app content unless activities handle window insets. Main dashboard and the custom call screen need visual checks and inset handling on API 35+.
   - Source: https://developer.android.com/develop/ui/views/layout/edge-to-edge

5. **The REMOTE code is not sufficient by itself**
   - Android documents REMOTE as either the remote party ending an ongoing call or an outgoing call not answered by the remote party.
   - RingFlow therefore records whether Telecom reported the call in STATE_ACTIVE before it disconnected. REMOTE before ACTIVE is mapped to Not Answered; a call that reached ACTIVE is Connected even if the remote party later disconnected it.
   - BUSY is mapped to Busy. ERROR and RESTRICTED are mapped to Failed. Unclear codes stay Needs Review.

6. **Standard Mode has less information**
   - A non-default dialer using `TelephonyManager` call-state callbacks sees broad IDLE, RINGING and OFFHOOK states, not the same per-call disconnect cause exposed through `InCallService`.
   - Android marks `PhoneStateListener.LISTEN_CALL_STATE` deprecated in API 31 and recommends `TelephonyCallback.CallStateListener`.
   - Source: https://developer.android.com/reference/android/telephony/PhoneStateListener
   - Standard Mode must not claim it can reliably distinguish busy, rejected, answered, no-answer and failed outcomes. Ambiguous endings stay Needs Review.

## Implementation policy

- Match a Telecom outgoing call to the currently queued contact by normalized phone number before changing that contact.
- Track STATE_ACTIVE for the matched call.
- Process the matched call's disconnect once in `InCallService.onCallRemoved`.
- Never label a call Connected merely because it entered OFFHOOK.
- Do not infer an outcome from UNKNOWN, CANCELED, LOCAL-before-active, MISSED-on-outgoing, REJECTED-on-outgoing or OTHER. Use Needs Review.
- If the call object or number cannot be matched, do not update the queued contact from that unrelated call.
- Keep Standard Mode available without changing the user's default Phone app.

## Remaining device validation

This code cannot be fully validated from GitHub alone. Test on physical devices and carriers:
- Office Mode: outgoing answered then hung up by either side; no answer; busy; user cancels while ringing; network failure; incoming call answer/reject; call waiting; full-screen-intent permission granted and denied.
- Standard Mode: same call scenarios with the personal Phone app remaining default; verify ambiguous states are Needs Review and queue does not skip contacts.
- Dual SIM: default SIM, per-call SIM choice, SIM unavailable, switching data/SIM.
- Process lifecycle: app backgrounded, process killed, reboot during a session, permission revoked.
- Android 15+ edge-to-edge: check the dashboard and in-call UI against status/navigation bars.\n- OEM behaviour: Infinix/XOS plus at least one Pixel/AOSP-style device and one Samsung device.

A passing CI build proves compilation and unit tests only. It does not prove SIM/network behaviour, dialer-role eligibility on every OEM, or production readiness.
