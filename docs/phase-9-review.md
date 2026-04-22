# Phase 9 Review

Date: 2026-04-22  
Plan: `docs/plans/009-flash-package-download-and-firmware-contract.md`  
Proposal: `docs/proposals/proposal-flash-package-download-and-firmware-contract.md`

## Phase 1

Artifacts reviewed in this phase:

- Prototype image: [mobile-flash.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/mobile-flash.png)
- Android prototype evidence: [phase1-flash-prototype-device.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/phase1-flash-prototype-device.png)
- Android runtime evidence: [phase1-flash-runtime-device.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/phase1-flash-runtime-device.png)

TDD coverage executed in this phase:

- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest --tests "com.example.androidmotty.data.api.MottyApiParserTest"`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest --tests "com.example.androidmotty.feature.projects.ProjectRepositoryTest"`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest --tests "com.example.androidmotty.data.api.FirmwareArtifactDownloaderTest"`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:compileDebugAndroidTestKotlin`

Changes made in this phase:

- project parsing now preserves `package.available`, `package.filename`, and `package.reason`
- firmware addresses are nullable in the API model and flash-readiness is derived explicitly
- Flash review UI now distinguishes `FLASH READY`/`FLASH BLOCKED` from `PACKAGE READY`/`PACKAGE UNAVAILABLE`

Observed comparison outcome:

- prototype review state now surfaces package/export information without collapsing it into flash transport
- runtime review confirmed the Flash page still loads as the task-local project/flash surface
- earlier DNS resolution failure for `transformer.jx.lrfz.com` was environmental, not a proposal/code mismatch

Architect check for this phase:

- `P1-S1` to `P1-S3` complete
- the Android client now models the API contract gap called out in the proposal and no longer assumes every firmware entry is directly flashable

## Phase 2

Artifacts reviewed in this phase:

- Prototype image: [mobile-flash.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/mobile-flash.png)
- Android runtime evidence: [phase2-flash-runtime-device.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/phase2-flash-runtime-device.png)
- Android prototype evidence: [phase2-flash-prototype-device.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/phase2-flash-prototype-device.png)

Device verification:

- real device: `23013PC75G` via `192.168.100.154:43045`
- runtime launch used `debug_route=flash` and `debug_base_url=http://192.168.3.246:8765`
- prototype launch used `debug_route=flash` and `debug_flash_review_state=prototype`

TDD coverage executed in this phase:

- `.\gradlew.bat --no-daemon :app:testDebugUnitTest --tests "com.example.androidmotty.data.api.ProjectPackageDownloaderTest"`
- `.\gradlew.bat --no-daemon :app:compileDebugAndroidTestKotlin`

Changes made in this phase:

- added dedicated package download pipeline in `ProjectPackageDownloader`
- stored downloaded zips under task-local package storage instead of the firmware execution cache
- wired Flash-page package download state separately from `FlashProgress` and session ownership

Observed comparison outcome:

- prototype review state now shows `Download package` as a secondary action beneath package readiness and filename
- runtime device page successfully loads real project data from the live server and keeps flash progress independent from package state
- the Xiaomi/MIUI ROM denies both `adb shell input` and instrumentation `UiAutomation` click injection with `INJECT_EVENTS` restrictions, so live operator-free package-button execution could not be automated on this phone

Architect check for this phase:

- `P2-S1` to `P2-S3` complete in production code and automated coverage
- package export remains outside `MonitorSessionRuntime`, outside `FlashProgress`, and outside the firmware cache, which is the main architecture boundary required by the proposal
- residual validation gap: live button click on this specific phone is blocked by ROM policy, not by the app; endpoint construction, filename preservation, and error mapping are covered by unit tests

## Phase 3

Artifacts reviewed in this phase:

- Prototype image: [mobile-flash.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/mobile-flash.png)
- Android runtime evidence: [phase2-flash-runtime-device.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/phase2-flash-runtime-device.png)
- Android prototype evidence: [phase2-flash-prototype-device.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/phase2-flash-prototype-device.png)

TDD coverage executed in this phase:

- `.\gradlew.bat --no-daemon :app:testDebugUnitTest --tests "com.example.androidmotty.data.api.FirmwareArtifactDownloaderTest" --tests "com.example.androidmotty.data.api.ProjectPackageDownloaderTest"`
- `.\gradlew.bat --no-daemon :app:testDebugUnitTest`
- `.\gradlew.bat --no-daemon :app:compileDebugAndroidTestKotlin`

Changes made in this phase:

- added regression coverage proving flash execution still requests only `/firmware/{project_id}/{filename}` and `/sdk/flash_para/{chip}`
- disabled `Start flash` when the selected project is not flash-ready
- kept package download as a secondary button inside the project panel rather than a new primary action or session mode

Observed comparison outcome:

- prototype state still presents `Start flash` as the dominant bottom action and package export as a subordinate control in the project card
- runtime state keeps project selection and progress in the same Flash task surface without introducing a package-session owner
- the primary CTA now matches the plan more closely because non-flashable projects no longer look executable

Architect check for this phase:

- `P3-S1` to `P3-S3` complete
- code, tests, and UI now all preserve the proposal’s export-vs-execution boundary: zip download is available, but flashing still uses the existing per-file firmware contract

## Final Disposition

- Plan 009 is implemented end-to-end.
- The only residual constraint is device-policy-based interaction blocking on this MIUI phone, which prevented automated live tapping of the package button despite the page and live project data loading correctly.
- No proposal/plan violation remains open in production code.
