# Plan: Task Page Layout Roles And Monitor Workbench

**Plan ID:** 019  
**Date:** 2026-04-26  
**Proposal:** `docs/proposals/proposal-task-page-layout-roles-and-monitor-workbench.md`

---

## Phase Overview

### Phase 1. Preview Skeleton Split And Shared Device-Card Contract

Dependency: `016-task-page-ui-interaction-fixes`, `018-usb-multi-acm-port-selection`

Goal:

- keep one unified top device-selection card across all task routes while explicitly separating route-specific body skeletons in the mobile preview

Stages:

1. `P1-S1` Add failing preview-facing assertions or review fixtures that distinguish shared device-card structure from route-owned body layout for `monitor`, `tunnel`, and `flash`.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Refactor preview layout primitives so the device card remains shared but `monitor`, `tunnel`, and `flash` can render different page-body skeletons below it without duplicating top-card behavior.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Validate mobile-browser behavior for the unified device card, including default-first-device selection, empty selection when no devices exist, and dropdown-only device-detail rendering.
   - Scope limit: <=160 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- `monitor`, `tunnel`, and `flash` all render the same top device-selection card contract
- device details are shown inside the dropdown interaction layer only, not persistently in the page body
- the first available device is selected by default and no phantom value appears when no devices are available
- preview route bodies below the device card are no longer forced into one universal skeleton
- touched preview layout logic has >=80% automated coverage or equivalent deterministic review-fixture coverage where UI automation is not practical

### Phase 2. Android Route Skeleton Split

Dependency: Phase 1

Goal:

- mirror the accepted preview layout contract in Android by keeping the shared preflight card but letting route bodies own their height and scroll model

Stages:

1. `P2-S1` Add failing Compose or instrumentation tests that prove `monitor` uses a bounded body layout while `tunnel` and `flash` preserve their route-specific flow behavior.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Refactor shared Android task-shell wrappers so route-owned skeletons can diverge below the device-selection card without reintroducing duplicate selection UI.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Update `UsbMonitorScreen.kt`, `TaskPages.kt`, and any related shell specs so `monitor` becomes a bounded workbench, `tunnel` remains compact, and `flash` remains page-scrollable.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- Android task pages keep one shared device-selection card contract across all three routes
- `monitor` consumes remaining middle height with a bounded workbench body
- `tunnel` does not inherit fake full-height terminal geometry
- `flash` preserves page-level scrolling for long artifact and progress content
- touched task-shell and route-layout logic has >=80% automated coverage

### Phase 3. Monitor Scroll Ownership And Footer Stability

Dependency: Phase 2

Goal:

- make the `Monitor` terminal output the sole scroll owner on that route and define safe auto-scroll behavior that respects manual history inspection

Stages:

1. `P3-S1` Add failing tests for output-only scrolling, fixed monitor footer placement, and "auto-scroll only when already near bottom" behavior.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Implement bounded monitor body geometry so only terminal output scrolls and the input/footer row remains pinned above the fixed route action.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Implement and verify threshold-based bottom detection so new output follows the tail only when the user has not intentionally scrolled upward.
   - Scope limit: <=180 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- the `Monitor` page body does not scroll in normal operation
- only terminal output owns overflow scrolling on `monitor`
- the monitor footer remains visually pinned to the bottom of the terminal card
- new output auto-scrolls only when the user was already near the bottom
- touched monitor layout and scroll-state logic has >=80% automated coverage

### Phase 4. Cross-Route Validation And Architect Closure

Dependency: Phase 3

Goal:

- close the work by validating preview and Android together against the accepted proposal, with explicit proof that route-specific layout roles remain intact

Stages:

1. `P4-S1` Run browser mobile-mode validation against the preview for `monitor`, `tunnel`, and `flash`, confirming unified top-card behavior and correct per-route body geometry.
   - Scope limit: <=120 lines changed
   - Dependency: Phase 3
2. `P4-S2` Run emulator validation and physical-device validation when available, confirming monitor workbench height, tunnel compactness, and flash long-content scrolling.
   - Scope limit: <=120 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Perform architect-style proposal/plan closure review, recording any residual drift explicitly before sign-off.
   - Scope limit: <=120 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- preview and Android both match the accepted route-role split
- the shared device-selection card remains visually and behaviorally unified across all three tabs
- `monitor` shows bounded middle-workbench behavior with output-only scrolling on emulator and on a physical device when available
- `tunnel` remains compact and `flash` remains scrollable under long-content scenarios
- closure notes explicitly call out any residual drift rather than hiding it

---

## Cross-Phase Rules

- Keep the shared top device-selection card uniform across `monitor`, `tunnel`, and `flash`.
- Do not treat a shared preflight card as justification for a shared route skeleton.
- Do not solve `monitor` spacing by adding more coarse page padding.
- Do not remove page scrolling from `flash`.
- Do not turn `tunnel` into a pseudo-terminal or full-height empty workbench.
- Keep route-level fixed actions unchanged unless a later approved proposal explicitly redefines them.
- Keep each stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines of planned production churn, excluding tests and fixtures where practical.
- Use TDD in every stage before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing preview assertions or deterministic review fixtures first for shared-card versus route-skeleton boundaries
- write failing Android UI tests first for bounded `monitor` geometry and preserved `tunnel` / `flash` behavior
- write failing monitor scroll tests first for output-only overflow ownership and user-safe auto-scroll behavior
- keep browser, emulator, and physical-device validation mandatory before closure

Coverage target:

- >=80% coverage for all touched preview layout logic, Android task-shell layout logic, and monitor scroll-state behavior

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.usb.UsbMonitorScreenTest,com.example.androidmotty.app.TunnelTaskPageTest,com.example.androidmotty.app.FlashTaskPageTest"
```

Manual validation expectations:

1. open the preview in browser mobile mode and verify the shared device card remains identical across `monitor`, `tunnel`, and `flash`
2. verify the device dropdown renders details inside the expanded list only, with the first available device selected by default and an empty value when no device is available
3. verify `Monitor` fills the middle of the viewport with a bounded terminal card and only terminal output scrolls
4. verify `Monitor` does not auto-jump when the user has scrolled upward to inspect older output, but resumes tail-following when returned near the bottom
5. verify `Tunnel` remains close to one-screen and does not show an empty workbench gap
6. verify `Flash` still scrolls correctly with long project, artifact, and progress content without the fixed action obscuring the tail content
7. repeat the same route-role checks on emulator and on a physical device when available

---

## Dependency Notes

- Phase 1 lands first because the preview must be the reviewed source of truth before Android route-shell changes are considered complete.
- Phase 2 depends on Phase 1 because Android should mirror the accepted preview split between shared device card and route-owned body skeleton.
- Phase 3 depends on Phase 2 because scroll ownership and auto-scroll behavior are only meaningful after `monitor` has the correct bounded geometry.
- Phase 4 depends on Phase 3 because architect closure requires the full route-role contract to be implemented and observable on real surfaces.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan preserves the user-approved boundary of one shared device-selection card with route-specific bodies below it
- the plan keeps `016-task-page-ui-interaction-fixes` as prior context rather than overwriting it
- the plan explicitly protects `flash` page scrolling from accidental regression while repairing `monitor`
- the plan treats monitor auto-scroll as an explicit route contract instead of incidental behavior
- the plan requires browser, emulator, and physical-device evidence so preview and Android cannot drift silently
