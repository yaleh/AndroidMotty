# Plan: Flash Package Public Download Save

**Plan ID:** 014  
**Date:** 2026-04-23  
**Proposal:** `docs/proposals/proposal-flash-package-public-download-save.md`

---

## Phase Overview

### Phase 1. Save Contract Refactor

Dependency: `009-flash-package-download-and-firmware-contract`, `013-local-package-flash`

Goal:

- split package HTTP fetch from local persistence so app-private file-root assumptions can be removed safely

Stages:

1. `P1-S1` Add failing unit tests for package-byte fetch, filename preservation, and removal of app-private filesystem save assumptions.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Refactor package-download production code so HTTP fetch and destination write are separate responsibilities.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Update route-level package download state modeling so save cancellation, save failure, and save success are distinct.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- package download no longer depends on `FileProjectPackageStore`
- filename selection still honors `package.filename` when present
- route state can distinguish cancelled save from failed save
- touched downloader and route-state logic have >=80% automated coverage

### Phase 2. SAF CreateDocument Integration

Dependency: Phase 1

Goal:

- save downloaded packages through user-chosen public document destinations

Stages:

1. `P2-S1` Add failing route/UI-state tests for `CreateDocument` launch, cancellation preservation, success messaging, and save failure propagation.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Implement route-owned `ActivityResultContracts.CreateDocument("application/zip")` flow in `AppShell.kt` and a `ContentResolver`-backed document writer.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Remove silent fallback to app-private package storage and update FLASH success/error copy to describe the actual saved document.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- tapping `Download package` launches `CreateDocument`
- confirmed save writes to the returned `Uri`
- cancelling the save dialog preserves selection and does not report false success
- no app-private package-directory fallback remains in the production path
- touched save-flow logic has >=80% automated coverage

### Phase 3. Round-Trip Validation And Closure

Dependency: Phase 2

Goal:

- prove that remote download now produces a package that can be found again by local import flows

Stages:

1. `P3-S1` Add failing integration or instrumented checks for download-success UI state and round-trip discoverability assumptions where executable.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Validate on emulator and real device that a package saved via SAF can be located again through the document picker and imported as a local package.
   - Scope limit: <=100 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Perform final architect review against proposal and plan, then close any drift in docs, copy, or assertions.
   - Scope limit: <=100 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- exported packages are visible in user-facing document providers on supported devices
- the local package picker can select the exported package again
- package export remains separate from flash execution runtime
- final review explicitly confirms that the original invisible-download bug is closed

---

## Cross-Phase Rules

- Do not route package download through `MonitorSessionRuntime`.
- Do not overload `FlashProgress` with document-save lifecycle state.
- Do not silently fall back to app-private storage once SAF save is introduced.
- Keep local package import on `OpenDocument`; this plan only fixes export visibility and save semantics.
- Keep each stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines of planned production churn, excluding tests and fixtures where practical.
- Use TDD in every stage before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing unit tests first for downloader refactor and filename handling
- write failing route or instrumentation tests first for `CreateDocument` launch, cancellation, and success/error UI state
- prefer deterministic abstractions around document writing so save logic is testable without live picker UI where possible

Coverage target:

- >=80% coverage for all touched downloader, document-writer, and FLASH route-state logic

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.FlashTaskPageTest,com.example.androidmotty.app.AppShellLocalPackageImportTest"
```

Manual validation expectations:

1. point the app at `http://transformer.jx.lrfz.com:8765`
2. tap `Download package` for `webesp`
3. confirm the app opens a save destination picker instead of silently writing into app-private storage
4. save into a user-visible location such as `Downloads`
5. verify FLASH reports a truthful saved-document success state
6. open `Local package...`
7. verify the same saved package is visible and selectable again

---

## Dependency Notes

- Phase 1 must land first because SAF wiring should not be added on top of a downloader that still assumes filesystem-root ownership.
- Phase 2 depends on Phase 1 because route-owned save lifecycle needs the refactored fetch-versus-write boundary.
- Phase 3 depends on Phase 2 because round-trip validation is only meaningful after real public-document saving exists.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan directly targets the user-visible bug instead of only changing copy
- the plan preserves the earlier export-versus-execution boundary from `009`
- the plan uses SAF `CreateDocument` as the authoritative save path rather than a fragile shared-filesystem shortcut
- the plan requires proof that export and import now meet on the same document-provider surface
