# Proposal: Task-Oriented UI Redesign for Android MOTTY

**Status:** Reviewed Draft  
**Date:** 2026-04-18  
**Scope:** information architecture, primary flows, and screen responsibilities for `AndroidMotty`  
**Repository Context:** Current navigation and screens live in [`AppShell.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt), [`AppDestination.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppDestination.kt), [`ProjectListScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectListScreen.kt), [`UsbMonitorScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt), and [`MonitorSessionRuntime.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt).

**ASCII Layout Prototypes:**

- [`task-oriented-ui-prototype-navigation.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-navigation.md)
- [`task-oriented-ui-prototype-serial-target.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-serial-target.md)
- [`task-oriented-ui-prototype-monitor.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-monitor.md)
- [`task-oriented-ui-prototype-tunnel.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-tunnel.md)
- [`task-oriented-ui-prototype-flash.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-flash.md)

Prototype interpretation rules:

- the prototypes illustrate component reuse, not cross-page shared state
- the top-level shell is for task navigation and settings only, not for a global device/session strip
- when any serial session is open, the active task owns the UI and top-level task switching is blocked

---

## Background

The current UI is organized around existing module boundaries, not around user tasks.

Today the app exposes only three routes in [`AppDestination.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppDestination.kt):

- `config`
- `projects`
- `monitor`

That route model creates two concrete product problems:

- the default post-config screen is nominally `Projects`, but its dominant action is actually `Open USB monitor`
- the current `USB Monitor` page mixes three different jobs into one long control surface:
  - serial monitor / interactive shell
  - tunnel bridge
  - firmware flashing

The codebase already shows this mismatch clearly:

- [`ProjectListScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectListScreen.kt) gives `Open USB monitor` and `Edit service URL` top-level weight on a project page
- [`UsbMonitorScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt) renders monitor controls, tunnel controls, flash controls, project selection, flash progress, and log output together
- [`MonitorSessionRuntime.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt) already models `SessionOwner.Monitor`, `Tunnel`, and `Flash` as distinct runtime modes, so the runtime understands these are separate tasks even though the UI still collapses them

There is also explicit review evidence that this mixed screen is now UI debt. [`interactive-monitor-review.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/interactive-monitor-review.md) notes that tunnel and flash entry controls still remain visible during monitor ownership, even after the interactive monitor work was added.

The core issue is not visual polish. It is that the UI still makes users navigate by implementation history instead of by the job they are trying to complete.

---

## Goals

This proposal redesigns the app around the three real top-level tasks:

1. monitor a device locally
2. bridge a device through tunnel
3. flash firmware to a device

Primary goals:

1. make the default path match the highest-frequency task, which is local monitor/shell use
2. remove the current mismatch where a project page is used as a monitor launcher
3. split monitor, tunnel, and flash into distinct task pages
4. reuse device discovery/selection UI as a component without introducing cross-page device state
5. keep task-specific parameters and actions inside their own task pages
6. block cross-task navigation while any serial session is open, until the current task explicitly closes it
7. preserve `MonitorSessionRuntime` as the only authority over owner transitions and transport behavior

Non-goals:

- redesigning runtime ownership rules in `MonitorSessionRuntime`
- replacing the existing semantic debug entrypoints
- turning one page into a generic all-in-one console with tabs
- adding a separate `home` / `workbench` page layer

---

## Typical Business Flows

The app should reflect the jobs users actually perform.

### 1. Monitor / Interactive Shell

Intent:

- attach a board
- open the local serial session
- inspect logs
- send shell commands while monitor ownership is active

Frequency:

- highest

Desired top-level behavior:

- app opens directly into the `monitor` task when configuration is already valid

Desired flow:

1. open app
2. land on `monitor`
3. choose target serial device if needed
4. set monitor-specific parameters if needed
5. connect monitor
6. observe output and send input

### 2. Tunnel Bridge

Intent:

- bridge the selected device into the configured MOTTY tunnel endpoint

Frequency:

- medium

Desired flow:

1. open app
2. switch to `tunnel`
3. choose target serial device
4. review tunnel-specific parameters and current service endpoint
5. start tunnel
6. monitor bridge state, reconnect state, and errors

### 3. Firmware Flashing

Intent:

- select a project / artifact set
- choose the target device
- program firmware
- observe progress and outcome

Frequency:

- medium to low, but high-risk

Desired flow:

1. open app
2. switch to `flash`
3. choose project/artifacts
4. choose target serial device
5. review flash-specific parameters
6. start flash
7. monitor progress, errors, and completion

### 4. Service URL Setup Or Rare Environment Change

Intent:

- set or fix the default MOTTY service endpoint

Frequency:

- low

Desired flow:

1. if no persisted service URL exists, use the product default endpoint and enter the normal task-oriented navigation flow
2. if the user needs to change or recover the endpoint, open the settings/config route explicitly
3. service URL editing remains a settings action, not a primary CTA

---

## Proposed UI Architecture

## 1. Remove The Generic Home / Workbench Layer

The app does not need a separate `home` or `workbench` route.

That extra layer would only add one more conceptual screen between the user and the task they actually came to perform. The product already has three top-level jobs. Those jobs should be the top-level navigation.

Recommended top-level navigation:

- `monitor`
- `tunnel`
- `flash`

Reference prototype:

- [`task-oriented-ui-prototype-navigation.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-navigation.md)

