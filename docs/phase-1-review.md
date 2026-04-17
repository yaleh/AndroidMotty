# Phase 1 Review

Date: 2026-04-17
Plan: `docs/plans/001-android-client.md`
Proposal: `docs/proposals/proposal-android-client.md`

## Validation

- `.\gradlew.bat :app:testDebugUnitTest` passed.
- `.\gradlew.bat :app:assembleDebug` produced `app/build/outputs/apk/debug/app-debug.apk`.
- Live contract fixture was captured from `http://transformer.jx.lrfz.com:8765/api/projects` and committed under `app/src/test/resources/fixtures/projects.json`.
- Real-device validation was run on 2026-04-17 against Android device `23013PC75G`.
- The app installed successfully through `adb install -r`.
- A runtime defect was found and fixed during device validation: `INTERNET` permission and cleartext HTTP support were missing from the manifest.
- `.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest` passed after adding device-backed API instrumentation coverage.
- Device DNS could not resolve `transformer.jx.lrfz.com`, while the development machine resolved it to `192.168.3.246`. The hostname test is therefore documented as environment-dependent, and the connected instrumentation test validates the reachable server IP instead.

## Architect Check

- `P1-S1` satisfied: the app now has an explicit navigation shell and a configuration storage seam instead of a single hard-coded activity view.
- `P1-S2` satisfied: `/api/projects` is modeled through typed DTOs, an HTTP client seam, and repository mapping tests backed by a captured live fixture.
- `P1-S3` satisfied: the project list screen is now driven by a repository-backed presenter and can render live project data from the configured service URL.

## Gaps

- Coverage is enforced by tests on touched logic, but Jacoco reporting is not yet configured, so the `>=80%` target is not machine-reported.
- Connected Android instrumentation is now available, but live-hostname validation still depends on the device network/DNS environment.
