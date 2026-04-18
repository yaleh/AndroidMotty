# Proposal: Interactive Local Monitor for Android MOTTY

**Status:** Reviewed Draft  
**Date:** 2026-04-18  
**Scope:** Android USB monitor local input, serial-shell interaction, monitor/tunnel/flash session ownership  
**Repository Context:** The current Android client already implements project discovery, USB serial monitor output, tunnel bridging, and BL61X flashing. Relevant files are `app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt`, `app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt`, `app/src/main/java/com/example/androidmotty/usb/UsbSerialModels.kt`, and `app/src/test/java/com/example/androidmotty/usb/MonitorSessionRuntimeTest.kt`.

---

## Background

The current Android MOTTY client can already:

- discover USB serial devices and request permission
- open a local monitor session and stream serial output into the UI
- bridge the serial session to the remote MOTTY `/tunnel` WebSocket
- take exclusive ownership of the serial session for flashing

That architecture is visible in the current code:

- `MonitorSessionRuntime` is the single owner of serial-port lifecycle and mode transitions.
- `SerialConnection` already exposes `write(bytes: ByteArray)`, so transport support for outbound serial data exists.
- `UsbMonitorScreen` renders logs and action buttons, but does not expose any input control for sending local shell commands.
- `MonitorSessionState` stores log output only; it has no model for local send eligibility, line-ending policy, or send failure reporting.

The resulting product gap is narrow but important: when a connected board exposes a shell over the serial port, the Android app can observe output but cannot interact with it locally. The user must switch to another tool for input, which breaks the purpose of having a native USB monitor on the phone.

This is not a proposal to add a new terminal subsystem independent of the existing monitor runtime. The existing runtime already owns the serial connection and already supports writes. The missing feature is a controlled, testable local-input path layered onto monitor mode without violating the existing tunnel/flash ownership rules.

---

## Goals

This proposal aims to add a local interactive monitor experience that:

1. lets the user send text input to the currently opened USB monitor session
2. preserves `MonitorSessionRuntime` as the only authority for serial-port ownership
3. prevents local input while tunnel or flash owns the serial connection
4. supports practical shell interaction patterns, including configurable line endings
5. remains testable with unit-first coverage and limited device-specific UI validation

Non-goals:

- implementing a full VT100/ANSI terminal emulator
- supporting simultaneous local input and remote tunnel ownership
- changing the MOTTY server API or `/tunnel` contract
- introducing a second serial runtime outside `MonitorSessionRuntime`
- solving clipboard/paste history, terminal search, or advanced terminal UX in the first iteration

---

## Design

## 1. Keep Session Ownership Centralized

The feature must extend the existing ownership model rather than bypass it.

Current ownership states are `None`, `Monitor`, `Tunnel`, and `Flash` in `UsbSerialModels.kt`. The proposal keeps those states unchanged. Local interactive input is not a new owner; it is an ability available only while `SessionOwner.Monitor` is active.

This constraint matters because the runtime already coordinates:

- passive serial reads in monitor mode
- bidirectional serial/WebSocket forwarding in tunnel mode
- flashing handoff and cancellation

If local input were implemented as a separate component writing directly to `SerialConnection`, it would race with tunnel and flash flows and would undermine the current runtime boundary.

## 2. Add an Explicit Local-Input Command Path

`MonitorSessionRuntime` should expose a monitor-only command API such as:

- send raw text bytes to the active monitor connection
- optionally append a selected line ending before sending
- reject sends when no active monitor session exists

The runtime should remain the only code allowed to call `SerialConnection.write(...)` for local monitor input.

Expected behavior:

- while `owner == Monitor`, the runtime may accept local input
- while `owner == Tunnel` or `owner == Flash`, local input controls are disabled and sends are rejected
- if the monitor session disconnects mid-send, the runtime reports a coherent error rather than silently dropping the command

## 3. Model Input Behavior in State, Not in the Composable

The current `MonitorSessionState` models output logs and status, but not interactive input behavior.

The proposal adds monitor-input state to the runtime boundary, for example:

- selected line ending mode: none / `\n` / `\r\n`
- last send error or send status
- whether the current state can accept monitor input

The exact field names can be decided during implementation, but the architectural rule is fixed: the composable should not invent transport behavior on its own. The UI may manage transient text-entry draft state locally, but send policy and send eligibility must derive from runtime state.

An additional constraint is required: the UI must never expose an enabled send action unless runtime state proves there is an active monitor-owned session. This preserves the existing architecture where composables dispatch intents and the runtime owns transport truth.

