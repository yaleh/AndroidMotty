# Plan: Task-Oriented UI Redesign for Android MOTTY

**Plan ID:** 004  
**Date:** 2026-04-18  
**Proposal:** `docs/proposals/proposal-task-oriented-ui.md`

---

## Phase Overview

### Phase 1. Top-Level Task Navigation And Default Route

Dependency: existing `AppShell`, `AppDestination`, and service-config flow

Goal:

- replace the current `config -> projects -> monitor` shell with `config -> monitor|tunnel|flash`, defaulting to `monitor` when configuration is valid

Stages:

1. `P1-S1` Add failing unit tests for route/default selection and config-required fallback behavior.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Introduce the new top-level route model in `AppDestination` / `AppShell`, removing `projects` as the generic landing route.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Add task navigation UI shell and demote service URL editing to settings-oriented entry semantics.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- valid configuration launches directly into `monitor`
- missing persisted configuration launches into `monitor` through the later default-endpoint fallback semantics from Plan 008
- `config` remains the settings/edit route rather than a mandatory first-run gate
- top-level UI exposes `monitor`, `tunnel`, and `flash` as peer task destinations
- no dedicated `home` / `workbench` route is introduced
- touched route-selection logic has >=80% unit coverage

### Phase 2. Task-Local Device UI And Navigation Locking

Dependency: Phase 1

Goal:

- reuse device discovery/permission UI across task pages without introducing cross-page device scope, and block task switching while a serial owner is active

Stages:

1. `P2-S1` Add failing tests for task-local device-selection state and navigation locking when `SessionOwner != None`.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Extract reusable device/status components and embed them inside each task page, keeping selected-device state local to each page.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Implement top-level task-switch blocking and explanatory locked-state UI driven by runtime owner state.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- the top-level shell does not render a global device/session strip above all task pages
- device discovery/permission UI is reused as a component, but selected-device state remains task-local
- while `SessionOwner` is `Monitor`, `Tunnel`, or `Flash`, other task routes are disabled or blocked
- explicit close/disconnect/cancel is required before switching tasks
- touched owner/navigation-lock logic has >=80% coverage

### Phase 3. Monitor And Tunnel Task Pages

Dependency: Phase 2

Goal:

- split monitor and tunnel into compact, task-specific pages with icon-forward controls and no cross-task primary actions

Stages:

1. `P3-S1` Add failing UI tests for compact monitor/tunnel action rows, task-local status blocks, and absence of cross-task primary controls.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Refactor the current monitor experience into a dedicated `monitor` page with task-local device UI, compact status display, and icon-first operational controls.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Create a dedicated `tunnel` page with endpoint summary, reconnect/error state, and compact tunnel-specific controls.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- `monitor` page contains monitor-only controls and log/input workspace
- `tunnel` page contains tunnel-only controls and bridge status
- `monitor` page does not expose tunnel or flash primary actions
- `tunnel` page does not expose monitor shell input or flash primary actions
- repeated operational actions prefer icon-first presentation where meaning remains clear
- touched composables and presenter/state behavior have >=80% coverage for changed code

### Phase 4. Flash Task Page And Project Re-scoping

Dependency: Phase 2

Goal:

- move project/artifact selection under `flash` and present flashing as a guided task page rather than a subsection of the old monitor screen

Stages:

