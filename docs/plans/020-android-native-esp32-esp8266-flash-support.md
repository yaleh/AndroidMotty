# Plan: Android Native ESP32 / ESP8266 Flash Support

**Plan ID:** 020  
**Date:** 2026-04-29  
**Proposal:** `docs/proposals/proposal-android-native-esp32-esp8266-flash-support.md`

---

## Phase Overview

### Phase 1. Contract And Execution-Model Upgrade

Dependency: `009-flash-package-download-and-firmware-contract`, `013-local-package-flash`, `017-project-metadata-and-flash-cache-alignment`

Goal:

- make the Android client consume the upstream ESP-aware server contract and remove the universal `flash_para.bin` assumption from its execution asset model

Stages:

1. `P1-S1` Add failing parser, repository, and downloader tests for new project contract fields (`family`, ESP flash config), conditional `flash_para.bin`, and family-aware readiness rules.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Extend DTOs, parser, repository models, and display-state models so remote projects carry `family` plus ESP flash configuration, and `isFlashReady` is derived from supported family/chip plus addressed firmware validity.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Refactor `DownloadedFirmwareAssets`, downloader logic, and related cache behavior so `flashPara` becomes conditional and ESP execution config is preserved in the runtime asset model.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- `/api/projects` parsing preserves `family` and ESP flash configuration
- Android readiness no longer depends on `chip != "unknown"` alone
- `DownloadedFirmwareAssets` can represent both Bouffalo and Espressif execution inputs without fake placeholder values
- ESP remote projects do not request `/sdk/flash_para/{chip}` during asset download
- touched parser, repository, and downloader logic have >=80% automated coverage

### Phase 2. Family-Aware Runtime Routing

Dependency: Phase 1

Goal:

- separate flash-session lifecycle from protocol choice so the runtime can route BL61x and ESP inputs to different programmers without splitting the FLASH route

Stages:

1. `P2-S1` Add failing runtime and route-state tests proving protocol choice is derived from selected flash input family and that unsupported family/chip combinations fail before USB programming starts.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Introduce a `FlashProgrammerFactory` or equivalent routing layer and refactor `MonitorSessionRuntime` to select a programmer from the chosen input rather than receiving one fixed implementation at construction time.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Update `AppShell.kt`, FLASH route state, and any injected production wiring so BL61x still resolves to the current implementation while ESP routes into a separate programmer slot that can remain stubbed or unsupported until Phase 3 lands.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- `MonitorSessionRuntime` still owns one shared flash-session lifecycle
- protocol selection no longer depends on one globally injected `Bl61xFlashProgrammer`
- unsupported family/chip combinations fail with explicit, user-visible errors before write commands begin
- BL61x remote and local flashing still route into the existing BL61x programmer path
- touched runtime-routing logic has >=80% automated coverage

### Phase 3. Native Android Espressif Programmer

Dependency: Phase 2

Goal:

- add a dedicated Android-native Espressif programmer for `esp32` and `esp8266` while leaving BL61x protocol code isolated

Stages:

1. `P3-S1` Add failing unit tests for Espressif boot-entry signaling, sync flow, segment-addressed writes, progress reporting, cancellation, and per-chip baud handling for `esp32` versus `esp8266`.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Implement `EspFlashProgrammer` using the existing `SerialConnection` abstraction, including control-line bootloader entry attempts, protocol handshake, addressed writes, and shared `FlashEvent` reporting.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Integrate the new programmer into the family-aware factory and add regression tests proving BL61x remains isolated from ESP protocol behavior.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- Android can execute a native Espressif flash path for `esp32` and `esp8266`
- BL61x and Espressif protocol implementations remain in separate classes
- ESP execution uses addressed segments and family-specific flash config rather than `flash_para.bin`
- cancellation, disconnect, and progress reporting remain compatible with existing FLASH UI behavior
- touched programmer and runtime-integration logic have >=80% automated coverage

### Phase 4. Local Package Compatibility For BL61x And ESP

Dependency: Phase 3

Goal:

- align local package import with the upstream ESP-capable package contract so local and remote inputs converge to the same family-aware execution model

Stages:

1. `P4-S1` Add failing parser and FLASH UI tests for BL61x packages with required `flash_para.bin`, ESP packages without `flash_para.bin`, and package-manifest preservation of family-aware execution config.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 3
2. `P4-S2` Refactor `LocalFlashPackageParser` and local-package models so chip validation, `flash_para.bin` requirements, and manifest parsing follow family-aware rules instead of BL61x-only rules, including deriving `family` from `chip` when package manifests omit an explicit family field.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Update FLASH-page local-selection rendering and start-flash enablement so local ESP packages are treated as first-class flash inputs through the same runtime routing used by remote ESP projects.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- local BL61x packages still require `flash_para.bin`
- local ESP packages validate successfully without `flash_para.bin` when manifest data is otherwise complete
- local and remote ESP inputs converge to the same family-aware execution asset model
- FLASH route start-flash behavior is consistent between remote ESP projects and local ESP packages
- touched local parser and FLASH local-selection logic have >=80% automated coverage

