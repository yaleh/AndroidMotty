# Plan: Local Package Flash

**Plan ID:** 013  
**Date:** 2026-04-23  
**Proposal:** `docs/proposals/proposal-local-package-flash.md`

---

## Phase Overview

### Phase 1. Flash Selection Model And Route State

Dependency: `009-flash-package-download-and-firmware-contract`, `012-flash-task-information-architecture-cleanup`

Goal:

- introduce a first-class local-versus-remote flash selection model in the FLASH route without breaking current remote project behavior

Stages:

1. `P1-S1` Add failing route-state and UI tests for remote selection, local selection replacement, picker-cancel preservation, and selector rendering of the `Local package...` footer action.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Refactor FLASH route state in `AppShell.kt` so the active selection is modeled explicitly as remote or local instead of only `selectedProjectId`.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Update `FlashProjectPanel` selector rendering so remote projects remain listed first and a fixed `Local package...` command row appears at the bottom with truthful selected-state copy.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- FLASH route no longer assumes every active selection is a remote `ProjectSummary`
- selecting a remote project replaces any prior local selection
- selecting `Local package...` does not change selection until a file is actually chosen
- cancelling the picker preserves the previous active selection
- the selector always renders `Local package...` after all remote projects
- touched route-state and FLASH selector logic have >=80% automated coverage

### Phase 2. Local Package Import And Validation

Dependency: Phase 1

Goal:

- parse a selected standard package zip into a validated local package model and `DownloadedFirmwareAssets`

Stages:

1. `P2-S1` Add failing parser tests covering valid standard package parsing, missing `firmware.json`, missing `flash_para.bin`, missing referenced firmware file, invalid `addr`, unsupported `chip`, and zip path traversal rejection.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Implement a dedicated local package parser/importer that reads a copied file or bytes, validates the standard package contract, and produces local package metadata plus `DownloadedFirmwareAssets`.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Add FLASH-page local-package UI state for `Picking`, `Validating`, `Ready`, and `Invalid(message)`, and surface local metadata/errors without reusing `FlashProgress`.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- valid standard package zips parse into the same execution asset model used by the existing programmer
- local validation rejects malformed or unsafe archives before flashing starts
- local package detail rendering shows package identity, artifact review data, and validation failures
- local validation state is distinct from runtime flash progress and remote project load state
- touched local parser and FLASH local-state logic have >=80% automated coverage

### Phase 3. Android Picker And Import Lifecycle

Dependency: Phase 2

Goal:

- wire Android document selection into the FLASH route in a way that is deterministic and does not depend on direct filesystem access

Stages:

1. `P3-S1` Add failing route or UI-state tests for picker launch handling, file-copy import success, import cancellation, and import failure propagation.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Implement document-picker wiring in `AppShell.kt` using an activity-result launcher and copy the selected `Uri` into app-private import storage before validation.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Add local import cleanup rules and state transitions so stale or failed imports do not silently override later remote selections or route refreshes.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- FLASH route can choose a local package through Android document selection
- import does not depend on direct local file paths from the picker
- cancelled imports leave the previous selection intact
- failed imports surface explicit local-package errors
- local import state does not get overridden by remote project refresh while still selected
- touched picker and import lifecycle logic have >=80% automated coverage

### Phase 4. Flash Runtime Integration And Network Guardrails

Dependency: Phase 3

Goal:

- reuse the existing flash runtime and programmer for local packages while proving local flashing is offline and remote flashing is unchanged

Stages:

1. `P4-S1` Add failing runtime and downloader regression tests proving remote flashing still uses `/firmware/...` plus `/sdk/flash_para/...`, while local flashing uses only package-derived assets and performs no HTTP asset requests.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 3
2. `P4-S2` Implement a runtime entry or internal adapter that starts flashing from already materialized local `DownloadedFirmwareAssets` while preserving shared connection, progress, cancel, and error flow.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Update FLASH action enablement and detail rendering so `Start flash` works for a ready local package, hides remote package-download UI while local selection is active, and keeps runtime progress/reporting consistent.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- local package flashing reaches the existing programmer through shared runtime flow
- local flashing does not call `/api/projects/{project_id}/package`, `/firmware/...`, or `/sdk/flash_para/...`
- remote project flashing still uses the current per-file network path
- cancel, progress, and error semantics remain shared across remote and local flashing
- remote package download controls are not shown when local selection is active
- touched runtime and FLASH action logic have >=80% automated coverage

