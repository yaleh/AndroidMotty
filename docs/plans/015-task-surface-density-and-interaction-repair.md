# Plan: Task Surface Density And Interaction Repair

**Plan ID:** 015  
**Date:** 2026-04-23  
**Proposal:** `docs/proposals/proposal-task-surface-density-and-interaction-repair.md`

---

## Phase Overview

### Phase 1. Product Naming And CTA Truth Repair

Dependency: `004-task-oriented-ui`, `010-ui-shell-consistency-and-evidence-hygiene`

Goal:

- align user-facing product naming with `Motty` and make task primary actions reflect actual runtime state and readiness

Stages:

1. `P1-S1` Add failing unit and Compose tests for user-facing app naming, tunnel connected-state CTA text, flash readiness gating, and disconnect/cancel action ownership.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Update user-facing naming to `Motty` in Android string resources and any affected user-visible copy surfaces without touching repository/package naming.
   - Scope limit: <=120 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Refactor route-level CTA wiring in `AppShell.kt` so `monitor`, `tunnel`, and `flash` bottom actions derive text, enablement, and click behavior from runtime truth, including unresolved-permission flash gating.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- launcher and Android USB permission dialogs expose `Motty`
- `tunnel` connected state renders `Disconnect` instead of `Connect`
- `flash` does not present `Start flash` as ready while permission or equivalent prerequisites remain unresolved
- primary disconnect/cancel ownership is not split across contradictory bottom CTA and route-level state
- touched naming and CTA-state logic have >=80% automated coverage

### Phase 2. Compact Preflight Header And Direct Baud Editing

Dependency: Phase 1, `adr-compact-task-surfaces-and-state-driven-actions`

Goal:

- replace repeated device/permission/selection blocks with one compact preflight header and make baud directly editable on `monitor`, `tunnel`, and `flash`

Stages:

1. `P2-S1` Add failing Compose tests for one-device compact rendering, absence of repeated selection/permission blocks in healthy state, and inline baud editability plus read-only locking during active ownership.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Refactor shared task-page preflight UI in `TaskPages.kt` and `UsbMonitorScreen.kt` so normal one-device runtime uses one compact header with one device identity surface, one compact state row, and conditional multi-device expansion only when needed.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Implement direct task-local baud editing on `monitor`, `tunnel`, and `flash`, including initialization from existing defaults/project data and read-only locking while the owning task is active.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- healthy one-device runtime no longer shows stacked repeated device identity, permission, and `Selected` blocks
- `monitor`, `tunnel`, and `flash` each expose direct baud editing from the main task surface
- baud remains task-local and becomes read-only during active task ownership
- multi-device selection still remains available when more than one viable device is present
- touched shared UI and route-state logic have >=80% automated coverage

### Phase 3. Tunnel, Flash, And Shell Density Repair

Dependency: Phase 2, `012-flash-task-information-architecture-cleanup`

Goal:

- compress low-value context panels, add flash project refresh, redesign flash progress into a compact visual working surface, and keep bottom navigation labels single-line on phone layouts

Stages:

1. `P3-S1` Add failing UI tests for compact endpoint context, removal or minimization of redundant `Service endpoint` / `Tunnel status` framing, route-level flash project refresh affordance, compact visual flash-progress rendering, and single-line bottom-nav labels on phone width.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Refactor `tunnel` and `flash` context/status panels so endpoint and tunnel state are presented in lighter-weight rows or compact sections rather than tall explanatory cards.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Add route-level flash project refresh, replace the current sparse progress panel with a compact progress bar plus one-line phase/detail summary while preserving error visibility, and tighten bottom-nav label treatment so all route labels remain single-line on supported phone layouts.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- endpoint context is visible but materially lighter than the current full-card treatment
- `tunnel` no longer spends a major first-screen block on redundant status copy
- `flash` exposes a route-level project refresh control separate from USB refresh
- `flash` progress is compact, visual, and still preserves phase/detail/error clarity
- bottom navigation labels remain single-line on supported phone layouts
- touched flash/tunnel UI and refresh logic have >=80% automated coverage

