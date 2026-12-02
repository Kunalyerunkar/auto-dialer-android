# Build the APK with GitHub Actions

The repository includes `.github/workflows/android-debug-apk.yml`.

## What the workflow does
- Uses an Ubuntu hosted runner.
- Installs JDK 17, Android SDK Platform 35 and Build Tools 35.0.0.
- Uses Gradle 8.9 with Android Gradle Plugin 8.7.3.
- Runs `gradle clean :app:testDebugUnitTest :app:assembleDebug`.
- Uploads `app-debug.apk` as a workflow artifact for 14 days.

## Trigger
The workflow runs on pull requests and pushes to `main` or `master`. It can also be started manually from **Actions → Build Android APK → Run workflow**.

## Download the APK
After a successful run, open the workflow run under **Actions**, find **Artifacts**, and download `auto-call-helper-debug-apk`.

## Important
The artifact is a debug APK, not signed for Play Store release. A successful build does not prove SIM calls or auto-next behaviour work on physical phones; those require device testing. GitHub-hosted Actions use is subject to account quotas and storage limits.