### Phase 5. Review Closure And Evidence

Dependency: Phase 4

Goal:

- close documentation and validation gaps so proposal, plan, tests, and runtime behavior remain aligned

Stages:

1. `P5-S1` Run targeted unit and instrumented checks for FLASH selection, local package parsing, picker lifecycle, and runtime integration; fix any doc or assertion drift found during review.
   - Scope limit: <=150 lines changed
   - Dependency: Phase 4
2. `P5-S2` Capture manual validation notes against the live endpoint and one local standard package sample, confirming replacement semantics and no-network local flashing behavior.
   - Scope limit: <=100 lines changed
   - Dependency: `P5-S1`

Acceptance criteria:

- proposal, plan, and final implementation agree on replacement semantics: valid local package selection fully replaces current project selection
- automated coverage for touched parser, route-state, runtime, and FLASH UI logic stays >=80%
- manual validation confirms both remote and local flashing paths are understandable and non-conflicting

---

## Cross-Phase Rules

- Do not represent a local package as a fake remote `ProjectSummary` id.
- Do not route local package flashing through `/api/projects/{project_id}/package`.
- Do not reuse the remote firmware cache as storage for imported local packages.
- Do not overload `FlashProgress` with pre-flash validation or picker state.
- Keep `Download package` as a remote-project-only export action.
- Keep local package selection route-local; do not globalize it across tasks.
- Keep each stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines of planned production churn, excluding tests and fixtures where practical.
- Use TDD in every stage before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing tests first for selection replacement semantics, parser validation, picker cancellation, and runtime network guardrails
- prefer deterministic unit tests for zip parsing and route-state transitions
- add targeted Compose or instrumented tests for FLASH selector rendering, local-state messages, and action enablement

Coverage target:

- >=80% coverage for all touched parser, route-state, runtime, and FLASH UI logic
- prioritize explicit regression tests that prove local flashing does not silently use remote HTTP paths

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.FlashTaskPageTest,com.example.androidmotty.app.TaskPageStateIsolationTest"
```

Manual validation expectations:

1. point the app at `http://transformer.jx.lrfz.com:8765`
2. verify remote project selection still works and can flash through the existing runtime path
3. open `Local package...`, choose a valid standard package zip, and verify the local package fully replaces the remote selection
4. verify `Start flash` becomes available for the ready local package when a device is selected
5. verify local validation failures surface clear messages and do not silently fall back to the previous remote project
6. verify cancelling the picker leaves the previous selection unchanged
7. verify remote `Download package` controls disappear while a local package is active
8. verify local flashing performs no firmware or flash-parameter HTTP requests

---

## Dependency Notes

- Phase 1 must land first because replacement semantics cannot be implemented safely while FLASH selection is only a remote project id.
- Phase 2 depends on Phase 1 because parser output needs a first-class local selection state to attach to.
- Phase 3 depends on Phase 2 because picker wiring needs a concrete validated-import model and UI states to drive.
- Phase 4 depends on Phase 3 because runtime integration is only meaningful once local import lifecycle is stable.
- Phase 5 depends on Phase 4 because final review evidence must reflect the actual integrated behavior.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan preserves the earlier export-versus-execution boundary from `009` by treating local package import as execution input and remote package download as export
- the plan encodes the confirmed replacement behavior: local package selection supersedes the current remote project selection until the user explicitly chooses another input
- the plan requires explicit proof that local flashing is offline and remote flashing remains unchanged
- the plan keeps picker state, validation state, and runtime flashing state separate so the FLASH page does not collapse them into one ambiguous status channel
