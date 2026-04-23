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
- one compact line such as `Write 62% · 0x2300`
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

## Mitigations

- use explicit state chips or one-line status text for warnings and errors
- keep baud editing inline but compact, with strong numeric readability and stable width
- add TDD coverage for CTA text and enabled-state transitions
- keep project refresh scoped to project metadata; preserve valid current selection across reload
- retain phase detail in the compact summary line or expandable detail area

## Acceptance Direction

This proposal should be considered successful only when all of the following are true:

- Android system UI exposes the product name as `Motty`
- one-device runtime no longer shows repeated identity, permission, and selection blocks
- `tunnel` connected state does not leave the bottom CTA labeled `CONNECT`
- baud is directly user-editable on `monitor`, `tunnel`, and `flash`
- `flash` exposes a route-level project refresh action
- `flash` progress is compact and visual rather than a sparse multi-line status card
- first-screen task density on phone hardware is materially improved without removing multi-device support
