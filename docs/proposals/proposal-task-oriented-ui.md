# Proposal: Task-Oriented UI Redesign for Android MOTTY

**Status:** Reviewed Draft  
**Date:** 2026-04-18  
**Scope:** information architecture, primary flows, and screen responsibilities for `AndroidMotty`  
**Repository Context:** Current navigation and screens live in [`AppShell.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt), [`AppDestination.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppDestination.kt), [`ProjectListScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectListScreen.kt), [`UsbMonitorScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt), and [`MonitorSessionRuntime.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt).

---

## Background

The current app structure is technically functional, but its UI is organized around implementation history rather than user tasks.

Today the app exposes only three routes in [`AppDestination.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppDestination.kt):

- `config`
- `projects`
- `monitor`

That route model leaks directly into the product flow:

- users land on `Projects`
- the most common next step is pressing `Open USB monitor`
- the less frequent `Edit service URL` action is given equal or greater visual weight than it deserves
- the `USB Monitor` screen then mixes three separate workflows:
  - local serial monitor / shell
  - tunnel bridge
  - firmware flashing

The resulting interaction model is rough in exactly the ways the current code suggests:

- [`ProjectListScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectListScreen.kt) is nominally a project list, but its primary CTA is not project-related at all. It is `Open USB monitor`.
- [`UsbMonitorScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt) renders device discovery, monitor controls, tunnel controls, flash selection, flash progress, and serial logs in one long scroll column.
- [`MonitorSessionRuntime.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt) models distinct ownership modes through `SessionOwner.None`, `Monitor`, `Tunnel`, and `Flash`, which means the runtime already knows these are separate operational modes even though the UI still collapses them together.

There is also direct evidence in existing review notes that the mixed monitor screen is already causing UI debt. [`interactive-monitor-review.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/interactive-monitor-review.md) explicitly notes that the device card and tunnel/flash entry buttons still remain visible during monitor ownership, even after the interactive monitor work was added.

The core problem is not styling. It is that the app currently makes users navigate by internal subsystems instead of by the job they are trying to complete.

---

## Goals

This proposal redesigns the app around typical user tasks rather than around existing screen/module boundaries.

Primary goals:

1. make the most common operational path obvious from the first useful screen
2. demote infrequent configuration actions such as editing the service URL
3. separate monitor, tunnel, and flash into focused task flows
4. preserve the existing runtime ownership model instead of creating a second state machine in the UI
5. reduce scroll complexity, conflicting controls, and mode ambiguity on the device

Non-goals:

- redesigning transport/runtime ownership logic in `MonitorSessionRuntime`
- replacing the existing debug entrypoint work
- adding remote-control behavior beyond what already exists
- solving every visual-design detail in this document

---

## Typical Business Flows

The UI should reflect real user intent. Based on the existing feature set, the typical flows are:

### 1. First-Time Setup Or Rare Environment Change

Intent:

- configure or fix the MOTTY service base URL

Frequency:

- low

Current problem:

- this action competes visually with the main operational path on the default screen

Desired flow:

1. open app
2. if no service URL is configured or the current URL is invalid, enter setup flow directly
3. save service URL
4. continue into the operational home screen

### 2. Serial Monitor / Interactive Shell

Intent:

- attach a board
- open local serial monitor
- inspect logs
- send commands interactively when monitor ownership is active

Frequency:

- high

Current problem:

- users first land on a project-centric screen, then must discover `Open USB monitor`, then enter a screen cluttered with tunnel and flash actions unrelated to basic shell use

Desired flow:

1. open app
2. land on a workbench/home screen
3. choose `Monitor`
4. select device if needed
5. read output and send input on a dedicated monitor screen

### 3. Tunnel Bridge

Intent:

- connect the device serial session to the configured MOTTY tunnel endpoint

Frequency:

- medium

Current problem:

- tunnel is presented as a button beside monitor and flash inside the same device card, even though tunnel is a different operational mode with different expectations and failure handling

Desired flow:

1. open app
2. choose `Tunnel`
3. confirm device and service endpoint
4. start tunnel
5. observe tunnel-specific status, reconnect state, and error reporting in a dedicated screen

### 4. Firmware Flashing

Intent:

- select a project / artifact set
- choose device
- flash firmware
- observe progress and failure detail

Frequency:

- medium to low, but high-risk

Current problem:

- flash selection and progress are embedded inside the same scroll surface as monitor I/O and tunnel entry
- the user is asked to reason about project selection while also seeing live terminal and tunnel controls

Desired flow:

1. open app
2. choose `Flash`
3. select project/artifact
4. confirm device
5. execute flash in a dedicated flow with progress-first UI

---

## Proposed UI Architecture

## 1. Replace `Projects` As The Operational Home

The current `Projects` screen should no longer be the default operational landing page once configuration exists.

Instead, the app should introduce a task-oriented home route, for example `workbench` or `home`, with these responsibilities:

- show current service endpoint and connection context in a compact summary
- show USB availability / attached-device summary
- surface the three primary operational actions as first-class entry points:
  - `Monitor`
  - `Tunnel`
  - `Flash`
- expose settings / service URL editing as a secondary action in app bar, overflow, or a small settings card

The key product change is that the first useful screen must answer:

- what board context do I have?
- what can I do next?
- what is the fastest way to start the task I actually came for?

It should not answer:

- here is a project list, and one of the buttons on this project screen actually opens something unrelated

## 2. Re-scope `Projects` Into Flash-Oriented Artifact Selection

The current project list belongs primarily to flashing, not to the entire app shell.

That means the current project-loading behavior in [`ProjectListScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectListScreen.kt) should move conceptually from “main app landing page” to “artifact catalog for flash workflows”.

Two valid end states exist:

- rename/reframe the screen as a flash project selector, or
- embed project selection inside a dedicated flash flow

The recommendation is the second option. Flash users should see project information in the context of flashing, not as the entry screen for every app session.

## 3. Split `USB Monitor` Into Separate Task Screens

The current `UsbMonitorScreen` should no longer be the one place where all serial-adjacent actions live.

Recommended split:

- `MonitorScreen`
  - device selection relevant to monitor
  - monitor session status
  - interactive shell input
  - serial output log
- `TunnelScreen`
  - device selection relevant to tunnel
  - service endpoint summary
  - tunnel connect/disconnect
  - reconnect state and error state
  - minimal bridge log if needed
- `FlashScreen`
  - selected project/artifact summary
  - device selection relevant to flash
  - flash progress and error detail
  - cancel flow

This split aligns directly with the runtime model in [`UsbSerialModels.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/UsbSerialModels.kt), where ownership is already mutually exclusive across `Monitor`, `Tunnel`, and `Flash`.

The UI should stop pretending these are one combined activity when the runtime already treats them as distinct modes.

## 4. Keep Shared Context In A Reusable Session Header

Although the task screens should be separate, they still share some context:

- selected/available USB device
- current service URL
- current session owner / connection state
- active error summary

That shared information should be rendered through a reusable header or status strip instead of duplicating large mixed control panels on every screen.

This keeps the screens focused without losing operational awareness.

## 5. Move Service URL Editing Into Settings-Oriented Interaction

`Edit service URL` should stop being a peer of the main operational CTA.

Recommended behavior:

- if no valid service URL exists, force the setup screen
- otherwise, expose service URL editing through:
  - app bar settings action
  - overflow menu
  - dedicated settings route

This keeps configuration accessible without letting it dominate the happy-path workflow.

## 6. Use Task-Specific CTAs And Copy

Several current labels are implementation-centric:

- `Open USB monitor`
- `Open tunnel`
- `Flash selected project`

These labels are not wrong, but they are embedded in the wrong hierarchy.

The redesign should use task-first entry copy such as:

- `Monitor Device`
- `Start Tunnel`
- `Flash Firmware`

Inside each dedicated screen, lower-level labels can remain more technical because the user has already chosen the mode.

---

## Navigation Design

Recommended top-level routes after redesign:

- `config` or `settings`
- `home` or `workbench`
- `monitor`
- `tunnel`
- `flash`

Recommended navigation rules:

- first launch or invalid config: `config`
- otherwise: `home`
- `home` is the only generic operational landing route
- `monitor`, `tunnel`, and `flash` are task routes, not overloaded subpanels of one screen
- flash-specific project selection lives under `flash`, not under global home

This is a more faithful mapping of the actual product than the current `config -> projects -> monitor` structure.

---

## Interaction Design Principles

## 1. One Screen, One Primary Job

Each operational screen should have one dominant user intent:

- monitor screen: observe/send serial shell data
- tunnel screen: bridge serial to backend tunnel
- flash screen: program firmware safely

If a screen needs to explain three mutually exclusive modes, it is carrying too much responsibility.

## 2. Make Mode Ownership Visible

The runtime already enforces exclusive ownership. The UI should present that constraint clearly.

For example:

- a banner or status chip showing `Mode: Monitor`, `Mode: Tunnel`, or `Mode: Flash`
- explicit explanation when one mode blocks another
- focused actions that match the active owner instead of leaving all entry buttons visible together

## 3. Prefer Selection Before Execution

Flash and tunnel are not “just buttons”. They need prerequisites.

The redesign should separate:

- choosing device
- choosing project/artifacts where applicable
- starting the action
- monitoring progress/state

This prevents accidental mode switching and makes errors easier to understand.

## 4. Preserve Fast Access For Frequent Work

Monitor/shell is the most immediate operational workflow on device. It should be reachable in one obvious step from the landing screen after setup.

That is the opposite of the current interaction, where the user must enter a project-focused screen first.

---

## Tradeoffs

## Option A: Keep One Mega `USB Monitor` Screen And Only Reorder Sections

Pros:

- smallest code churn
- lower short-term navigation refactor cost

Cons:

- does not solve the core information-architecture problem
- still mixes mutually exclusive jobs on one screen
- still leaves users reasoning about tunnel and flash while trying to use monitor

Conclusion: reject.

## Option B: Keep `Projects` As Home But Change Button Priority

Pros:

- minimal route changes
- easy to implement

Cons:

- still treats project listing as the universal home despite not being the universal first task
- keeps service config and operational tasks conceptually tangled

Conclusion: insufficient.

## Option C: Introduce A Task-Oriented Home Plus Dedicated Monitor/Tunnel/Flash Screens

Pros:

- matches actual user intent
- aligns with existing runtime ownership model
- simplifies each screen
- creates room for future task-specific diagnostics and automation

Cons:

- requires navigation and screen-boundary refactor
- may move some existing code out of the current `UsbMonitorScreen`

Conclusion: recommended.

---

## Risks

## 1. Route Refactor Without Runtime Refactor Can Drift

If the screens are split carelessly, the UI may duplicate ownership logic instead of consuming the existing runtime state correctly.

Mitigation:

- keep `MonitorSessionRuntime` as the only transport/session authority
- move UI responsibilities, not runtime responsibilities

## 2. Too Much Of The Old Screen May Be Copied Into New Screens

A naive split could clone the same mixed control block three times.

Mitigation:

- extract shared session summary/header components
- keep task-specific actions inside task-specific screens only

## 3. Flash Flow Could Lose Visibility Into Project Data

If project information is removed from the landing page without a proper flash flow, flashing could become harder rather than easier.

Mitigation:

- explicitly design flash as a guided flow with project/artifact selection as a first-class step

## 4. Users May Need A Fast Way To Switch Between Modes

Separating screens introduces navigation hops.

Mitigation:

- use a lightweight top-level home/workbench route
- keep mode entry actions one tap away from home
- consider mode tabs only if they remain task-oriented and do not reintroduce mixed controls

---

## Architect Review Result

This proposal direction is accepted with these constraints:

1. The redesign must be driven by user tasks, not by the current route names or by minimizing file movement.
2. `MonitorSessionRuntime` must remain the only authority over monitor/tunnel/flash ownership and transport behavior.
3. The new UI must not keep all three operational action sets visible on the same task screen merely for convenience.
4. Project listing must no longer act as the generic landing page unless the proposal is amended with a stronger product argument.
5. Service URL editing must become a secondary settings-oriented action once configuration is valid.
6. The redesign should introduce a task-oriented home route and dedicated monitor/tunnel/flash experiences rather than re-skinning the current screen stack.

With those constraints, the redesign is architecturally consistent with the current runtime model and directly addresses the real product friction visible in the codebase today.

---

## Conclusion

Android MOTTY should move from a module-oriented UI to a task-oriented UI.

The correct product model is:

- setup when needed
- operational home/workbench by default
- dedicated monitor flow
- dedicated tunnel flow
- dedicated flash flow

That structure matches how users actually work with the app, matches the existing runtime ownership boundaries, and removes the current mismatch where a project list screen is used as a monitor launcher and a monitor screen is used as a catch-all console for unrelated jobs.