1. `P4-S1` Add failing UI and state tests for flash task composition: project selection, task-local device selection, progress-first layout, and blocked task switching while flashing.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P4-S2` Re-scope existing project-list behavior into the `flash` task flow and remove `projects` as a generic app landing page.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Implement compact flash task layout with guided selection, progress, cancel flow, and result/error presentation.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- project/artifact selection lives inside `flash`, not as app home
- flash progress, cancel, and result/error remain inside the flash task context
- flash task obeys the same owner-based task-switch lock as monitor/tunnel
- top-level app no longer depends on `projects` as the generic post-config route
- changed flash/task code has >=80% coverage

### Phase 5. Prototype Alignment, Polish, And Real-Device Validation

Dependency: Phases 3-4

Goal:

- close the gap between proposal prototypes and implemented screens, then validate the compact task-oriented shell on a real Android device

Stages:

1. `P5-S1` Add failing UI assertions for the proposal-backed layout constraints: no global device strip, compact action rows, blocked task switching during active ownership.
   - Scope limit: <=200 lines changed
   - Dependency: Phases 3-4
2. `P5-S2` Resolve remaining layout/prototype mismatches and tighten copy/icon usage where implementation drift remains.
   - Scope limit: <=200 lines changed
   - Dependency: `P5-S1`
3. `P5-S3` Perform real-device validation and document evidence that monitor/tunnel/flash task separation and task-switch locking behave as designed.
   - Scope limit: <=200 lines changed
   - Dependency: `P5-S2`

Acceptance criteria:

- implemented screens materially match the proposal and ASCII prototypes
- no page presents itself as a generic mixed-operation console
- real-device validation confirms:
  - default launch into `monitor`
  - blocked task switching while serial ownership is active
  - task-local controls remain scoped to the active task page
- validation notes are captured under `docs/` or `.codex-artifacts/`

---

## Cross-Phase Rules

- Keep `MonitorSessionRuntime` as the only authority over serial ownership, transport state transitions, and connect/disconnect behavior.
- Do not introduce a global selected-device scope shared across `monitor`, `tunnel`, and `flash`.
- Do not reintroduce a generic `home` / `workbench` route unless the proposal is amended.
- Do not keep monitor, tunnel, and flash primary controls visible together on one task page.
- Keep task-switch locking driven by runtime owner truth rather than by duplicated UI-only state.
- Prefer compact action rows and dense status presentation over vertically stacked full-width controls when the action semantics allow it.
- Use icon-first actions for repeated operational controls where clarity remains acceptable.
- Keep every stage independently reviewable and small enough to revert without destabilizing unrelated runtime behavior.

---

## TDD And Coverage Strategy

TDD expectation:

- write failing tests before changing route selection, task-shell behavior, owner-based task locking, and task-page composition
- prefer unit tests for route/default logic and owner-driven gating logic
- use Compose/instrumentation tests for page-specific control visibility, task locking, and compact layout assertions
- use UI Automator only where top-level task switching or OEM/device behavior must be validated on a real device

Coverage target:

- >=80% coverage for touched routing, gating, and task-state code in each phase
- prioritize deterministic unit and UI coverage over brittle end-to-end tap scripts

Preferred validation commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon :app:testDebugUnitTest
.\gradlew.bat --no-daemon :app:assembleDebug
.\gradlew.bat --no-daemon :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest
```

Real-device validation expectations:

- verify the app defaults to `monitor` when configuration is valid
- verify other top-level tasks are blocked while any serial session owns the port
- verify task pages do not expose unrelated primary actions
- capture `uiautomator dump`, screenshots, and/or short validation notes for final phase closure

---

## Dependency Notes

- Phase 1 must land first because all later task pages depend on the new top-level shell and route model.
- Phase 2 depends on Phase 1 because task-local device components and task-switch locking require the new peer-task structure.
- Phases 3 and 4 both depend on Phase 2 because monitor/tunnel/flash pages should consume the same owner-lock and task-local device rules.
- Phase 5 depends on Phases 3-4 because prototype alignment and real-device validation are only meaningful after the new task pages exist.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan preserves the proposal decision to avoid a separate `home` / `workbench` route
- the plan turns device UI reuse into component reuse, not cross-page state sharing
- the plan makes runtime-owned task-switch locking a first-class implementation concern
- the plan re-scopes project selection into `flash` rather than treating it as app home
- the plan includes explicit prototype-alignment work so the ASCII layouts remain design constraints rather than decorative artifacts
