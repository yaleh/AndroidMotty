# Interactive Monitor Review

Date: 2026-04-18
Plan: `docs/plans/002-interactive-monitor.md`
Proposal: `docs/proposals/proposal-interactive-monitor.md`

## Validation

- `.\gradlew.bat --no-daemon clean :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest` passed.
- Runtime TDD coverage was extended first for:
  - monitor-owned send success
  - rejection outside `SessionOwner.Monitor`
  - line-ending payload handling for `None`, `LF`, and `CRLF`
- UI TDD coverage was extended first for:
  - monitor input controls rendered on the monitor screen
  - enablement only while monitor mode owns the session
  - flash section hidden from the dedicated flash block while monitor owns the session
- Real-device validation completed on Android device `23013PC75G` over wireless ADB endpoint `10.64.241.193:42075`.
- Real-device `uiautomator dump` verification confirmed the live `USB Monitor` screen includes:
  - `Interactive Monitor`
  - `Shell input`
  - `Line ending: CRLF`
  - `No line ending`
  - `LF`
  - `CRLF`
  - `Send`
  - `Monitor Log`
- The same live screen dump also showed appended board output:
  - shell prompt text `bouffalolab />`
  - command failure text `AT: command not found`
- That device evidence confirms local monitor input reached the serial shell and board output continued appending in the existing monitor log.

## Implemented

- `P1-S1` to `P1-S3` implemented:
  - `MonitorSessionRuntime` gained a monitor-only local send path
  - line-ending policy is modeled as runtime state via `MonitorLineEnding`
  - send eligibility and last send error are modeled in `MonitorSessionState`
  - tunnel and flash paths explicitly clear monitor-input capability and error state
- `P2-S1` to `P2-S3` implemented:
  - `UsbMonitorScreen` now exposes `Shell input`, line-ending controls, and `Send`
  - UI enablement derives from runtime truth through `canSendMonitorInput`
  - send failures surface through `lastMonitorSendError`
  - monitor screen uses a scrollable column so the interactive section remains available on device
  - the dedicated flash section is hidden while monitor ownership is active to reduce workflow interference during shell use

## ROM Limits

- This MIUI/HyperOS device blocks ADB/UIAutomator input injection with `INJECT_EVENTS` restrictions.
- Because of that ROM behavior, unattended tap/scroll execution from the host is not reliable for end-to-end monitor interaction.
- The practical workaround in this phase was:
  - keep decision logic under unit/UI TDD
  - use operator-assisted navigation on device
  - verify the rendered result and shell output through live `uiautomator dump`

## Architect Check

- The proposal constraint that `MonitorSessionRuntime` remain the only serial write authority is still satisfied.
- Interactive input was implemented as a capability of `SessionOwner.Monitor`, not as a new owner and not as a second runtime.
- UI enablement is runtime-derived rather than reimplemented in the composable, so tunnel/flash ownership cannot legitimately send local shell input.
- Scope stayed inside the approved boundary:
  - line-oriented sending only
  - configurable line endings
  - append-only output rendering
  - no terminal emulation, ANSI parsing, cursor control, or client-side local echo
- Real-device evidence now exists for the core product claim in the proposal: the Android monitor can both observe serial output and send local shell commands to the board.

## Residual Gaps

- Full unattended instrumentation remains blocked by OEM input-injection restrictions on this phone.
- The device card still remains visible during monitor ownership, so device-level `Open monitor` / `Open tunnel` / flash entry buttons are still present above the interactive section even though the dedicated flash section is hidden.
- That remaining UI detail does not block the approved interactive-monitor scope, but it is the next cleanup candidate if the monitor screen needs stronger mode-specific simplification later.