Recommended default:

- `monitor` when configuration is valid
- `config` only when the user explicitly opens settings or needs recovery/edit flow semantics

This is more direct and more honest than the current `projects -> monitor` flow.

## 2. Make Monitor / Tunnel / Flash First-Class Peer Routes

These three tasks should be parallel top-level destinations, not controls embedded inside one mega page.

Recommended route model:

- `config`
- `monitor`
- `tunnel`
- `flash`

Recommended navigation behavior:

- top-level task switching should be explicit and always available
- no task should act as the hidden parent of the others
- `monitor` must not continue to function as a disguised home page
- the top-level shell must not render a global device/session block above all task pages

This structure aligns directly with the runtime owner model in [`UsbSerialModels.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/UsbSerialModels.kt):

- `SessionOwner.Monitor`
- `SessionOwner.Tunnel`
- `SessionOwner.Flash`

The UI should expose those as peer task contexts instead of pretending they are all one screen.

## 3. Reuse Device UI, But Do Not Create Cross-Page Device Scope

The app should reuse a common device-selection component, because the presentation concerns are similar across tasks:

- discovered USB serial devices
- permission state
- basic hardware identity

But that does not justify introducing a cross-page device-selection scope.

The selected device must remain task-local, because:

- monitor, tunnel, and flash are distinct task contexts
- once a serial session is open, that task owns the port
- carrying device selection across pages encourages users to think they can safely switch tasks while a session is active

The following must remain task-local:

- selected target device
- connection / disconnect actions
- baud rate
- service URL usage or override semantics
- project/artifact selection
- reconnect behavior
- task-specific errors

This distinction matters because "how a page renders a device picker" can be reused, but "which device is currently selected and owned" belongs to the active task page.

A correct design is:

- a reusable device list / permission summary component
- a reusable serial-target config component for device + baud presentation inside a task page
- task-local selected-device state
- task-local connect/disconnect/start/cancel actions owned by the enclosing task page

An incorrect design would be:

- one cross-page device scope that survives task switches
- one global form with device + baud + server + connect + flash + tunnel buttons

That incorrect design would simply recreate the current mixed-screen problem in a different layout.

## 4. Split The Current `USB Monitor` Into Focused Task Pages

The current `UsbMonitorScreen` should no longer carry all operational modes.

Recommended target pages:

- `MonitorPage`
  - reusable serial-target config block
  - monitor-specific open/disconnect actions outside that config block
  - monitor baud rate or related parameters
  - interactive shell input
  - serial output log
- `TunnelPage`
  - reusable serial-target config block
  - tunnel-specific start/disconnect actions outside that config block
  - service endpoint summary or task-local override
  - reconnect / failure state
  - tunnel status and lightweight bridge diagnostics
- `FlashPage`
  - reusable serial-target config block
  - project/artifact selection
  - flash-specific parameters
  - flash start/cancel actions outside that config block
  - flash progress and failure details

This keeps one page aligned to one dominant job.

Reference prototypes:

- [`task-oriented-ui-prototype-serial-target.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-serial-target.md)
- [`task-oriented-ui-prototype-monitor.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-monitor.md)
- [`task-oriented-ui-prototype-tunnel.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-tunnel.md)
- [`task-oriented-ui-prototype-flash.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-flash.md)

## 5. Forbid Cross-Task Navigation While A Serial Session Is Open

Once any task opens the local serial port, the app should prevent navigation into the other top-level task pages until that session is explicitly closed.

This rule applies to:

- active monitor session
- active tunnel session
- active flash session
- reconnecting tunnel session that still logically owns the session

The user experience should be explicit:

- while a task owns the serial session, other task tabs/pages are disabled or blocked
- attempting to leave should explain why the switch is unavailable
- the current task page must expose a clear close/disconnect/cancel action
- only after ownership returns to `SessionOwner.None` may another top-level task be entered

This is stricter than simply showing status. It intentionally makes runtime exclusivity visible in navigation.

The reason is architectural, not cosmetic:

- `MonitorSessionRuntime` already models ownership as exclusive
- allowing users to jump freely between task pages while a port is open would imply a multitasking model the runtime does not support
- explicit closure before task switch is safer and easier to reason about, especially during tunnel and flash operations

## 6. Re-scope Projects Into The Flash Task

The current project list should no longer be the app's generic landing page.

Project and artifact selection belong primarily to the flash task. That means the current logic in [`ProjectListScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectListScreen.kt) should move conceptually under `flash`.

