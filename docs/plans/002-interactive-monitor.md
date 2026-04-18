# Plan: Interactive Local Monitor for Android MOTTY

**Plan ID:** 002  
**Date:** 2026-04-18  
**Proposal:** `docs/proposals/proposal-interactive-monitor.md`

---

## Phase Overview

### Phase 1. Runtime Input Path

Dependency: existing monitor runtime from `docs/plans/001-android-client.md` Phases 2-4

Goal:

- extend `MonitorSessionRuntime` so monitor mode can safely send local input without breaking existing monitor, tunnel, or flash ownership rules

Stages:

1. `P1-S1` Add failing unit tests for monitor input acceptance, rejection outside monitor ownership, and disconnect/error behavior.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Introduce runtime-side input state and a monitor-only send API in `MonitorSessionRuntime` and `MonitorSessionState`.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Implement line-ending policy handling and keep tunnel/flash paths behaviorally unchanged under regression tests.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- runtime exposes a monitor-only send path
- local sends succeed only while `SessionOwner.Monitor` is active
- local sends are rejected cleanly while owner is `None`, `Tunnel`, or `Flash`
- monitor/tunnel/flash regression tests still pass
- touched runtime code has >=80% unit test coverage

### Phase 2. Interactive Monitor UI

Dependency: Phase 1

Goal:

- add a practical line-oriented shell input surface to the monitor screen while preserving current owner-based UI behavior

Stages:

1. `P2-S1` Add failing UI tests for monitor input controls, owner-based enablement, and line-ending selection behavior.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Add monitor input controls to `UsbMonitorScreen` and wire them to runtime state and send intents.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Perform real-device validation against a serial shell, document operator-acknowledged ROM limitations, and close remaining UI-state gaps discovered during validation.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- monitor screen shows an input field, send action, and line-ending selector only as part of the monitor workflow
- send controls are enabled only while monitor mode owns the session
- send failures are visible in the UI and do not leave the screen in a misleading state
- real-device validation confirms local shell input reaches the board and board output remains visible
- touched UI and presenter/runtime seams have >=80% coverage for changed logic

---

## Cross-Phase Rules

- Keep `MonitorSessionRuntime` as the only serial-port authority. No composable, helper, or test-only shortcut may write directly to `SerialConnection` outside the runtime.
- Do not introduce a new session owner for interactive input. Input remains a capability of `SessionOwner.Monitor`.
- Do not expand scope into terminal emulation, ANSI parsing, cursor control, or per-keystroke streaming in this plan.
- Do not enable client-side local echo by default in this plan.
- Preserve current tunnel and flash semantics; any behavior change there requires explicit regression coverage in the same phase.
- Each stage must remain independently reviewable and small enough to revert or adjust without destabilizing unrelated monitor features.
- Each phase should stay within roughly 500 lines of production-code change, excluding tests where practical.

---

## TDD and Coverage Strategy

TDD expectation:

- write or extend failing unit/UI tests before runtime-state changes, send-policy logic, and UI enablement changes
- keep fake serial connections as the primary seam for send-path testing
- add regression tests for monitor output append behavior while local input is present

Coverage target:

- >=80% coverage for touched runtime and UI state logic in each phase
- prioritize unit coverage over flaky OEM instrumentation when both can prove the same decision logic

Preferred validation commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon :app:testDebugUnitTest
.\gradlew.bat --no-daemon :app:assembleDebug
.\gradlew.bat --no-daemon :app:assembleDebugAndroidTest
```

Real-device validation expectations:

- validate on the connected Android phone against an attached board that exposes a serial shell
- confirm that entering a command and pressing `Send` results in board-visible behavior and appended output
- confirm that the same controls are disabled while tunnel owns the session
- capture brief validation notes under `docs/` after implementation closes

---

## Dependency Notes

- Phase 1 depends on the current monitor/tunnel/flash runtime already being stable enough to extend without redesign.
- Phase 2 depends on Phase 1 because UI enablement must derive from runtime truth rather than duplicated local conditions.
- Real-device validation must happen after the UI is wired, not before, because the proposal explicitly rejects direct shell writes outside the runtime.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan implements interactive input as a monitor-mode capability, exactly matching the proposal
- the plan preserves `MonitorSessionRuntime` as the only write authority to the serial connection
- the plan stays line-oriented and explicitly excludes terminal-emulator scope
- the plan treats OEM instrumentation as secondary evidence and keeps unit-first TDD as the main confidence path
- the phase/stage split keeps each stage below the requested code-size threshold and each phase below the requested phase-size threshold
