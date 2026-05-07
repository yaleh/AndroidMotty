---
id: TASK-7
title: Plan 015 — Task Surface Density and Interaction Repair
status: To Do
assignee: []
created_date: '2026-05-07 06:33'
updated_date: '2026-05-07 06:45'
labels:
  - plan-015
dependencies: []
documentation:
  - docs/plans/015-task-surface-density-and-interaction-repair.md
  - docs/proposals/proposal-task-surface-density-and-interaction-repair.md
ordinal: 7000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
# Proposal: Task Surface Density And Interaction Repair

**Status:** Reviewed Draft  
**Date:** 2026-04-23  
**Scope:** fix task-surface information density, runtime CTA state, app naming, baud access, and missing route-level refresh behaviors across `monitor`, `tunnel`, and `flash`

## Background

The Android client already has substantial task separation and flash/tunnel capability, but fresh real-device review shows that several first-order UI and interaction issues remain open even after recent task-shell work.

Relevant earlier documents:

- [adr-task-oriented-ui-and-interaction-design.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/adr/adr-task-oriented-ui-and-interaction-design.md)
- [proposal-ui-shell-consistency-and-evidence-hygiene.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-ui-shell-consistency-and-evidence-hygiene.md)
- [proposal-flash-task-information-architecture-cleanup.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-flash-task-information-architecture-cleanup.md)
- [proposal-flash-package-public-download-save.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-flash-package-public-download-save.md)

Fresh device evidence from 2026-04-23:

- [motty-monitor.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-monitor.png)
- [motty-tunnel.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel.png)
- [motty-tunnel-after-connect.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel-after-connect.png)
- [motty-tunnel-post-permission.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel-post-permission.png)
- [motty-monitor-fresh.xml](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-monitor-fresh.xml)
- [motty-tunnel-post-permission.xml](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel-post-permission.xml)

Relevant implementation points:

- [strings.xml](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/res/values/strings.xml)
- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt)
- [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt)
- [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt)
- [ProjectListScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectListScreen.kt)

## Goals

Primary goals:

1. rename the user-facing app from `Android Motty` to `Motty`
2. make `monitor`, `tunnel`, and `flash` substantially more compact on real devices
3. remove duplicated normal-state device, permission, and selection information
4. restore direct baud configurability on `monitor`, `tunnel`, and `flash`
5. make task primary actions reflect actual runtime state
6. add route-level `flash` project refresh
7. redesign `flash` progress into a compact, visual operating surface
8. prevent bottom navigation labels from wrapping or consuming disproportionate height on phone screens

Secondary goals:

1. reduce cognitive load in the first screenful of every task page
2. align system USB-permission dialogs with the product name users expect
3. make the one-device path feel intentional rather than like a degraded multi-device layout

Non-goals:

- redesigning the backend contract
- changing USB transport ownership semantics in `MonitorSessionRuntime`
- adding new top-level routes
- removing support for multiple USB devices
- replacing the current visual theme wholesale

## Problem Statement

### 1. User-Facing Product Naming Is Wrong

[strings.xml](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/res/values/strings.xml) still sets `app_name` to `Android Motty`.

This leaks into:

- launcher labeling
- Android permission prompts
- system dialogs such as USB permission requests

The evidence in [motty-tunnel-after-connect.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel-after-connect.png) confirms that Android currently asks for permission using the wrong product name.

### 2. Device Preflight UI Repeats The Same Facts

The current task preflight pattern renders:

- a top identity field
- a permission row
- a second device-selection card with device name
- a second row with VID/PID and permission
- a visible `Selected` label

This is visible in [motty-monitor.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-monitor.png) and [motty-tunnel.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel.png).

On phones, the common workflow is one USB-C OTG target. The UI is currently paying a constant space tax for a rare multi-device branch.

### 3. Tunnel Runtime State And Main CTA Contradict Each Other

After permission is granted and the bridge becomes active, the page shows:

- a connected runtime event: `Tunnel bridge active`
- a stop icon in the status panel
- a bottom primary button still labeled `CONNECT`

This is visible in [motty-tunnel-post-permission.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel-post-permission.png).

The code confirms the bug: [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) hardcodes the tunnel bottom CTA text to `Connect`.

### 4. Baud Is A High-Frequency Control But Not Directly Editable In Live UI

Current behavior is inconsistent:

- `monitor` connects at a hardcoded baud
- `tunnel` stores a route-local baud draft, but the live surface does not present a practical editable control
- `flash` shows baud as static text only

This creates a mismatch between runtime behavior and real operation. In this product, baud is not an obscure advanced setting. It is a high-frequency control and must be directly editable from the main surface of `monitor`, `tunnel`, and `flash`.

### 5. Endpoint And Status Panels Consume Too Much First-Screen Space

Current panels such as `Service endpoint` and `Tunnel status` consume full-card hierarchy with:

- explicit titles
- decorative icons
- explanatory text
- extra spacing

In practice, the operator mainly needs:

- current endpoint value
- whether tunnel is connected
- recent event or error

The rest is structural noise.

### 6. Flash Progress Is Sparse And Under-Visualized

Current `FlashProgressPanel` in [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt) renders:

- a `Progress` heading
- one line for phase
- one line for percent
- optional one line for detail

In the idle case it can occupy a large panel merely to show `waiting`.

This wastes space and still fails to provide a quick visual sense of progress.

### 7. Flash Cannot Refresh Project Metadata Independently

The current `flash` route `onRefresh` only refreshes USB devices. It does not reload project metadata.

That means the page lacks a route-level affordance for:

- reloading projects
- reloading package availability
- recovering from stale server-side project state without leaving and re-entering the route

### 8. Flash Primary Action Does Not Fully Respect Readiness

The current `flash` primary action can become enabled based on selected device and project state without making USB-permission readiness equally explicit in the action model.

This creates two risks:

- the action can look ready before the real preconditions are satisfied
- the task surface communicates weaker state truth than `monitor` and the desired `tunnel` behavior

If primary actions are meant to be runtime-authoritative, `flash` should not visually imply readiness while permission or equivalent session prerequisites still block execution.

### 9. Bottom Navigation Labels Are Not Stable On Phone Width

The current bottom navigation uses long all-caps labels, and `SETTINGS` wraps on the reviewed device.

This creates two issues:

- the navigation bar becomes taller and visually uneven
- shell density is harmed by a label that does not fit the intended mobile width

This is a concrete phone-layout defect, not only a typography preference.

## Proposed Design

### 1. Rename The Product To `Motty`

- change `app_name` to `Motty`
- ensure launcher and Android permission prompts use that value
- do not leave mixed `Android Motty` copy in user-facing surfaces

### 2. Replace Repetitive Device Cards With One Compact Preflight Header

Adopt one shared compact preflight pattern across `monitor`, `tunnel`, and `flash`:

- one primary row for device identity and baud
- one compact state row for readiness, permission need, connection, or failure
- multi-device selection appears only when there is more than one viable choice or a selection conflict

Normal one-device runtime should not stack a second large device card under the preflight header.

### 3. Make Task CTAs State-Driven

Primary bottom actions must reflect runtime truth:

- `monitor`: `Connect` or `Disconnect`
- `tunnel`: `Connect` or `Disconnect`
- `flash`: `Start flash` or `Cancel flash`

The panel-level stop icon in `tunnel` should be removed or demoted once the bottom CTA owns disconnect behavior.

State-driven truth also applies to enablement:

- `flash` should not present `Start flash` as ready while USB permission or equivalent execution prerequisites are still unresolved
- readiness must derive from the same preflight truth shown in the compact header

### 4. Restore Direct Baud Editing On All Three Task Pages

Baud must be directly editable from the main task surface of:

- `monitor`
- `tunnel`
- `flash`

Rules:

- the baud control is visible without opening an advanced sheet
- the baud control remains task-local
- the control becomes read-only while the current task owns an active session
- `flash` may still initialize baud from the selected project or local package, but the operator must be able to override it directly from the page

### 5. Compress Endpoint Context

- replace full endpoint cards with a lighter inline context strip or compact row
- show the endpoint once
- keep endpoint editing reachable, but subordinate

This keeps environment context visible without spending an entire major card on it.

### 6. Redesign Flash Progress As A Compact Visual Surface

Recommended `flash` progress pattern:

- one linear progress bar
- one compact line such as `Write 62% �� 0x2300`
- error state replaces the healthy summary line when needed

Idle state should be quiet and low-height rather than a large `waiting` panel.

### 7. Add Flash Project Refresh

Expose a `flash`-local refresh control that reloads project metadata and package readiness independently of USB refresh.

Recommended placement:

- the project/source header row
- or the same compact project/source strip that owns the selector

### 8. Keep One-Device Path Quiet, Preserve Multi-Device Escape Hatch

The app should still support multiple discovered USB devices, but:

- default first-screen density should target the one-device path
- expanded selector UI appears only when needed
- repeated `Selected` labels and repeated permission text should not persist in the healthy path

### 9. Keep Bottom Navigation Labels Single-Line On Phone Layouts

- use labels that fit the intended phone width without wrapping
- preserve clear route identity for `monitor`, `tunnel`, `flash`, and `settings`
- do not let one longer label distort navigation height or spacing

## Tradeoffs

### Option A: Keep Current Explicit Device Card For Every Case

Pros:

- easy to understand in a multi-device lab
- minimal code movement

Cons:

- wastes space on phones
- repeats the same information twice
- keeps the common case noisy

Recommended decision: reject.

### Option B: Keep Baud Directly Editable In The Main Task Surface

Pros:

- preserves operational flexibility
- matches real high-frequency use
- keeps serial setup visible at the point of action

Cons:

- makes first-screen layout slightly tighter

Recommended decision: accept.

### Option C: Keep Panel Stop Icon And Add Correct Bottom Disconnect CTA

Pros:

- minimal behavioral change

Cons:

- creates two competing disconnect surfaces
- weakens action hierarchy

Recommended decision: reject.

## Risks

1. a compacted preflight header could hide important error states if not modeled carefully
2. direct baud controls could crowd the preflight header if layout is not kept compact
3. changing CTA state logic could regress existing tests or route assumptions
4. adding project refresh could accidentally reinitialize selected project or local package state
5. compressing `flash` progress could make detailed phase information harder to inspect if detail is not preserved somewhere
6. tightening `flash` readiness could reveal hidden permission-state assumptions in current route wiring
7. shortening navigation labels could reduce clarity if replacements are too abbreviated

## Mitigations

- use explicit state chips or one-line status text for warnings and errors
- keep baud editing inline but compact, with strong numeric readability and stable width
- add TDD coverage for CTA text and enabled-state transitions
- keep project refresh scoped to project metadata; preserve valid current selection across reload
- retain phase detail in the compact summary line or expandable detail area
- add explicit tests for `flash` permission-pending versus `Start flash` enabled-state behavior
- validate bottom-nav labels on phone-width screenshots or semantics assertions so labels stay single-line

## Acceptance Direction

This proposal should be considered successful only when all of the following are true:

- Android system UI exposes the product name as `Motty`
- one-device runtime no longer shows repeated identity, permission, and selection blocks
- `tunnel` connected state does not leave the bottom CTA labeled `CONNECT`
- `flash` does not present `Start flash` as ready while permission or equivalent execution prerequisites remain unresolved
- baud is directly user-editable on `monitor`, `tunnel`, and `flash`
- `flash` exposes a route-level project refresh action
- bottom navigation labels remain single-line on supported phone layouts
- `flash` progress is compact and visual rather than a sparse multi-line status card
- first-screen task density on phone hardware is materially improved without removing multi-device support
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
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
<!-- SECTION:PLAN:END -->
