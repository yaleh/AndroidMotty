# ADR: Compact Task Surfaces And State-Driven Primary Actions

**Status:** Proposed  
**Date:** 2026-04-23

## Context

Recent physical-device review of `monitor`, `tunnel`, and `flash` shows that the current task surfaces expose too much repeated context and do not keep primary actions aligned with runtime truth.

Fresh evidence captured on 2026-04-23:

- [motty-monitor.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-monitor.png)
- [motty-tunnel.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel.png)
- [motty-tunnel-after-connect.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel-after-connect.png)
- [motty-tunnel-post-permission.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel-post-permission.png)
- [motty-monitor-fresh.xml](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-monitor-fresh.xml)
- [motty-tunnel-post-permission.xml](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/motty-tunnel-post-permission.xml)

The current implementation points relevant to this decision are:

- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt)
- [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt)
- [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt)
- [MonitorSessionRuntime.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt)
- [strings.xml](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/res/values/strings.xml)

Observed problems:

- single-device runtime still renders duplicated device identity, permission, and selection information
- normal-state permission text occupies prominent space even after device choice is already implicit
- `tunnel` can be connected while the main CTA still reads `CONNECT`
- session stop affordances are split between a small icon and the primary bottom action
- baud is part of runtime behavior but is not presented as an intentional editable control in the live UI
- `flash` progress is vertically wasteful and visually weak
- `flash` lacks a route-level project refresh action even though project metadata is dynamic
- the app name exposed to Android system UI is `Android Motty`, not `Motty`

This app is an operational tool used on phones with a single USB-C port in a mostly single-device context. The UI should optimize for that common path instead of forcing persistent multi-device ceremony onto every task.

## Decision

The app adopts a compact task-surface model with state-driven primary actions.

### 1. Single-Device First

- The common case is one active OTG serial target.
- Task surfaces should optimize for one-device operation.
- Multi-device selection remains supported, but is a secondary branch.
- Device-selection UI should not remain permanently expanded when there is only one viable device.

### 2. One Primary Action Per Task, Mapped To Runtime Truth

- Each task page has one bottom primary action.
- That action must reflect the actual runtime state of the current task.
- The same task must not split equivalent control between a prominent stop icon and a bottom CTA.

Required mappings:

- `monitor`: `Connect` or `Disconnect`
- `tunnel`: `Connect` or `Disconnect`
- `flash`: `Start flash` or `Cancel flash`

### 3. Context Must Not Repeat Itself

- Device identity is shown once at the top-level task preflight area.
- Normal-state permission and selection text should not restate the same fact again in a second card.
- Endpoint context should be lightweight and subordinate to the task's main work.
- Supporting labels such as `Service endpoint` and `Tunnel status` should be minimized or removed when the surrounding structure already makes their purpose obvious.

### 4. Baud Is Directly Editable In The Main Task Surface

- Baud remains task-local and user-controllable.
- Baud is a high-frequency control and must be directly editable from the live UI for `monitor`, `tunnel`, and `flash`.
- The baud control remains visible in the normal path rather than being hidden behind an advanced sheet.
- While a task owns an active session, the baud control becomes read-only instead of disappearing.

### 5. Progress Must Be Dense And Visually Legible

- `flash` progress is part of the main operating path, not a secondary status footnote.
- Progress should use a compact, visual presentation such as a linear progress bar plus one supporting line.
- The healthy idle state should not consume a large card merely to say `waiting`.

### 6. Refresh Belongs To The Data Domain Being Updated

- USB refresh controls update USB/device state only.
- Project refresh controls update project/package metadata only.
- A route must not imply one refresh action covers all independent data sources.

### 7. Android-Facing Product Naming Must Match Product Naming

- The app name exposed through launcher and system dialogs must be `Motty`.
- Internal repository naming and package naming do not justify a different user-facing product name.

## Design Principles

### 1. Optimize For Real Device Use, Not Abstract Flexibility

The default surface should fit the most common phone + one board workflow.

### 2. Normal State Should Be Quiet

Success-state UI should be sparse. Warnings, failures, and locks deserve attention; permanent healthy-state banners do not.

### 3. Runtime Truth Beats Decorative Structure

Primary actions and visible status must derive from runtime ownership and connection state rather than staying fixed because of layout conventions.

### 4. Compression Without Ambiguity

The UI should reduce space and repeated labels, but not at the cost of hiding the actual target, effective endpoint, or high-frequency editable parameters such as baud.

### 5. Keep Task Surfaces Stable Across State Changes

Connection and permission changes should not cause major structural jumps or force the user to reinterpret a different hierarchy.

## Consequences

Positive consequences:

- the app becomes faster to read and operate on a phone
- `tunnel` and `monitor` gain correct state-driven connect/disconnect behavior
- baud becomes intentionally and directly editable rather than incidentally hidden in code
- `flash` gains a more useful progress surface and a clear project refresh affordance
- Android system prompts and launcher naming align with product expectations

Costs and constraints:

- some existing shared UI blocks will need to be decomposed or heavily simplified
- tests that assert current copy and current panel hierarchy will need to change
- route-level state wiring will become slightly more explicit because CTA text and inline baud editability must derive from task state

## Implementation Guidance

Future implementation should satisfy these checks:

- no task page keeps a fixed `Connect` label while its runtime state is connected
- one-device runtime does not repeat identity, selection, and permission information in multiple stacked blocks
- baud is directly user-editable from `monitor`, `tunnel`, and `flash`
- `flash` exposes an explicit project refresh action
- `flash` progress uses a compact visual model
- `Motty` is the user-facing app name in Android surfaces