Recommended outcome:

- `flash` owns project/artifact discovery and selection
- `monitor` does not require users to pass through a project list
- `tunnel` does not require users to pass through a project list

This is a cleaner match for product semantics.

## 7. Move Service URL Editing To Settings Semantics

Once a valid service URL exists, editing it should become a secondary action.

Recommended behavior:

- missing persisted config falls back to the built-in default endpoint instead of blocking app entry
- invalid persisted config should be treated as absent for startup resolution and corrected through settings if needed
- after setup, editing the default service URL lives in settings/app-bar/overflow
- `tunnel` and `flash` can display the current endpoint prominently because they depend on it more directly
- if per-task override is allowed, it must be explicit and temporary, not a silent rewrite of global config

This demotes a low-frequency environment action out of the main operating path.

---

## Interaction Design Principles

## 1. One Task Page, One Primary Job

Each top-level task page should have one dominant purpose:

- `monitor`: observe and interact with the local serial shell
- `tunnel`: establish and supervise backend bridge mode
- `flash`: program firmware safely

No task page should carry the primary entry actions of the other two tasks.

## 2. Prefer Compact, Tool-Like Layout Over Stacked Form Layout

This app is an operational device tool, not a marketing surface and not a long-form settings wizard.

The layout should therefore stay compact and information-dense where that improves scan speed and task execution.

Recommended rules:

- adjacent small actions should be arranged horizontally where screen width permits
- compact status chips/rows are preferred over repeated full-width status paragraphs
- short technical values that users must confirm before action, such as selected serial target, baud, and endpoint summary, should be grouped into dense status blocks
- primary logs and progress views should retain enough room by reducing vertical waste above them
- reusable device UI should appear inside each task page under the task header, not as a global strip above all task pages

Rejected pattern:

- every action rendered as a full-width button on its own row by default

This matters especially on the current monitor page, where repeated vertical buttons and status lines consume too much space before the user reaches the actual working area.

## 3. Prefer Icons For Repeated Operational Actions

The UI should use icons aggressively for recurring tool actions, with text labels reserved for places where text materially improves clarity.

Recommended uses:

- task switching
- refresh
- connect / disconnect
- settings
- retry / reconnect
- send
- flash start / cancel

Recommended distinction:

- icon-only or icon-first actions for repeated controls such as refresh, disconnect, retry, send, settings
- short icon+label segmented navigation for top-level tasks when clarity requires text
- text-heavy controls mainly for destructive or irreversible actions when extra wording is justified

This is not a call for unlabeled mystery icons everywhere. It is a call to stop spending large text buttons on every operational action when the interface behaves more like a compact device console.

## 4. Shared Device Selection Must Stay Semantically Narrow

Reusable device UI should answer:

- which USB serial devices are available?
- do I have permission?

It should not also answer:

- which device is globally selected for the whole app?
- what baud rate should this task use?
- what server endpoint should this task talk to?
- should I connect, tunnel, or flash now?

Those questions are task-specific and must stay in their respective task pages.

Within a task page, the reusable serial-target component may render task-local serial settings such as selected device and baud rate, but it must still stop short of owning the task action itself. The page owns `Open monitor`, `Start tunnel`, `Start flash`, `Disconnect`, and `Cancel`.

The compact serial-target block should also avoid redundant normal-state telemetry. When permission is granted, the selected device is present, and no session anomaly exists, rows such as `Owner`, `USB Ready`, or `Perm Granted` add visual noise without helping task execution. Those facts become visible only when they affect the operator, typically through a single state/error row.

Inside that block, selected device and baud rate should sit on the same compact row on mobile where feasible. They are the two primary preflight values for most serial tasks, and separating them into stacked rows adds height without adding meaning.

## 5. Task Parameters Must Not Be Falsely Globalized

Similar-looking settings may carry different meaning in different tasks.

Examples:

- baud rate in monitor
- baud rate in tunnel
- baud rate in flash
- server endpoint visibility in tunnel
- server endpoint visibility in flash

The UI must not collapse these into one implicit "global current settings" object if the underlying semantics differ.

Reuse of presentation components is acceptable. Reuse of meaning where the meaning is different is not.

When a session becomes active, the serial-target component should preserve the same compact mobile layout and switch its input/select controls into non-editable state. It should not replace the block with a different session-status panel, because that layout jump weakens scanability and hides the same parameters the task is actually running with.

The same principle applies to error presentation: the component should continue to show the selected device and baud in place, while a compact `State` row carries errors such as permission failure, missing device, or reconnecting transport. Normal-state `State` text is not required if it adds no operational value.

The `State` row itself should reserve a fixed height even when empty. That keeps the surrounding task layout stable across idle, locked, reconnecting, and error transitions instead of making nearby controls and logs jump vertically.

## 6. Owner Boundaries Must Be Visible In The UI

The runtime already enforces mutually exclusive ownership.

The UI should make that visible through:

- clear current mode labeling
- mode-specific connection state
- explicit explanation when another task cannot start because ownership is elsewhere
- absence of unrelated task actions from the current task page
- blocked task switching while ownership is not `None`

This does not require surfacing raw owner metadata inside the serial-target component during normal operation. If task switching is already blocked at the shell level, repeating `Owner Tunnel` inside the component is redundant. The UI should prefer direct user-facing consequences such as locked controls and task-specific state/error text.

## 7. Flash Must Behave Like A Guided Task, Not Like A Utility Button

Flashing is the highest-risk workflow in the app.

It should therefore be modeled as a guided task page, not as a side section underneath monitor logs. Project selection, device confirmation, execution, progress, and cancellation should all live in the flash context.

---

## Tradeoffs

## Option A: Keep The Current `Projects -> Monitor` Structure And Only Reorder Buttons

Pros:

- low implementation cost

Cons:

- preserves the false premise that project listing is the universal landing route
- does not solve the mixed `USB Monitor` page

Conclusion: reject.

## Option B: Add A `Home` / `Workbench` Page In Front Of Task Pages

Pros:

- clean task launcher surface
- explicit overview page

Cons:

- adds one more route without adding real user value
- slows down the highest-frequency path
- risks turning into a thin indirection layer that exists only to distribute buttons

Conclusion: reject for this app.

