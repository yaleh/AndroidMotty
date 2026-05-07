---
id: TASK-10
title: Plan 018 — USB Multi-ACM Port Selection
status: To Do
assignee: []
created_date: '2026-05-07 06:33'
updated_date: '2026-05-07 06:45'
labels:
  - plan-018
dependencies: []
documentation:
  - docs/plans/018-usb-multi-acm-port-selection.md
  - docs/proposals/proposal-usb-multi-acm-port-selection.md
ordinal: 10000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
# Proposal: USB Multi ACM Port Selection

**Status:** Reviewed Draft  
**Date:** 2026-04-26  
**Scope:** represent, display, and open multiple serial ports exposed by one attached USB CDC ACM device across monitor, tunnel, and flash flows  
**Repository Context:** USB discovery and port open logic live in [AndroidUsbSerialManager.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/AndroidUsbSerialManager.kt) and [UsbSerialModels.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/UsbSerialModels.kt). Runtime ownership and connection orchestration live in [MonitorSessionRuntime.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt). Device-selection UI is rendered in [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt), [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt), and [TaskShellSpec.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskShellSpec.kt). Existing USB tests live in [MonitorSessionRuntimeTest.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/test/java/com/example/androidmotty/usb/MonitorSessionRuntimeTest.kt), [UsbMonitorScreenTest.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/androidTest/java/com/example/androidmotty/usb/UsbMonitorScreenTest.kt), and [AndroidUsbSerialManagerInstrumentedTest.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/androidTest/java/com/example/androidmotty/usb/AndroidUsbSerialManagerInstrumentedTest.kt).

---

## Background

The current Android implementation models one `UsbSerialDevice` per physical `UsbDevice`, not per serial port:

- [AndroidUsbSerialManager.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/AndroidUsbSerialManager.kt) maps each discovered `UsbSerialDriver` to exactly one `UsbSerialDevice`.
- The same file opens `driver.ports.firstOrNull()` unconditionally, so runtime always binds to port index `0`.
- [UsbSerialModels.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/UsbSerialModels.kt) has no field that can identify a specific port under one device.

This implementation is acceptable only for single-port USB serial devices. It breaks down for multi-port CDC ACM hardware.

That failure has now been reproduced on a real device:

- a physical Android host was connected to `LC-BL616 Dual USB CDC`
- the host-side `dumpsys usb` output showed one USB device with two CDC ACM function groups:
  - control/data interfaces `0/1`
  - control/data interfaces `2/3`
- the running app showed only one selectable target in `Monitor`
- the connected session landed on the shell port, with no way to choose the second ACM port

The current UI behavior is therefore not a rendering glitch. It is the direct consequence of the existing model:

1. discovery collapses all ports into one app-level device item
2. selection state stores only one `deviceId`
3. open logic always picks the first port

This affects all task surfaces that rely on the same USB inventory:

- `Monitor`
- `Tunnel`
- `Flash`

If the app continues to treat multi-port devices as single-port devices, users cannot intentionally select the data path they need, and some flows will silently bind to the wrong port.

---

## Goals

Primary goals:

1. represent each serial port exposed by a discovered USB serial driver as a distinct selectable target
2. preserve permission and device-ownership behavior while allowing explicit port selection
3. ensure `open()` binds to the selected port rather than always using the first port
4. surface multi-port selection consistently in `Monitor`, `Tunnel`, and `Flash`
5. preserve current behavior for single-port devices

Secondary goals:

1. make device labels understandable when multiple ports belong to the same physical board
2. keep selection-state plumbing small enough to fit current task-local routing and ownership patterns
3. add real-device validation for the reproduced dual-CDC hardware case

Non-goals:

- changing the underlying USB serial library
- inventing board-specific heuristics for "shell port" versus "data port"
- merging multiple ports into one logical session
- changing runtime ownership semantics across `Monitor`, `Tunnel`, and `Flash`
- redesigning the overall task UI beyond what is needed to expose port choice clearly

