# ADR: Task-Oriented UI And Interaction Design For Android MOTTY

**Status:** Proposed  
**Date:** 2026-04-19

## Context

`AndroidMotty` is an operational device tool, not a content app and not a generic workbench.

The UI historically mixed `monitor`, `tunnel`, and `flash` into one operational surface. That created several problems:

- screen structure followed implementation history instead of user tasks
- serial settings such as device and baud were easy to accidentally globalize
- task boundaries between monitor, tunnel, and flash became ambiguous
- the UI could imply users may switch tasks freely while a serial owner is active
- device selection, permission, baud, and session status appeared repeatedly without forming a coherent reusable interaction model

Relevant design sources:

- [proposal-task-oriented-ui.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-task-oriented-ui.md)
- [task-oriented-ui-prototype-serial-target.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-serial-target.md)
- [task-oriented-ui-prototype-monitor.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-monitor.md)
- [task-oriented-ui-prototype-tunnel.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-tunnel.md)
- [task-oriented-ui-prototype-flash.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-flash.md)

## Decision

The app adopts a task-oriented UI architecture with explicit UI and interaction constraints.

### 1. Top-Level Information Architecture

- Top-level tasks are `monitor`, `tunnel`, and `flash`.
- No separate `home` or `workbench` route is introduced.
- `config` exists only for missing or broken configuration.
- When configuration is valid, the app defaults to `monitor`.

### 2. Task Boundaries

- Each task page owns one primary job.
- Primary actions for monitor, tunnel, and flash must not be mixed on one page.
- Project and artifact selection belongs to `flash`.
- Service endpoint editing belongs to settings semantics, not to the main operating path.

### 3. Reuse Boundary For Serial UI

- Device discovery, selection, and serial-parameter presentation may be reused as component structure.
- Selected-device state must remain task-local.
- Baud and other serial parameters must remain task-local.
- Shared serial UI must not become a cross-page state container.

### 4. Shared Component Pattern

The app may use a reusable `Serial Target` component.

That component is responsible for:

- the selected serial device
- task-local serial settings such as baud
- whether the current task has locked those settings
- whether the current serial target is in an error or warning condition

That component is not responsible for:

- `connect`
- `disconnect`
- `retry`
- `cancel`
- any action that changes runtime ownership

Those actions remain owned by the enclosing task page:

- `Open monitor`
- `Start tunnel`
- `Start flash`
- `Disconnect`
- `Cancel`

### 5. `Serial Target` Layout And Interaction Constraints

- Device and baud share one compact row where feasible on mobile.
- The state row reserves a fixed height even when empty.
- Normal-state telemetry such as `Owner Tunnel`, `USB Ready`, or `Perm Granted` is not shown.
- The state row is reserved for lock, warning, reconnecting, and error text.
- When a session becomes active, the component keeps the same layout and switches device/baud controls into non-editable state.
- The component must not replace the configuration block with a different session-status panel after connection.

### 6. State-Driven Editability

- Whether serial target settings are editable is derived from runtime ownership and connection state.
- While a task owns an active session, device selection and baud editing become read-only.
- When the session is idle, disconnected, or otherwise released, those settings become editable again.
- When errors occur, the selected device and baud remain visible in place and the state row carries the error.

### 7. Navigation And Ownership

- While any serial task owns the session, cross-task navigation is blocked.
- The UI does not need to repeat raw owner metadata everywhere to explain that rule.
- Ownership is primarily expressed through:
  - blocked task switching
  - locked task-local controls
  - explicit task-local actions owned by the active page

### 8. Runtime Authority

- `MonitorSessionRuntime` remains the single source of truth for serial ownership and transport transitions.
- UI consumes runtime state but must not invent a second ownership model.

## Design Principles

### 1. Tasks Over Implementation History

Page structure should reflect what users are trying to do, not how the codebase evolved.

### 2. Component Reuse Is Not State Sharing

Reusable presentation structure is allowed. Cross-task selection scope is not.

### 3. Actions Belong To Task Context

Task actions must remain within their task pages.

Examples:

- `Open monitor` belongs to `monitor`
- `Start tunnel` belongs to `tunnel`
- `Start flash` belongs to `flash`

The shared serial-target component must not introduce a second action surface.

### 4. Normal-State Information Must Be Sparse

System facts that do not affect the current decision should not permanently occupy UI space.

Normal-state permission and ownership text is typically noise. Error and lock states are not.

### 5. Compact And Stable Layout Wins

This app benefits from dense, tool-like layout.

- reduce vertical waste
- keep working areas large
- avoid layout jumps during state transitions
- use a fixed-height state row to stabilize nearby controls and logs

### 6. Locking Is Better Than Replacement

Once a session starts, the same serial-target block should remain visible with the same values, but in read-only form.

That makes it clear which target and baud are actually in use.

### 7. Runtime Truth Must Stay Singular

UI should derive availability, locking, and visibility from runtime owner state rather than duplicate its own transport rules.

## Design Process Notes

The serial-target component design was refined through a sequence of reductions:

1. Extract the hard constraints from the proposal:
   - task-oriented navigation
   - no globalized serial state
   - task-local actions
   - runtime-owned locking
2. Identify incorrect directions:
   - shared component acting as a session controller
   - `connect` and `disconnect` inside the shared component
   - excessive normal-state telemetry
   - swapping the config block for a separate connected-state panel
3. Reduce the shared component to the minimum useful job:
   - selected device
   - baud
   - lock/error state
4. Compress the information model further:
   - remove normal-state owner, USB-ready, and permission rows
   - reserve `State` for warnings and errors only
5. Improve layout stability:
   - place device and baud on one row
   - keep the state row height fixed
   - preserve layout when locked, switching only to read-only controls

This process converged from "reusable device card" toward "reusable task-local serial target block" and then toward a stricter "preflight values plus anomaly state" model.

## Consequences

Positive consequences:

- top-level task boundaries become clearer
- serial-target UI can be reused across monitor, tunnel, and flash
- active-session UI becomes more stable and predictable
- redundant state text is removed from normal operation
- the risk of accidental global serial settings is reduced

Costs and constraints:

- each task page must still own its own primary actions
- the shared serial-target component requires strict state modeling
- some low-level runtime facts are intentionally hidden in normal state
- future contributors must resist pushing new actions into the shared component

## Implementation Guidance

Future implementations should satisfy these checks:

- no `connect`, `disconnect`, `start`, or `cancel` actions inside the shared serial-target component
- selected device and baud appear on the same row where feasible
- the state row keeps fixed height
- when active, the component stays in the same layout and becomes read-only
- normal-state `owner`, `permission granted`, and `USB ready` text is not rendered
- abnormal states use the single state row
- task-switch locking is derived from runtime ownership
- task pages must not reintroduce mixed primary actions from other tasks
