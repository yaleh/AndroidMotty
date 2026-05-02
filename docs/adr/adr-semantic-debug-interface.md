# ADR: Semantic Debug Interface For Android MOTTY

**Status:** Accepted  
**Date:** 2026-05-02

## Context

Android MOTTY is an operational tool that connects to embedded boards over USB serial. Validating and debugging the app on a real device requires controlling app state (routing, connection, serial input) and observing output without a desktop debugger attached.

The naive approach is `adb shell input tap/swipe` with hardcoded coordinates. This is fragile, OEM-dependent, and produces no meaningful failure diagnostics. It also cannot be used in automated scripts without constant coordinate maintenance.

The app has a clear internal architecture that can support semantic debug control:

- `MonitorSessionRuntime` is the single owner of serial state and transport transitions
- `AppShell` owns route construction and session-level wiring
- `MainActivity` is the single activity entry point
- Android's intent system (`am start`, `am broadcast`) provides an existing, secure external control channel

The question is how to connect external debug control to internal architecture without weakening runtime boundaries, without expanding the production attack surface, and without building a parallel control plane that diverges from the real UI path.

Relevant prior work:

- `docs/debug-and-test-strategy.md`: establishes the priority order from unit tests down to raw taps
- `docs/proposals/proposal-semantic-debug-entrypoints.md`: the initial design for debug entry points (reviewed)
- `docs/proposals/proposal-debug-interface-enhancement.md`: extension adding `clear`, `connect_and_send`, and monitor log observability (reviewed 2026-05-02)
- Plans `003-semantic-debug-entrypoints.md` and `023-debug-interface-enhancement.md`

## Decision

The app uses a semantic debug interface with the following structure and constraints.

### 1. All Debug Interface Components Are Contained To Debug Builds

- The debug broadcast receiver (`DebugCommandReceiver`) is declared only in `app/src/debug/AndroidManifest.xml`, not in the main manifest.
- The debug deep link (`androidmotty://debug/launch`) is declared only in the debug manifest.
- Debug-build-only source files reside in `app/src/debug/java/`.
- The release APK must not export any receiver, activity filter, or service introduced by the debug interface.
- This is a hard constraint. Any future debug interface extension must be verified to not affect the release manifest.

### 2. The External Protocol Is Android Intents, Not A Custom Channel

The external control surface uses standard Android mechanisms:

- `adb shell am broadcast -a com.example.androidmotty.debug.SET_ROUTE` for stateful debug actions
- `adb shell am broadcast -a com.example.androidmotty.debug.DUMP_STATE` for state observation
- `adb shell am start --es debug_route <route>` for direct launch
- `androidmotty://debug/launch?route=<route>` as an alternative launch deep link

This choice reuses the security model Android already provides for inter-app communication. It requires no custom socket, no HTTP server, and no background service. The protocol is inspectable and scriptable with standard ADB tooling.

Custom channels (TCP sockets, content providers, file-based IPC) are rejected. They introduce lifecycle complexity, permission gaps, and background-process requirements that are disproportionate to the debug use case.

### 3. The Receiver Is A Relay, Not A Command Processor

`DebugCommandReceiver` performs one job: convert a received broadcast into a `startActivity` call that forwards all debug extras to `MainActivity`. It does not:

- access `MonitorSessionRuntime`
- call any serial write or state-transition API
- make routing decisions
- read or write any shared state directly

This keeps the receiver thin and avoids the problem of broadcast receivers operating on objects whose lifecycle they do not own. All debug action logic lives in `AppShell`, where session runtime, navigation, and composition lifecycle are all available together.

### 4. AppShell Is The Sole Debug-Command Consumer

Debug actions are processed in `AppShell`'s `LaunchedEffect` blocks, keyed on `debugLaunchRequest` fields (including `debugNonce`). This means:

- debug actions go through the same coroutine scope and state-read seams as user-initiated actions
- debug actions are automatically cancelled and re-evaluated when the Composable recomposes
- debug actions cannot race with UI-initiated actions in a different coroutine context
- there is no second routing or action dispatch path

`MainActivity.onCreate` and `onNewIntent` parse the intent into a `DebugLaunchRequest` value object and pass it into `AppShell`. They do not act on it themselves.

### 5. Debug Actions Must Not Bypass MonitorSessionRuntime

Debug commands that control serial state — connect, send, clear — must call the same public methods of `MonitorSessionRuntime` that the UI calls:

- `runtime.connectMonitor(device, baudRate)`
- `runtime.sendMonitorInput(text)`
- `runtime.clearMonitorHistory()`
- `runtime.setMonitorLineEnding(lineEnding)`

Direct writes to `SerialConnection`, direct mutations of `MonitorSessionState`, or direct invocation of internal runtime methods are forbidden. Session ownership rules enforced by `MonitorSessionRuntime` apply equally to debug commands and user interactions.

### 6. The Action Set Is An Explicit Allowlist

`DebugLaunchRequest.parse()` accepts only a named, enumerated set of `monitorAction` values. Unknown or unrecognized values are dropped at parse time and silently ignored. The current allowlist is:

- `connect`: connect to the target device at the given baud rate
- `send`: set line ending and send a text command (requires monitor to already be connected)
- `connect_and_send`: connect if not yet connected, wait up to 5 seconds for `canSendMonitorInput`, then send
- `clear`: clear monitor history

New actions must be added to the allowlist explicitly with a named case in the `when` block. Unstructured command-string execution is rejected.

### 7. Observability Uses A Push Model Via DebugDiagnostics

`DebugDiagnostics` is a true `object` singleton that accumulates an observable snapshot of app state. `AppShell` pushes state into it via `LaunchedEffect` on each state change:

```kotlin
LaunchedEffect(runtimeState.logs) {
    DebugDiagnostics.updateMonitorLogs(runtimeState.logs)
}
```

`DebugCommandReceiver` reads from this snapshot when `DUMP_STATE` arrives. It never holds a reference to `MonitorSessionRuntime` or any Composable-lifecycle object.

This pattern is chosen over:

- **Global runtime reference (rejected)**: `MonitorSessionRuntime` is created inside `AppShell`'s `remember(...)` and is not an Application singleton. A global mutable reference would misrepresent its lifecycle and introduce teardown risks in tests.
- **Re-routing dump through Activity (rejected)**: requires the Activity to be in the foreground at dump time; background dumps would silently fail.

The push model means `DUMP_STATE` always reads a snapshot of the most recently pushed state. If `AppShell` has not yet composed (e.g., during Activity cold start), the snapshot may be empty; `dumpState()` reports `monitorLogLines=0` so the caller can detect and retry.

### 8. Debug Deep Links Cover Navigation Only

The deep link scheme `androidmotty://debug/launch` maps to route navigation and optional base URL override. It does not carry:

- `monitorAction` payloads
- `monitorCommand` strings
- baud or port parameters

Complex stateful actions (connect, send) use `am broadcast SET_ROUTE` with the full extra set, not deep links. Deep links are appropriate for single-gesture navigation (open the monitor screen at a given base URL); they are not appropriate as a general debug transport.

### 9. Nonce Is The Re-Trigger Mechanism For LaunchedEffect

`LaunchedEffect` in Compose does not re-run when its keys remain unchanged between recompositions. When the same debug action (same action type, same command) needs to be sent multiple times in succession, the caller must change `debug_nonce` to a new unique value on each call.

`debug_nonce` is not optional for repeated actions. The standard pattern is:

```bash
--es debug_nonce "$(date +%s%N)"
```

This is a protocol constraint, not an implementation accident. Adding state-mutation on identical key values to work around this would break Compose's composition semantics.

## Design Principles

### 1. Debug Control Flows Through The Same Seams As User Control

The debug interface is not a backdoor. It reaches the same runtime state transitions through the same method calls as user interactions. This ensures debug-mode behavior and production behavior remain consistent.

### 2. Minimal Surface, Maximum Scriptability

The interface exposes the smallest set of actions needed to replace coordinate-based debugging with semantic control. It does not aspire to become a general remote-control API.

### 3. Containment Is Non-Negotiable

Debug capabilities must not exist in production builds. The cost of a release surface expansion (security, privacy, unexpected behavior in the field) far exceeds the cost of maintaining the debug/release boundary.

### 4. Observability Is Pulled From Cached State, Not From Live Objects

The Receiver cannot safely hold references to objects whose lifecycle it does not control. State to be observed is pushed into a stable cache (`DebugDiagnostics`) by the component that owns the lifecycle, and the Receiver reads from that cache.

### 5. The Action Allowlist Grows Deliberately

Adding a new debug action requires an explicit allowlist entry in `DebugLaunchRequest.parse()` and a named branch in `AppShell`'s `LaunchedEffect`. Catch-all or unstructured command execution is a design anti-pattern for this interface.

## Consequences

Positive:

- debug scripts can drive route setup, serial connection, and command send without coordinate tapping
- JSON payloads and other special-character commands pass correctly as Intent extras (no shell escaping at the application boundary)
- runtime boundaries remain enforced for debug-initiated actions
- the release build surface is unchanged
- the debug interface is inspectable and auditable at the source level without running the app

Costs and constraints:

- every new debug capability must go through the allowlist and `AppShell` LaunchedEffect; there is no shortcut
- `DUMP_STATE` reflects the last pushed snapshot, not guaranteed real-time state; callers must account for a potential cold-start window
- the nonce discipline requires callers to manage uniqueness; forgetting it causes silent no-ops
- the relay pattern (Receiver → Activity → AppShell) adds one hop compared to a direct receiver that calls runtime methods; this is intentional and must not be "optimized away"

## Implementation Guidance

Future debug interface work must satisfy these checks:

- no new exported components in the main manifest; debug extras and receivers go in `app/src/debug/`
- `DebugCommandReceiver` contains only relay logic; action logic belongs in `AppShell`
- all serial-state actions call `MonitorSessionRuntime` public methods; no internal runtime methods or direct serial writes
- new `monitorAction` values are added to the `takeIf` allowlist in `DebugLaunchRequest.parse()` before use
- `DebugDiagnostics` remains the single observability sink; no second cache or global runtime reference
- release build verification: `./gradlew assembleRelease` followed by `aapt dump xmltree app-release.apk AndroidManifest.xml` must show no exported debug receivers or debug deep links