---

## Proposed Design

## 1. Expand The USB Target Model To Port Granularity

`UsbSerialDevice` should no longer mean only "one physical USB device". It should mean "one selectable serial endpoint".

The model should add enough identity to distinguish sibling ports under one physical device:

- physical `deviceId`
- `portIndex`
- display label that remains stable when the same device exposes multiple ports

One acceptable shape is:

- keep the existing vendor/product/permission fields
- add `portIndex: Int`
- add `portCount: Int` or equivalent context if the UI needs to label sibling ports cleanly
- derive a stable app-level selection key from both physical device and port index

The critical requirement is that two ports on the same board must not collapse into the same logical `deviceId`.

## 2. Discovery Must Enumerate `driver.ports`, Not Only `driver.device`

[AndroidUsbSerialManager.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/AndroidUsbSerialManager.kt) should iterate the discovered driver's port list and emit one app-level target per port.

That means:

- one physical `UsbSerialDriver` can produce multiple `UsbSerialDevice` entries
- all emitted entries still share the same Android USB permission state because permission is granted per physical device
- the manager must retain enough lookup state to resolve a selected app-level target back to both:
  - the driver
  - the chosen port index

This is the central architectural correction. Without it, UI changes alone are cosmetic.

## 3. Open Logic Must Resolve The Selected Port Explicitly

The current implementation always opens `driver.ports.firstOrNull()`. That must change.

Required behavior:

- resolve the selected target back to the original `UsbSerialDriver`
- open `driver.ports[portIndex]`
- preserve the current parameter setup and control-line behavior after the port is opened

If the selected port index disappears after refresh or hotplug churn, the open path should fail clearly rather than silently falling back to port `0`.

That preserves correctness and makes reconnection behavior auditable.

## 4. Keep Permission Semantics Per Physical Device

Android USB permission is granted per physical device, not per individual CDC port. The new port-level model must not fake per-port permission boundaries.

Required behavior:

- all sibling ports under one physical device share the same `hasPermission` value
- requesting permission for one port effectively requests permission for the underlying device
- once granted, all sibling ports should render as granted on the next refresh

This is another reason to preserve physical-device identity separately from port identity in the manager.

## 5. Surface Port Choice On All Serial Task Pages

The current task surfaces already support multiple selectable device rows when `availableDevices.size > 1`. Once discovery emits one item per port, the UI should naturally render both ports.

However, labels must remain understandable. Recommended direction:

- keep the existing vendor/product identity
- append a port discriminator such as `Port 1`, `Port 2`, or `ACM 0`, `ACM 1`
- keep the same selection affordance across `Monitor`, `Tunnel`, and `Flash`

The design should avoid device-specific naming guesses. This proposal does not assume the app can reliably infer port purpose from descriptors alone.

## 6. Preserve Single-Port UX

Single-port boards should continue to behave as they do now:

- one discovered target
- no extra selection clutter unless permission or multiple items already require it

The proposal must not regress the simple case just to handle the dual-CDC case.

## 7. Selection Persistence Must Remain Deterministic

Current selection state is stored by string key such as `selectedDeviceId`. Once the model becomes port-granular, that key must incorporate port identity.

Required behavior:

- selection should remain stable across refresh when the same physical device and same port are still present
- a missing selected port should fall back to the first available target of the refreshed list, preserving current general behavior

This applies to:

- `Monitor`
- `Tunnel`
- `Flash`

---

## Tradeoffs

## Option A: Keep One App-Level Device Per Physical USB Device

Pros:

- no model refactor
- lowest short-term code churn

Cons:

- cannot select the second ACM port
- silently binds to the wrong port on multi-port hardware
- directly contradicts the reproduced real-device behavior

Conclusion: reject.

## Option B: Model One App-Level Target Per Serial Port

Pros:

- matches the actual runtime resource that is opened
- solves the dual-CDC bug without board-specific hacks
- keeps permission and ownership boundaries understandable
- naturally reuses the existing "multiple selectable targets" UI pattern

