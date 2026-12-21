# SpaceJump release checklist

Read [the implementation handoff](payment-handoff.md) first. Work from `feature/payment-accessibility-safety`. The branch already includes the payment safeguards.

## Local verification completed

The original package assembled successfully with Android SDK 35, JDK 19 and cached Gradle 8.13. All 83 debug unit tests passed with zero skips. APK metadata confirmed `com.spacejump.app` and label SpaceJump. The local build uses the debug signing fallback. The repository workflow uses the Gradle wrapper and Java 17. Check its result for the exact commit before merging.

## Checks for Claude and the maintainer

- [ ] Review the diff against current main. Run `./gradlew testDebugUnitTest assembleRelease` or `gradlew.bat testDebugUnitTest assembleRelease` on Windows. Inspect `PaymentPolicyTest.kt`. Unit tests cover package matching, extra apps, unknown and split windows, checkout labels and launcher taps. They do not exercise Android service teardown or a bank.
- [ ] Confirm the GitHub Actions **Build APK** run passes. If a signed artifact is available, verify its application ID, certificate against the previous official release and increasing version code. Avoid installing a debug-signed build over an official installation.
- [ ] On a test device disable both experimental and original services first. Establish that Google Pay opens without a block. Install the candidate over the original and confirm settings survive. Enable only the candidate among the SpaceJump builds.
- [ ] With voice idle, open Google Pay manually. Check Android Accessibility shows SpaceJump off. Repeat during a benign voice session. Confirm microphone, notification, overlay and queued actions stop. Verify the payment app stays open. Use the provider's test environment where available. No real transfer is required for switch-off checks.
- [ ] Try PhonePe, Paytm, BHIM, an extra selected app and split screen. Test manual switch-off before launching a bank. On a persistent block follow the provider's recovery instructions.
- [ ] Leave the protected app, re-enable SpaceJump manually and start a fresh session. Confirm no old command resumes. Regression-test voice, launching, typing, gestures, screenshot-assisted navigation and split screen on non-sensitive content.
- [ ] Record device, Android build, provider version, timing and sanitized outcomes. Review accidental shutdowns on multipurpose apps and missed embedded checkout screens.

## GitHub release process

After owner approval, merge the reviewed branch into main. The existing `.github/workflows/build-apk.yml` runs tests and builds on code pushes. Publishing requires signing secrets and a manual **Actions → Build APK → Run workflow** on **main** with **Publish** enabled. Verify the resulting tag, signed APK and release notes. Keep signing keys in GitHub secrets.

Suggested release note

> SpaceJump now switches off its own accessibility service when it detects a protected payment app. You can also turn it off before paying or add apps in Settings. Close the payment app and manually turn SpaceJump back on to resume voice control. Detection varies by device and app.