### Phase 4. Real-Device Review And Closure

Dependency: Phase 3

Goal:

- prove on device that task-surface density, CTA truth, baud access, and flash-refresh behavior now match the proposal

Stages:

1. `P4-S1` Add or tighten the nearest stable automated checks for final copy, CTA state, baud visibility, and flash refresh entry points that were changed across earlier phases.
   - Scope limit: <=150 lines changed
   - Dependency: Phase 3
2. `P4-S2` Validate on emulator and physical device that `Motty` naming, compact headers, direct baud editing, tunnel disconnect CTA, flash project refresh, and compact flash progress all behave correctly.
   - Scope limit: <=100 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Perform final architect review against proposal and ADR, then close any remaining drift in copy, tests, or evidence references.
   - Scope limit: <=100 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- device evidence shows materially denser first-screen task surfaces than the current baseline
- all three task pages expose direct baud editing in the main surface
- tunnel disconnect is owned by the correct primary action
- flash project refresh works independently of USB refresh
- final review explicitly confirms proposal/plan/ADR alignment

---

## Cross-Phase Rules

- Keep device selection and baud state task-local; do not globalize them across routes.
- Do not remove multi-device support while optimizing for the one-device path.
- Do not hide high-frequency baud editing behind advanced sheets or settings.
- Keep runtime ownership authoritative; UI must derive CTA text and editability from runtime state rather than introduce a second ownership model.
- Keep flash project refresh scoped to project/package metadata; do not overload it with USB refresh semantics.
- Preserve explicit error and blocked-state messaging while compressing healthy-path layout.
- Keep each stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines of planned production churn, excluding tests and fixtures where practical.
- Use TDD in every stage before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing tests first for naming, CTA text, enablement, and readiness gating
- write failing Compose tests first for compact preflight rendering and direct baud controls
- write failing route/UI tests first for flash project refresh and compact progress behavior
- keep emulator and real-device validation mandatory before final closure

Coverage target:

- >=80% coverage for all touched route-state, task-page UI, and shared preflight logic

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.FlashTaskPageTest,com.example.androidmotty.app.TunnelTaskPageTest,com.example.androidmotty.usb.UsbMonitorScreenTest,com.example.androidmotty.app.TaskPageStateIsolationTest"
```

Manual validation expectations:

1. install the latest debug build on a physical device
2. verify the launcher name and USB permission dialog use `Motty`
3. verify `monitor`, `tunnel`, and `flash` each show direct baud editing on the main surface
4. verify healthy one-device runtime no longer shows repeated identity, permission, and `Selected` blocks
5. verify `tunnel` changes the bottom CTA to `Disconnect` while connected and disconnects correctly
6. verify `flash` project refresh updates project/package state without requiring route exit
7. verify `flash` progress shows a compact visual bar and one-line summary during execution
8. verify bottom-navigation labels stay single-line on the target phone width

---

## Dependency Notes

- Phase 1 lands first because naming and CTA truth are foundational and affect system UI, tests, and task-state semantics.
- Phase 2 depends on Phase 1 because compact header design must attach to correct task-state and CTA ownership rules.
- Phase 3 depends on Phase 2 because endpoint, refresh, and progress density decisions should be made after the shared preflight model is stable.
- Phase 4 depends on Phase 3 because final evidence is only meaningful once all intended interaction and layout changes are implemented.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan directly implements the user-confirmed requirement that baud is directly editable on all three task pages
- the plan closes the observed tunnel CTA contradiction instead of only documenting it
- the plan treats flash project refresh as a distinct data-domain concern from USB refresh
- the plan keeps multi-device support while optimizing the normal one-device phone workflow
- the plan uses real-device evidence as a mandatory closure gate rather than treating density work as code-only