## 4. Favor Line-Oriented Interaction First

The first implementation should optimize for board shells that accept line-oriented commands:

- single-line or compact multi-line text field
- explicit `Send` action
- configurable line ending appended on send

This is intentionally narrower than a fully interactive terminal keyboard bridge. It covers the dominant shell use case with much lower complexity and avoids overcommitting to terminal emulation that the current UI and test infrastructure do not support.

If future work requires per-keystroke interactive control, that should be proposed separately after line-based interaction proves stable.

## 5. Output Rendering Should Remain Append-Only for the First Cut

The current monitor log is a plain append-only list of decoded serial output strings. That design is simplistic, but it is already integrated with monitor/tunnel/flash validation.

The interactive-monitor change should not simultaneously attempt to redesign output parsing into a full terminal buffer. The first cut should keep:

- append-only output display
- monitor input sent as outbound commands
- no default local echo, because client-side echo can duplicate device output and confuse shell prompts unless it is introduced later as an explicit opt-in behavior

This keeps the feature isolated and avoids coupling basic shell input to a terminal-rendering rewrite.

---

## Tradeoffs

## Option A: Add line-oriented local input to the existing monitor runtime

Pros:

- reuses the existing serial runtime and ownership model
- small enough to fit the current architecture cleanly
- satisfies the immediate board-shell use case
- remains unit-testable with fake serial connections

Cons:

- does not provide a full terminal experience
- output rendering remains coarse for prompts and ANSI sequences

Conclusion: recommended.

## Option B: Build a full terminal emulator now

Pros:

- richer long-term UX
- could better handle prompts, escape sequences, and cursor motion

Cons:

- significantly larger scope than the current product gap
- likely requires replacing the existing append-only output model
- much harder to validate on the current MIUI/HyperOS test device

Conclusion: reject for this iteration.

## Option C: Allow direct UI writes outside the runtime

Pros:

- superficially simpler to implement

Cons:

- violates the current ownership architecture
- risks writes during tunnel or flash sessions
- makes testing and failure handling inconsistent

Conclusion: reject.

---

## Risks

## 1. Concurrency bugs between monitor reads and local writes

The runtime currently assumes monitor mode is read-dominant. Adding local writes introduces a second I/O path in the same mode.

Mitigation:

- keep all writes behind `MonitorSessionRuntime`
- cover send success, send rejection, and disconnect-during-send with unit tests
- avoid launching ad hoc UI-owned serial jobs

## 2. UX ambiguity around shell enter behavior

Different boards expect different line endings.

Mitigation:

- expose an explicit line-ending selector
- default to a conservative shell-friendly option
- keep the choice visible in the UI rather than hidden in code

## 3. False expectation of terminal-emulator parity

Users may infer that interactive input implies full terminal support.

Mitigation:

- document the feature as interactive serial monitor input, not terminal emulation
- keep scope to line-oriented command sending in the first phase

## 4. OEM instrumentation instability

This repository has already observed MIUI/HyperOS restrictions around instrumentation activity launch and injected input events.

Mitigation:

- keep the primary confidence path in unit tests around runtime behavior
- use targeted UI/device validation for the monitor input surface
- do not make the proposal depend on fully unattended system-dialog automation

---

## Architect Review Result

The proposal direction is accepted, but only with these constraints made explicit:

1. Interactive input must remain a monitor-mode capability, not a new session owner and not a separate runtime.
2. The send path must stay inside `MonitorSessionRuntime`; the composable may collect text and dispatch an intent, but it must not write to `SerialConnection` directly.
3. UI enablement must be derived from runtime ownership so that tunnel and flash sessions cannot accidentally receive local shell input.
4. The first implementation must stay line-oriented and append-only. Terminal emulation, ANSI parsing, cursor control, and keyboard-stream mode are out of scope.
5. Local echo must not be enabled by default in the first cut, because the current append-only output model cannot reliably distinguish echoed commands from device-originated serial output.

With those constraints, the feature is architecturally compatible with the existing Android MOTTY client.

---

## Conclusion

The repository should add interactive local monitor support by extending the existing monitor runtime, not by introducing a separate terminal subsystem. The correct architectural move is to treat local input as a monitor-mode capability layered onto `MonitorSessionRuntime`, with UI controls that remain disabled outside monitor ownership.

This proposal keeps the current serial ownership model intact, addresses the actual user-facing gap, and avoids conflating "send shell commands" with "build a full terminal emulator."
