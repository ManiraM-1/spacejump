# SpaceJump payment safety handoff for Claude

[Branch](https://github.com/ManiraM-1/spacejump/tree/feature/payment-accessibility-safety) · [Compare with main](https://github.com/ManiraM-1/spacejump/compare/main...feature/payment-accessibility-safety) · Base commit `335222c72fbc6067a8e34e40836be9eb01f087bf`

## Scope

Review the existing implementation on `feature/payment-accessibility-safety`. Use the original application ID `com.spacejump.app`, app name, CI versioning and signing. No test APK identity, keys, release assets or workflow changes belong in the merge. Keep the single voice workflow, screenshots, OpenRouter, gestures and split screen. No shortcut, silent reactivation or background usage tracking was requested.

## Why this version exists

Google Pay India showed “Payments blocked for safety” with accessibility enabled. Stopping the voice session and guarding payment actions alone did not clear it. A second build removed screenshot access and the warning persisted. Test 3 restored screenshots and called Android's [disableSelf()](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#disableSelf()) on detecting protected apps. The owner observed automatic switch-off and a successful payment on one phone with the separate Test 3 package. This is evidence for that configuration only. The exact Google Pay check is unknown. See [Google Pay recovery guidance](https://support.google.com/pay/india/answer/17165523?hl=en-GB).

## Implementation map

Paths below are relative to `app/src/main/java/com/spacejump/app` unless noted.

- `phone/PaymentApps.kt` queries handlers of `upi://pay` using the manifest visibility declaration. `phone/PaymentPolicy.kt` combines these with known packages and local user selections. The list reloads on service connection, session start and saving selections.
- `service/SpaceJumpService.kt` checks package identities at connection, on accessibility events even when idle, and across visible application windows on window changes. The XML enables window-change events and removes the previous 100 ms notification delay. The service calls `turnOffAccess()`, invalidates cached readings, requests `disableSelf()` and cleans up the session, speech, overlay and notification. Only SpaceJump's own service is disabled. The in-app state changes immediately, so confirm actual switch-off in Android settings.
- `phone/AccessibilityPhone.kt` checks packages before reading, dispatching actions, resolving launches and around screenshots. Unknown windows can block actions. `agent/Guard.kt` checks accessible labels, resource IDs and action targets. A suspected checkout in an ordinary app can stop a session without disabling the service. The branch also replaces the outdated instruction to complete payments in `model/Brief.kt` and removes an unused duplicate window helper from Test 3.
- `ui/MainActivity.kt` provides a proactive off button. `ui/SettingsActivity.kt` lets users add apps under **Settings → Payment apps**. Saving ends a running session. Closing a payment app does not restore access. The user must re-enable SpaceJump manually, then start a new session.

## Release risks and test priorities

- A payment app can check before Android delivers the event. Use the off button before opening a bank for the strongest separation. Never promise universal UPI compatibility or Google verification.
- Multipurpose UPI handlers are protected throughout the app. Newly installed providers may need a list refresh. Embedded web checkouts, localized labels and custom controls can be missed. Broad terms such as “subscribe” may stop unrelated tasks. Review these tradeoffs before widening matching.
- Screen text and screenshots can still reach OpenRouter during sessions. A window change cannot recall previously sent data or guarantee cancellation of an in-flight gesture. Do not collect PINs, API keys, screenshots of payment details or live transaction data in issue reports.
- Evaluate event load and idle battery use with zero notification delay. Check stale window events, split screen, repeated switch-off and re-enable cycles. Preserve manual reactivation and leave other accessibility services alone.

See [release checklist](payment-release-checklist.md) for verification and GitHub release steps.
