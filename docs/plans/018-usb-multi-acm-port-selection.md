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
