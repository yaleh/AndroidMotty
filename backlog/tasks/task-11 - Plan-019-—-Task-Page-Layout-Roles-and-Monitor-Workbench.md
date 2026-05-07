---
id: TASK-11
title: Plan 019 — Task Page Layout Roles and Monitor Workbench
status: To Do
assignee: []
created_date: '2026-05-07 06:33'
updated_date: '2026-05-07 06:45'
labels:
  - plan-019
dependencies: []
documentation:
  - docs/plans/019-task-page-layout-roles-and-monitor-workbench.md
  - docs/proposals/proposal-task-page-layout-roles-and-monitor-workbench.md
ordinal: 11000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
# Proposal: Task Page Layout Roles And Monitor Workbench

**Status:** Reviewed Draft  
**Date:** 2026-04-26  
**Scope:** define distinct layout roles for `monitor`, `tunnel`, and `flash` while preserving one shared device-selection card, with `monitor` upgraded to a bounded workbench surface and `tunnel` / `flash` kept in task-flow layouts appropriate to their content  
**Repository Context:** shared task-shell layout primitives currently live in [TaskChrome.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskChrome.kt), [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt), and [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt). The current `Monitor` route content and terminal composition live in [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt). Preview evidence for the reproduced layout defect lives in [preview/mobile/app.js](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/app.js) and [preview/mobile/styles.css](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/styles.css).

---

## Background

Recent prototype review found a real layout defect in the repository-owned mobile preview under [preview/mobile/app.js](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/app.js) and [preview/mobile/styles.css](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/styles.css):

- the `Monitor` page places the input/footer row too high inside the middle card
- a large dead gap appears between the monitor footer and the fixed `CONNECT` action
- the page currently reserves bottom space through coarse page padding rather than through an explicit bounded middle work area

The same review also confirmed that this is not just a one-page spacing bug. The task pages have different content responsibilities:

- `monitor` is a terminal-style operational surface with long-lived live output
- `tunnel` is a compact supervision surface with small status payloads
- `flash` is a task flow with potentially long project, artifact, and progress content

Existing documentation already points in this direction:

- [docs/plans/016-task-page-ui-interaction-fixes.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/016-task-page-ui-interaction-fixes.md) explicitly scopes scroll-boundary repair to `monitor` and warns against removing page scrolling from `flash`
- [docs/adr/adr-task-oriented-ui-and-interaction-design.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/adr/adr-task-oriented-ui-and-interaction-design.md) emphasizes compact, tool-like layout, stable preflight structure, and large working areas
- [docs/adr/adr-compact-task-surfaces-and-state-driven-actions.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/adr/adr-compact-task-surfaces-and-state-driven-actions.md) emphasizes sparse normal-state UI and runtime-truth-driven actions
- [docs/proposals/proposal-usb-multi-acm-port-selection.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-usb-multi-acm-port-selection.md) requires the same device-selection semantics across `monitor`, `tunnel`, and `flash`

The new shared device-selection card prototype direction now converged on:

- one compact top card reused across all three tabs
- device details shown only inside the dropdown, not persistently in the page body
- one unified state row for warnings, lock state, and no-device state

That device-card work clarified the next architectural boundary: the shared device card should stay uniform, but the page skeleton below it should not be forced into one universal layout.

## Goals

Primary goals:

1. keep one unified device-selection card across `monitor`, `tunnel`, and `flash`
2. make `monitor` a bounded workbench surface that fills the middle of the screen
3. ensure only monitor output scrolls on `monitor`, while the page itself remains stable
4. preserve `tunnel` as a compact flow surface rather than a fake terminal
5. preserve `flash` as a scrollable task surface that can safely display long artifact and progress content
6. eliminate geometry gaps caused by fixed bottom actions competing with page-flow content

Secondary goals:

1. reduce future layout regressions by making each route's skeleton explicit
2. keep prototype and Android implementation aligned on scroll-boundary ownership
3. prepare for monitor auto-scroll behavior that respects user scroll intent

Non-goals:

- changing the visual structure of the unified top device-selection card beyond what is already agreed
- changing the fixed `CONNECT`, `DISCONNECT`, `START FLASH`, or bottom navigation treatment in this design step
- changing runtime ownership semantics in [MonitorSessionRuntime.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt)
- forcing `tunnel` or `flash` into the same bounded workbench geometry as `monitor`

## Proposed Design

### 1. Split Shared Device Card From Route Skeleton

The top device-selection card should remain shared across:

- `monitor`
- `tunnel`
- `flash`

Shared structure:

1. device dropdown
2. baud dropdown
3. unified state row
4. refresh action
5. optional expanded device list with details inside the dropdown layer only

The shared card defines preflight identity and status. It does not define how the rest of the page consumes remaining height.

### 2. Give `Monitor` A Dedicated Workbench Layout

`monitor` should use a bounded layout role:

1. top shared device card
2. middle monitor terminal card that consumes all remaining available page height
3. fixed bottom action and bottom navigation outside that bounded work area

The monitor terminal card should itself be split into:

- scrollable output region
- fixed footer row for input and controls

Required behavior:

- the page body for `monitor` does not scroll in normal operation
- the terminal output region owns overflow scrolling
- the terminal footer remains pinned to the bottom of the terminal card
- the terminal card grows to fill the space between the top card and the fixed bottom action region

This is the only route that should behave like a workbench.

### 3. Keep `Tunnel` In Compact Flow Layout

`tunnel` should remain a compact task-flow page:

1. top shared device card
2. endpoint context card
3. tunnel status card
4. fixed primary action

Required behavior:

- no fake full-height workbench area
- no route-level bounded terminal geometry
- page-level scrolling remains allowed if needed, but the normal case should remain close to one-screen

This keeps `tunnel` dense without inventing an empty middle workbench surface.

### 4. Keep `Flash` In Scrollable Task Layout

`flash` should remain a scrollable task-flow page:

1. top shared device card
2. endpoint context card
3. flash project / artifact / progress surface
4. fixed primary action

Required behavior:

- artifact and project content may grow vertically in page flow
- page-level scrolling remains valid and necessary
- bottom safety spacing must prevent the fixed primary action from obscuring the last visible artifact or result content

This preserves the current design principle recorded in [016-task-page-ui-interaction-fixes.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/016-task-page-ui-interaction-fixes.md): `flash` must not lose page scrolling just because `monitor` needs bounded scrolling.

### 5. Define Monitor Auto-Scroll Ownership Explicitly

Because `monitor` output will be the only scrollable region on that route, the scroll policy should be explicit:

- when new output arrives and the user is already at the bottom, auto-scroll to keep the newest line visible
- when the user has manually scrolled upward, do not force-scroll to the bottom
- bottom detection should use a small threshold rather than exact pixel equality

This rule belongs to the route contract, not as an incidental implementation detail.

### 6. Replace Coarse Bottom Padding With Explicit Safe Geometry

The preview currently relies on large bottom padding on whole-page containers to avoid overlap with fixed bottom actions. That is acceptable for `tunnel` and `flash` only as a safety reservation, but it is not sufficient for `monitor`.

Required direction:

- `monitor` must compute or reserve its middle working height explicitly
- `tunnel` and `flash` may still use safe bottom spacing in page flow
- fixed CTA overlap prevention must be treated as page geometry, not as accidental extra whitespace

## Tradeoffs

### Option A: Force One Identical Skeleton Across All Three Routes

Pros:

- maximum implementation reuse
- simplest mental model for shared layout code

Cons:

- `monitor` cannot get a true bounded workbench without harming `flash`
- `flash` either loses necessary page scrolling or inherits large empty workbench space
- `tunnel` becomes visually overbuilt for its small content volume

Conclusion: reject.

### Option B: Share The Device Card, Split The Route Skeletons

Pros:

- preserves shared preflight semantics
- gives `monitor` the workbench behavior it actually needs
- preserves `flash` long-content scrolling
- keeps `tunnel` compact

Cons:

- adds some route-specific layout branching
- requires more explicit testing for scroll ownership and geometry

Conclusion: recommended.

### Option C: Fix `Monitor` With More Padding Tweaks Only

Pros:

- lowest short-term code churn

Cons:

- does not define route responsibilities clearly
- will likely regress again when terminal content, footer size, or bottom action geometry changes
- leaves the underlying skeleton mismatch unresolved

Conclusion: reject.

## Risks

### 1. Shared Layout Primitives Could Re-Absorb Route Differences

If generic task wrappers keep expanding, route-specific layout roles may get flattened again.

Mitigation:

- treat the unified device card as shared
- treat route skeleton below that card as route-owned

### 2. Monitor Auto-Scroll Could Fight User Intent

If new output always forces the console to the bottom, users cannot inspect history safely.

Mitigation:

- only auto-scroll when the console was already near the bottom before new output arrived

### 3. Flash Could Accidentally Lose Page Scrolling

If the `monitor` fix gets generalized carelessly, flash artifact visibility will regress.

Mitigation:

- keep `flash` explicitly documented as a scrollable task-flow route
- test long-content scenarios directly

### 4. Tunnel Could Gain Empty Workbench Space

If tunnel adopts the monitor skeleton just for consistency, the page will look sparse and inefficient.

Mitigation:

- define `tunnel` as compact flow rather than workbench

### 5. Preview And Android Could Diverge On Scroll Ownership

If the prototype is updated without matching Android route skeleton changes, review evidence becomes unreliable again.

Mitigation:

- treat preview and Android as paired deliverables for each phase
- require route-specific validation evidence

## Architect Review Result

This proposal is accepted with the following constraints:

1. the unified device-selection card remains shared across `monitor`, `tunnel`, and `flash`
2. route skeletons below that card are allowed to diverge and must diverge where content ownership differs
3. `monitor` must own a bounded workbench layout with output-only scrolling
4. `tunnel` must remain a compact flow route, not a pseudo-terminal
5. `flash` must remain a scrollable task route for long artifact and progress content
6. fixed bottom actions may not dictate layout through accidental whitespace alone
7. monitor auto-scroll behavior must be explicit and user-safe rather than incidental

The important design correction is separating "shared preflight card" from "shared page skeleton". The first should be unified. The second should not.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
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
<!-- SECTION:PLAN:END -->