## Option C: Use Three Peer Top-Level Task Pages With `monitor` As Default

Pros:

- shortest path to the most common workflow
- maps directly to real tasks and runtime ownership
- keeps task boundaries explicit
- removes the need for a fake landing page
- supports a denser, tool-like layout without forcing all actions into one long page

Cons:

- requires navigation refactor
- requires screen responsibility split
- requires care to keep shared device selection narrow

Conclusion: recommended.

---

## Risks

## 1. Reusable Device UI Could Turn Into Hidden Shared State

If the reusable device component quietly grows cross-page selection state or shared actions, the redesign will regress back into a mixed operational model.

Mitigation:

- restrict reuse to component structure, not cross-page ownership state

## 2. Task Pages Could Still Leak Each Other's Primary Actions

If `monitor` continues to show `Open tunnel` or `Flash firmware` buttons, the screen split becomes cosmetic only.

Mitigation:

- ban cross-task primary actions from task pages
- keep top-level task switching in navigation, not inside page bodies

## 3. Project Selection Could Remain Detached From Flash

If the project catalog remains a separate top-level page, the product will still be forcing users through a non-task-specific detour.

Mitigation:

- make project/artifact selection part of the `flash` task

## 4. Similar Settings Could Be Mis-modeled As One Global State

If parameters such as baud rate or endpoint usage are merged globally for convenience, the UI will hide genuine task differences and create ambiguous behavior.

Mitigation:

- document each task parameter separately
- share only what is semantically identical

## 5. Navigation Could Promise A Freedom The Runtime Does Not Actually Allow

If users can freely switch between `monitor`, `tunnel`, and `flash` while the serial port is open, the UI will imply a concurrent task model the runtime does not support.

Mitigation:

- disable or block cross-task navigation whenever `SessionOwner != None`
- require explicit close/disconnect/cancel before switching tasks

## 6. Prototypes Could Reintroduce Global Scope Through Layout

If the prototypes place device or session summary outside the active task page, implementation may accidentally create a global task shell with hidden shared state.

Mitigation:

- keep device and session summary inside the active task page body
- reserve the top-level shell for navigation and settings only

---

## Architect Review Result

This proposal direction is accepted with these constraints:

1. The redesign must not introduce a separate `home` / `workbench` route.
2. `monitor`, `tunnel`, and `flash` must become peer top-level task destinations.
3. `monitor` may be the default route, but it must remain a real task page rather than a disguised app home.
4. Device discovery and permission UI may be reused as components, but selected-device state must not become a cross-page scope.
5. Task-specific parameters, actions, and errors must stay inside the relevant task page even when they resemble each other superficially.
6. Cross-task navigation must be blocked whenever any serial session is open; switching tasks requires explicit close/disconnect/cancel first.
7. `ProjectList` behavior must be re-scoped under the flash workflow rather than remaining the generic landing route.
8. `MonitorSessionRuntime` must remain the only authority for ownership and transport transitions.
9. The redesigned UI must not keep monitor, tunnel, and flash primary controls visible together on one task page.
10. The layout should prefer compact, tool-like action rows and status presentation instead of defaulting to vertically stacked full-width buttons.
11. Repeated operational actions should prefer icon-first presentation where the meaning remains clear.
12. The top-level shell must not render a global device/session strip above all three tasks.
13. The ASCII prototypes must remain consistent with the same ownership and scoping rules defined here.

With those constraints, the proposal is architecturally coherent and substantially better aligned with both the runtime model and the real usage patterns of the app.

---

## Conclusion

Android MOTTY should move to a three-task top-level UI:

- `monitor`
- `tunnel`
- `flash`

The app should default to `monitor`, reuse device discovery/permission UI only as task-local components, keep task parameters and actions local to each task page, forbid task switching while the serial port is owned, move project selection into `flash`, demote service URL editing to setup/settings semantics, and adopt a denser icon-forward layout more appropriate for an operational device tool.

That design is simpler than adding a `home/workbench` layer, closer to actual user behavior, and stricter about preventing the current mixed-screen problem from reappearing under a different layout.
