# Plan: Flash Task Information Architecture Cleanup

**Plan ID:** 012  
**Date:** 2026-04-23  
**Proposal:** `docs/proposals/proposal-flash-task-information-architecture-cleanup.md`

---

## Phase Overview

### Phase 1. Flash Selection State Correction

Dependency: `004-task-oriented-ui`, `007-tunnel-flash-prototype-fidelity`, `009-flash-package-download-and-firmware-contract`

Goal:

- make `flash` default to the first available project in normal runtime, keep reselection local to the route, and show a truthful no-project empty state when no projects are available

Stages:

1. `P1-S1` Add failing route and Compose tests for first-project auto-selection, no-project empty state, and preservation of an existing valid selection across project-list refresh.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Update `AppShell` flash route state initialization so normal runtime selects the first available project only when there is no current valid selection, while prototype review state keeps its existing deterministic behavior.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Refine `FlashProjectPanel` empty-state rendering so the selector and body no longer contradict each other when the project list is empty or still loading.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- runtime `flash` selects the first project automatically when projects exist
- a refreshed project list does not reset a still-valid manual selection
- `flash` renders a direct no-project message when the list is empty
- the contradictory `webesp` plus `No project selected` state no longer appears
- touched route-state and Flash UI logic have >=80% automated coverage

### Phase 2. Endpoint And Flash Information Hierarchy Cleanup

Dependency: Phase 1, `008-service-endpoint-default-and-history`, `010-ui-shell-consistency-and-evidence-hygiene`

Goal:

- remove redundant endpoint display, remove healthy-path readiness banners, and prioritize operator-relevant firmware review details over decorative status language

Stages:

1. `P2-S1` Add failing UI and preview-facing assertions for single-value endpoint display and the absence of `FLASH READY` / `PACKAGE READY` in healthy selected-project states.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Update shared endpoint presentation so `tunnel`, `flash`, and preview each show the configured endpoint exactly once without protocol-stripped duplication.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Rework selected-project rendering to remove healthy-path readiness banners, preserve explicit blocking or failure messages, and render each firmware artifact with logical label, file name, and flash address.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- `tunnel` and `flash` each show only one endpoint value
- preview reflects the same single-value endpoint rule
- healthy selected-project states show no `FLASH READY` or `PACKAGE READY` banners
- blocking and failure states still render clear error text
- artifact review includes label, file name, and flash address for each firmware item
- touched endpoint and Flash-page UI logic have >=80% automated coverage

### Phase 3. Progress Placement And Review Closure

Dependency: Phase 2

Goal:

- move progress into the main flash working zone, keep package export secondary, and close proposal-plan-evidence alignment

Stages:

1. `P3-S1` Add failing tests that assert progress remains visible in the main flash task flow without requiring secondary package content to be traversed first.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Reorder `FlashTaskPage` layout so progress appears higher in the working zone while package download remains a secondary action beneath execution-review content.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Update preview state fixtures and review documentation references so browser and Android evidence align with the new hierarchy and no stale copy assumptions remain.
   - Scope limit: <=100 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- progress appears above the fold or in the main working zone on the supported target layout
- package download remains available but no longer outranks firmware review or progress visibility
- preview and Android hierarchy match for endpoint, project, artifact, and progress presentation
- final review notes and test expectations no longer reference removed readiness banners

---

## Cross-Phase Rules

- Keep project selection local to `flash`; do not globalize it across routes.
- Do not change flashing transport endpoints or package-download transport behavior.
- Do not remove explicit failure or blocked-state messaging while removing healthy-path readiness banners.
- Keep endpoint editing as a settings concern; this plan only changes task-page presentation.
- Preserve prototype/debug review-state determinism where existing docs or tests rely on it.
- Keep every stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines of planned production churn, excluding tests and fixtures where practical.
- Use TDD in every stage before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing tests first for route-state initialization, Flash empty states, endpoint display, readiness-banner removal, firmware detail rendering, and progress placement
- extend `FlashTaskPageTest` and related route-level tests before touching production layout code
- update preview fixture assertions or snapshot-style checks only after Android-facing expectations are explicit

Coverage target:

- >=80% coverage for all touched `AppShell`, `TaskPages`, and preview-state logic
- prefer deterministic unit and Compose tests over live endpoint dependency

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.FlashTaskPageTest,com.example.androidmotty.app.TaskPageStateIsolationTest,com.example.androidmotty.app.TaskDestinationScaffoldTest"
```

Manual validation expectations:

1. point the app at `http://transformer.jx.lrfz.com:8765`
2. verify `flash` auto-selects `webesp` when it is the first and only project
3. verify `tunnel` and `flash` each show the endpoint exactly once
4. verify selected `flash` content shows artifact label, file name, and flash address for `Boot2`, `Partition`, and `Application`
5. verify healthy-path selected states do not show `FLASH READY` or `PACKAGE READY`
6. verify a blocked or unavailable state still surfaces explicit error messaging
7. verify progress is visible without scrolling past package-secondary content

---

## Dependency Notes

- Phase 1 must land first because every later layout decision depends on a truthful selected-project state.
- Phase 2 depends on Phase 1 because endpoint and artifact hierarchy only make sense after project selection stops contradicting itself.
- Phase 3 depends on Phase 2 because progress placement should be finalized only after the selected-project content hierarchy has been simplified.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan implements the user-confirmed defaults: first available project is auto-selected and healthy-path readiness banners are removed
- the plan preserves package download as a secondary capability rather than re-scoping transport or backend contract work from `009`
- the plan concretely closes the broader selector and endpoint concerns raised in `010`
- the plan requires explicit proof that real error and blocked states remain visible after healthy-path status noise is removed
