# Plan: Flash Package Download And Firmware Contract Clarification

**Plan ID:** 009  
**Date:** 2026-04-21  
**Proposal:** `docs/proposals/proposal-flash-package-download-and-firmware-contract.md`

---

## Phase Overview

### Phase 1. Project Contract Completion

Dependency: `001-android-client`, `004-task-oriented-ui`, `007-tunnel-flash-prototype-fidelity`

Goal:

- complete the Android project model so Flash can distinguish package availability, package reason, and flash readiness without changing flashing transport behavior

Stages:

1. `P1-S1` Add failing parser and repository tests for package metadata, nullable firmware addresses, and non-flashable fallback projects.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Extend DTOs, parser, and repository/UI models to carry package metadata and flash-readiness inputs.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Update Flash task rendering to show package availability and package-unavailable reason without adding the download action yet.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- `/api/projects` parsing preserves `package.available`, `package.filename`, and `package.reason`
- the client no longer assumes `firmware[*].addr` is always present
- Flash UI can differentiate package exportability from flash readiness
- touched parser, repository, and Flash-page logic have >=80% automated coverage

### Phase 2. Package Download Pipeline

Dependency: Phase 1

Goal:

- add a package-export path that downloads `/api/projects/{project_id}/package` without affecting flash execution code paths

Stages:

1. `P2-S1` Add failing tests for package endpoint request construction, filename preservation, and endpoint-specific error mapping for `404` and `409`.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Implement a dedicated package download API/repository capability that fetches one zip payload and keeps it separate from `FirmwareArtifactDownloader`.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Add Flash-page state and action wiring for package download progress, success, and failure without routing through `MonitorSessionRuntime`.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- package download calls only `/api/projects/{project_id}/package`
- package export preserves the server-provided filename semantics where practical
- package download state is separate from `FlashProgress` and serial-session ownership
- package bytes are stored or handed off separately from the firmware execution cache
- `404` and `409` package failures surface as user-meaningful Flash-page download errors
- touched package-download code has >=80% automated coverage

### Phase 3. Flash Transport Guardrails And UX Closure

Dependency: Phase 2

Goal:

- prove by code and tests that the new package capability did not change the flashing artifact contract

Stages:

1. `P3-S1` Add failing regression tests proving `Start flash` still downloads firmware via `/firmware/{project_id}/{filename}` and flash parameters via `/sdk/flash_para/{chip}`.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Tighten Flash-page enablement and copy so package download stays secondary while flash start remains gated by flash readiness.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Capture final docs/review evidence and verify proposal-plan-code alignment around the export-versus-execution boundary.
   - Scope limit: <=100 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- flashing continues to use `/firmware/...` and `/sdk/flash_para/...` only
- package download does not introduce a new session owner or call into `flashProgrammer`
- Flash page presents `Start flash` as the primary execution action and package download as a secondary export action
- regression and UI-state coverage for touched Flash/task code remains >=80%

---

## Cross-Phase Rules

- Do not replace `FirmwareArtifactDownloader` with zip download or zip extraction logic.
- Do not route package download through `MonitorSessionRuntime`.
- Do not add a new `SessionOwner` or overload `FlashProgress` with package-export state.
- Keep package download task-local to `flash`; do not create a new top-level route.
- Do not store package zip files in the per-artifact flash execution cache.
- Preserve task-oriented UI rules from `004-task-oriented-ui` and fixed bottom-action hierarchy from `007-tunnel-flash-prototype-fidelity`.
- Keep every stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines of planned production churn, excluding tests and fixtures where practical.
- Use TDD in every stage before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing unit tests first for DTO parsing, repository mapping, package endpoint construction, filename handling, and flash transport regression
- use fakes for HTTP fetchers and caches so package export and flash retrieval can be verified independently
- use Compose or UI-state tests for Flash-page availability, disabled states, and explanatory copy

Coverage target:

- >=80% coverage for all touched parser, repository, downloader, and Flash-page state logic
- prioritize deterministic unit tests over live endpoint dependency

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug
```

Manual validation expectations:

1. point the app at `http://transformer.jx.lrfz.com:8765`
2. verify a selectable project with `package.available == true` offers a package download action
3. verify a package-unavailable project, fixture, or debug state shows the unavailability reason and disables the action
4. verify `Start flash` still succeeds using the existing per-file artifact pipeline
5. record any remaining UI drift or storage-flow compromise under `docs/`

---

## Dependency Notes

- Phase 1 must land first because the Flash page cannot correctly present package exportability or flash readiness until the project contract is complete.
- Phase 2 depends on Phase 1 because the package download action needs package metadata and clear UI states before wiring the transport.
- Phase 3 depends on Phase 2 because transport regression proof is only meaningful once the package capability exists in production code.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan implements the user's two requirements separately: add zip download capability and keep flashing on the per-file endpoints
- the plan treats package download as an HTTP export feature, not a serial-session mode
- the plan explicitly closes the existing contract gap around `package.*` metadata and nullable firmware addresses
- the plan preserves the Flash route as the task-local home for both artifact review and export actions
- the plan requires regression proof that package download does not silently replace the flashing transport path