Cons:

- touches model, manager lookup, runtime tests, and UI labels together
- requires broader regression coverage because selection keys change

Conclusion: recommended.

## Option C: Add A Special-Case Heuristic For This One Dual-CDC Board

Pros:

- could be made to work for one device quickly

Cons:

- brittle and non-general
- encodes board-specific assumptions in generic USB infrastructure
- still leaves the core model incorrect for any future multi-port device

Conclusion: reject.

---

## Risks

## 1. Port Labels Could Be Ambiguous To Users

If both rows render the same display name with no discriminator, users still cannot make an intentional choice.

Mitigation:

- add a stable port suffix in the display label
- keep port numbering consistent with the opened port index

## 2. Permission Flow Could Become Inconsistent Across Sibling Ports

If the manager caches permission per port rather than per physical device, UI state may drift.

Mitigation:

- treat permission as a physical-device property
- rehydrate all sibling port entries from the same `UsbDevice` permission state

## 3. Reconnection And Refresh Could Lose The Selected Port

If the app uses only transient list position rather than a stable per-port key, refresh can flip the user's selected port.

Mitigation:

- derive selection identity from physical device plus port index
- keep task pages keyed by that stable identifier

## 4. Open Logic Could Quietly Fall Back To Port 0

That would hide the bug rather than fix it.

Mitigation:

- fail explicitly when the selected port cannot be resolved
- never substitute another sibling port automatically during `open()`

## 5. Tests Could Overfit To One Device Descriptor Layout

The real dual-CDC board motivated this work, but the implementation should remain generic.

Mitigation:

- keep unit tests at the level of "multiple driver ports"
- keep device validation as confirmation, not as the sole specification

---

## Architect Review Result

This proposal is accepted with stricter port-identity constraints.

The current system boundary is wrong: app-level device selection is coarser than the resource actually opened by the runtime. That mismatch is what made the reproduced dual-CDC bug inevitable.

Implementation must satisfy these constraints:

1. the app-level selectable target must identify a specific serial port, not only a physical USB device
2. discovery must enumerate all available driver ports
3. open logic must bind to the selected port index and must not silently fall back to port `0`
4. sibling ports must share permission state because Android USB permission remains device-scoped
5. `Monitor`, `Tunnel`, and `Flash` must all expose the same port-granular inventory semantics
6. single-port devices must remain low-friction and must not regress into unnecessary UI complexity
7. tests and real-device validation must prove the dual-CDC hardware can now expose two selectable targets

The important architectural correction is not merely "show another row". It is aligning the app's identity model with the actual USB serial endpoint that gets opened.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
# Plan: USB Multi ACM Port Selection

**Plan ID:** 018  
**Date:** 2026-04-26  
**Proposal:** `docs/proposals/proposal-usb-multi-acm-port-selection.md`

---

## Phase Overview

### Phase 1. Port-Granular USB Model And Discovery

Dependency: none

Goal:

- represent one selectable app-level target per serial port and enumerate all ports exposed by a discovered USB serial driver

Stages:

1. `P1-S1` Add failing unit and instrumented expectations for dual-port discovery shape, including stable per-port identity and preserved shared permission state.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Extend `UsbSerialDevice` and discovery lookup state so one physical driver can emit multiple app-level targets with distinct port identity.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Update affected helper constructors and selection-state tests so the new per-port model becomes the default tested contract.
   - Scope limit: <=180 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- one physical USB device with multiple serial ports yields multiple `UsbSerialDevice` entries
- each entry has stable per-port identity suitable for task-page selection keys
- sibling ports still share the same permission state
- touched model and discovery logic has >=80% automated coverage

### Phase 2. Port-Specific Open And Runtime Correctness

Dependency: Phase 1

Goal:

- ensure runtime ownership flows open the user-selected port rather than always binding to the first port

Stages:

1. `P2-S1` Add failing runtime and manager tests that prove `open()` uses the selected port index and fails clearly if that port is unavailable.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Refactor `AndroidUsbSerialManager` lookup and `open()` behavior to resolve driver plus selected port index deterministically.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Run regression coverage across `MonitorSessionRuntime` monitor/tunnel/flash entrypoints to confirm the port-granular model does not break ownership transitions.
   - Scope limit: <=180 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- selected app-level target opens the matching serial port
- missing selected port produces an explicit failure instead of silently opening port `0`
- monitor, tunnel, and flash runtime flows still transition ownership as before
- touched runtime and manager logic has >=80% automated coverage

### Phase 3. Task-Page Selection UX And Real-Device Validation

Dependency: Phase 2

Goal:

- expose multiple sibling ports clearly in the existing selection UI across monitor, tunnel, and flash, and validate the reproduced dual-CDC hardware case on Android

Stages:

1. `P3-S1` Add failing Compose or instrumentation tests for multi-port labels, per-port selection persistence, and unchanged single-port behavior on monitor/tunnel/flash surfaces.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Update device-label formatting and task-page selection rendering so sibling ports are distinguishable without board-specific heuristics.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Validate on emulator plus the reproduced physical dual-CDC host scenario that two selectable targets appear and the intended port can be chosen on `Monitor`.
   - Scope limit: <=120 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- monitor, tunnel, and flash all show distinct selectable targets when one board exposes multiple serial ports
- labels clearly distinguish sibling ports
- selection keys remain stable across refresh for the same physical device and port index
- single-port devices retain current low-friction behavior
- real-device validation confirms the dual-CDC board exposes two selectable targets

---

## Cross-Phase Rules

- Do not special-case one vendor/product to solve this bug.
- Do not fall back silently to port `0` when a selected sibling port cannot be resolved.
- Keep Android USB permission semantics device-scoped even though app-level selection becomes port-scoped.
- Keep monitor/tunnel/flash ownership behavior unchanged except for selecting the correct serial port.
- Keep selection keys deterministic and based on physical-device identity plus port identity.
- Keep each stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines of planned production churn, excluding tests and fixtures where practical.
- Use TDD in every stage before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing discovery tests first for one-driver/multi-port enumeration
- write failing manager/runtime tests first for explicit selected-port open behavior
- write failing UI tests first for multi-port labeling and selection persistence on monitor/tunnel/flash

Coverage target:

- >=80% coverage for all touched USB discovery, open-path, runtime-selection, and task-page presentation logic

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.usb.UsbMonitorScreenTest,com.example.androidmotty.app.TunnelTaskPageTest,com.example.androidmotty.app.FlashTaskPageTest"
```

Manual validation expectations:

1. connect a single-port board and verify current selection behavior remains unchanged
2. connect the reproduced `LC-BL616 Dual USB CDC` device to the Android host
3. verify Android USB permission remains granted per physical device and both sibling ports render as granted together
4. verify `Monitor` shows two selectable targets for the dual-CDC board
5. verify choosing each target changes the selected row deterministically and survives refresh while the hardware remains attached
6. verify `Tunnel` and `Flash` show the same two selectable targets
7. verify the intended port can be opened on real hardware without silently landing on the first port

---

## Dependency Notes

- Phase 1 lands first because open-path and UI changes both require a corrected per-port identity model.
- Phase 2 depends on Phase 1 because runtime correctness is not fixable while discovery still collapses sibling ports into one target.
- Phase 3 depends on Phase 2 because the UI should be validated only after the selected port actually controls the runtime open path.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan fixes the real model mismatch instead of only patching monitor UI
- the plan keeps permission device-scoped while making selection port-scoped
- the plan forces explicit selected-port open behavior and forbids silent fallback to port `0`
- the plan reuses existing multi-target UI patterns across monitor, tunnel, and flash rather than inventing a one-off board workflow
- the plan requires real-device closure for the reproduced dual-CDC hardware case
<!-- SECTION:PLAN:END -->
