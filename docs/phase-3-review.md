# Phase 3 Review

Date: 2026-04-17
Plan: `docs/plans/001-android-client.md`
Proposal: `docs/proposals/proposal-android-client.md`

## Validation

- `.\gradlew.bat --no-daemon :app:testDebugUnitTest` passed with the tunnel client, session runtime, and artifact-download contract tests included.
- `.\gradlew.bat --no-daemon :app:assembleDebug` passed after integrating tunnel UI and runtime wiring into the Android app shell.
- Live MOTTY contract probing against `http://192.168.3.246:8765` confirmed:
  - project metadata remains available at `/api/projects`
  - browser client tunnel mode still targets `/tunnel`
  - browser flash mode downloads firmware from `/firmware/{projectId}/{file}` and flash parameters from `/sdk/flash_para/{chip}`
- Real-device validation completed on Android device `23013PC75G` over wireless ADB endpoint `192.168.31.185:41501`:
  - debug APK installed successfully
  - project screen rendered with the configured base URL `http://192.168.3.246:8765`
  - monitor screen rendered USB device `VID:PID 6790:29987`
  - after tapping `Open tunnel`, the device UI reported `State: Tunneling` and `Owner: Tunnel`
  - USB permission state on the tunnel screen reported `Permission granted: true`

## Implemented

- `P3-S1` implemented:
  - added `TunnelClient` / `TunnelConnection` / `TunnelEvent` seams
  - added `OkHttpTunnelClient` with contract tests for URL conversion, event mapping, and binary send behavior
- `P3-S2` implemented:
  - `MonitorSessionRuntime` now owns monitor versus tunnel session transitions explicitly through `SessionOwner`
  - tunnel mode bridges serial bytes to WebSocket and WebSocket bytes back to serial
  - reconnect behavior is scoped to tunnel ownership and covered by runtime tests
  - tunnel bridge internals were corrected to use structured concurrency so session cancellation actually tears down bridge jobs
- `P3-S3` implemented at the app/UI layer:
  - monitor screen now exposes tunnel controls and owner/state reporting
  - app shell wires configured base URL plus tunnel client into the monitor runtime
  - failure state is surfaced through existing runtime error messaging

## Architect Check

- The plan requirement that serial-port ownership have exactly one runtime authority remains satisfied: `MonitorSessionRuntime` is still the sole owner of monitor versus tunnel transitions.
- UI does not bypass runtime seams. The composable only dispatches intents such as connect monitor, connect tunnel, refresh, and disconnect.
- Tunnel cancellation is now structurally tied to the session job rather than leaking detached bridge coroutines, which closes a real correctness gap discovered during Phase 3 TDD.
- Phase 3 is architecturally aligned with the proposal: the app reuses the existing `/tunnel` service boundary instead of inventing a second mobile-only transport.

## Gaps

- Flash orchestration and artifact consumption are not complete in this phase; they move into Phase 4.