### Phase 5. UI Truthfulness, Regression Guardrails, And Validation Closure

Dependency: Phase 4

Goal:

- close readiness, UX, and regression gaps so the Android app reports ESP support truthfully and preserves existing BL61x behavior

Stages:

1. `P5-S1` Add failing Compose, route-state, and runtime regression tests for supported-family readiness, unsupported-family blocked states, BL61x regression routing, and ESP no-`flash_para` download behavior.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 4
2. `P5-S2` Update FLASH-page copy, detail rendering, and error handling so supported-family behavior is explicit and unsupported-family states remain actionable rather than ambiguous.
   - Scope limit: <=200 lines changed
   - Dependency: `P5-S1`
3. `P5-S3` Run final targeted validation, reconcile any proposal/plan/test drift, and capture review notes proving Android-native ESP flashing support and BL61x non-regression.
   - Scope limit: <=150 lines changed
   - Dependency: `P5-S2`

Acceptance criteria:

- the FLASH route does not overstate support for chips or families the Android build cannot program natively
- BL61x behavior remains unchanged from the user perspective except where family-aware metadata is now shown
- ESP remote flashing and local-package flashing both avoid `flash_para.bin` assumptions
- proposal, plan, and tested implementation remain aligned on family-aware execution and shared FLASH lifecycle
- touched FLASH UI and regression logic have >=80% automated coverage

---

## Cross-Phase Rules

- Do not keep `Bl61xFlashProgrammer` as the only production flash implementation.
- Do not infer protocol family from a duplicate client-side whitelist when server `family` is available.
- Do not require `flash_para.bin` for `espressif` execution inputs.
- Do not split the user-facing FLASH route into separate BL61x and ESP task surfaces.
- Do not create a new session owner for Espressif flashing.
- Do not represent remote ESP and local ESP as different runtime execution models.
- Do not route remote flashing through package zip download just to support ESP.
- Keep each stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines of planned production churn, excluding tests and fixtures where practical.
- Use TDD in every stage before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing tests first for contract parsing, family-aware readiness, runtime routing, Espressif programmer behavior, and local-package compatibility
- keep protocol tests deterministic with fake or scripted `SerialConnection` implementations rather than depending on live hardware for correctness gates
- add targeted Compose or route-state tests for FLASH readiness, blocked states, and local-package behavior

Coverage target:

- >=80% coverage for all touched parser, repository, downloader, runtime-routing, programmer, and FLASH UI logic
- prioritize explicit regression tests proving BL61x still works and ESP no longer depends on `flash_para.bin`

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.FlashTaskPageTest,com.example.androidmotty.app.TaskPageStateIsolationTest,com.example.androidmotty.usb.UsbMonitorScreenTest"
```

Manual validation expectations:

1. point the app at a server that implements [proposal-esp32-esp8266-flash-support.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/references/proposal-esp32-esp8266-flash-support.md)
2. verify BL61x remote flashing still works through the existing Android UX
3. verify an ESP32 remote project becomes flashable without `flash_para.bin`
4. verify an ESP local package without `flash_para.bin` can be imported and flashed
5. verify an unsupported family or unsupported chip is blocked before runtime programming begins
6. verify ESP flashing does not trigger `/sdk/flash_para/{chip}` requests
7. verify cancellation and disconnect behavior remain consistent across BL61x and ESP runs

---

## Dependency Notes

- Phase 1 must land first because every later runtime and package change depends on a family-aware project and execution model.
- Phase 2 depends on Phase 1 because protocol routing cannot be separated cleanly while assets are still BL61x-shaped.
- Phase 3 depends on Phase 2 because the new programmer needs a stable runtime-routing seam instead of a hard-wired global injection point.
- Phase 4 depends on Phase 3 because local ESP package support is only meaningful once a real native ESP execution path exists.
- Phase 5 depends on Phase 4 because final readiness and regression review should validate the full integrated remote-plus-local experience.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan treats the upstream server proposal as an accepted prerequisite rather than re-planning server work inside the Android repo
- the plan upgrades the Android client in the same order implied by the proposal: contract -> assets -> routing -> programmer -> local package compatibility -> review closure
- the plan preserves one shared FLASH route and one shared runtime lifecycle while making protocol choice family-aware
- the plan requires proof of both directions that matter most:
  - BL61x flashing still works
  - ESP flashing no longer depends on BL61x-only assumptions
