# Proposal: UI Shell Consistency And Evidence Hygiene

**Status:** Reviewed Draft  
**Date:** 2026-04-22  
**Scope:** fix cross-screen shell inconsistencies and review-evidence drift across `monitor`, `tunnel`, `flash`, and `settings`, including safe system-bar layout, consistent endpoint visibility, predictable navigation, clearer selector affordances, monitor log clearing, and `.codex-artifacts` cleanup rules

## Background

The Android UI already went through several route-focused initiatives:

- [proposal-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-mobile-frontend-alignment.md) plus [005-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/005-mobile-frontend-alignment.md)
- [proposal-monitor-prototype-fidelity.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-monitor-prototype-fidelity.md) plus [006-monitor-prototype-fidelity.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/006-monitor-prototype-fidelity.md)
- [proposal-tunnel-flash-prototype-fidelity.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-tunnel-flash-prototype-fidelity.md) plus [007-tunnel-flash-prototype-fidelity.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/007-tunnel-flash-prototype-fidelity.md)
- [proposal-service-endpoint-default-and-history.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-service-endpoint-default-and-history.md) plus [008-service-endpoint-default-and-history.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/008-service-endpoint-default-and-history.md)

Those efforts improved visual density and task ownership, but the latest real-device and browser evidence show that some basic shell and interaction behaviors are still inconsistent enough to undermine usability and review credibility.

Fresh evidence captured on 2026-04-22 shows the current problems clearly:

- real device:
  - [2026-04-22-device-monitor-runtime-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-monitor-runtime-current.png)
  - [2026-04-22-device-tunnel-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-tunnel-prototype-current.png)
  - [2026-04-22-device-flash-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-flash-prototype-current.png)
  - [2026-04-22-device-settings-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-settings-current.png)
- browser preview:
  - [2026-04-22-preview-monitor-runtime-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-monitor-runtime-current.png)
  - [2026-04-22-preview-tunnel-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-tunnel-prototype-current.png)
  - [2026-04-22-preview-flash-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-flash-prototype-current.png)
  - [2026-04-22-preview-settings-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-settings-current.png)

The current implementation points relevant to this scope are:

- [MainActivity.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/MainActivity.kt)
- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt)
- [TaskChrome.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskChrome.kt)
- [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt)
- [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt)
- [MonitorSessionRuntime.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt)
- [mobile-ui-spec.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/mobile-ui-spec.md)

## Goals

Primary goals:

1. stop task content from rendering underneath the Android status bar while preserving edge-to-edge styling where intentional
2. make `settings` navigation predictable and visually aligned with the rest of the app
3. make endpoint visibility consistent across task pages so `tunnel` and `flash` do not imply different backend scopes
4. make Flash project selection behave like a real selector rather than a decorative field
5. give `monitor` users a clear way to clear accumulated console history without breaking session ownership semantics
6. reestablish `.codex-artifacts` as a trustworthy current-evidence directory instead of a pile of stale screenshots
7. keep browser preview and Android evidence aligned enough that preview review remains predictive

Secondary goals:

1. reduce user reliance on the system back button for primary navigation recovery
2. tighten the contract between visual review docs and the actual app shell behavior
3. make future evidence capture and artifact cleanup deterministic

Non-goals:

- redesigning the task-oriented route model introduced by `004-task-oriented-ui`
- replacing the current dark visual system
- converting task-local device, endpoint, or project state into global shared state
- adding new top-level routes
- changing flashing transport, tunnel ownership, or serial-session semantics

## Problem Statement

### 1. System-Bar Safety Is Broken

[MainActivity.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/MainActivity.kt) calls `enableEdgeToEdge()`, but [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) sets `contentWindowInsets = WindowInsets(0.dp)` in `TaskDestinationScaffold`, and [TaskChrome.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskChrome.kt) does not add top safe-area padding.

Result:

- the top of `monitor`, `tunnel`, `flash`, and `settings` is visibly obscured on device
- first-screen readability depends on wallpaper, status icon color, and OEM status-bar treatment
- review screenshots understate or distort the actual usable content area

This is not a polish issue. It is a basic layout safety defect.

### 2. Settings Navigation Is Inconsistent And Hard To Recover From

`settings` is listed in the shared task navigation visuals in [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt), but the actual `config` route is rendered by `ServiceConfigRoute` outside `TaskDestinationScaffold`.

Result:

- the user can enter `settings` from the bottom task bar, then lose that same task bar on the next screen
- there is no explicit top-level back affordance
- the only obvious escape path on device is the system back button
- browser preview and Android diverge: preview still shows tabs for `settings`, Android does not

This contradicts the product expectation created by the current tab model and makes the preview misleading.

### 3. Endpoint Visibility Is Inconsistent Between Tunnel And Flash

`TunnelTaskPage` includes an explicit endpoint surface through `TunnelEndpointPanel`, while `FlashTaskPage` does not expose the effective endpoint at comparable hierarchy.

Result:

- `tunnel` appears clearly tied to the configured server
- `flash` appears to operate without an explicit endpoint context
- users cannot verify at a glance that both tasks are pointed at the same backend
- review screenshots suggest an information-architecture split that is not part of the intended task model

The current mismatch is especially visible when comparing the 2026-04-22 device screenshots for Tunnel and Flash.

### 4. Flash Project Selection Affordance Is Misleading

`FlashProjectPanel` uses `CompactPanelField` with a chevron to display the selected project, but that field is not itself a real interactive selector. Project switching only appears in a different fallback layout when there is no selected project.

Result:

- the primary field looks tappable but is not
- users cannot predict how to change the project after one is selected
- the control violates the visual language established elsewhere in the app, where chevrons imply opening a selector

This is both a UX bug and a fidelity bug.

### 5. Monitor History Is Append-Only With No User Reset

`UsbMonitorScreen` exposes input, line-ending selection, and send action, but no clear-history control. `MonitorSessionRuntime` appends to `logs` and exposes no public clear-history action.

Result:

- long-lived monitoring sessions accumulate stale output indefinitely
- users cannot reset the console before a new action or experiment
- evidence capture for `monitor` becomes noisy and harder to compare phase to phase

The lack of a clear action is especially awkward because the UI already presents the console as a task-local operational surface.

### 6. Review Evidence Hygiene Has Broken Down

`.codex-artifacts` currently mixes:

- historical `phase*` captures
- `latest`
- `final`
- `current`
- XML dumps
- APKs and reverse-engineering byproducts

That is useful as an archive, but not as a current-review surface. On 2026-04-22 the directory still contained multiple stale screenshots that compete with the newly captured evidence.

Result:

- “current state” is ambiguous
- older review notes can point at obsolete screenshots and still look plausible
- architects and implementers waste time inferring which image should be trusted

## Proposed Design

### 1. Restore Safe Top Insets Across Android Screens

Adopt one consistent rule for Android route content:

- keep edge-to-edge enabled at the activity level
- restore safe content insets for route content and top hero/header regions
- ensure the first visible content block starts below the status bar on device

This should be handled centrally in shared shell/layout primitives, not patched ad hoc per page.

### 2. Reunify Settings With The Shared Shell Contract

Make `settings` follow one clear navigation contract in both Android and preview. The recommended option is:

- render `settings` inside the same shared scaffold family as the task pages
- keep the bottom tab bar visible when `settings` is open
- mark `settings` as selected in the shared nav
- keep `settings` content semantically distinct from execution pages

This proposal explicitly supersedes the stale exception in [mobile-ui-spec.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/mobile-ui-spec.md) that limits bottom task navigation to `monitor`, `tunnel`, and `flash` and allows Android settings to remain outside bottom task navigation. Those statements no longer match the user-visible navigation entry point and should be updated by the follow-on plan.

If architecture later rejects shared bottom tabs for `settings`, the code and preview must both switch together to a clearly documented alternative with an explicit top back action. The project should not keep the current split behavior.

### 3. Define A Shared Endpoint-Visibility Rule

Treat the configured service endpoint as environment context that must be visible wherever a task materially depends on it.

Recommended rule:

- `tunnel` shows the effective endpoint in its existing compact operational strip
- `flash` shows the same effective endpoint at comparable hierarchy and density
- label, truncation, and open/edit affordance rules should be shared where possible

This does not mean every page must duplicate the exact same card layout, but it does mean `flash` should stop hiding a critical environment dependency.

### 4. Replace Flash's Decorative Field With A Real Selector Interaction

Flash project selection should behave as an actual selector when a project is already chosen.

Acceptable implementations include:

- tapping the selector field opens a bottom sheet or dialog of available projects
- tapping the selector field expands an inline selector region

Rules:

- the field with a chevron must open something
- the selected project must remain visible when collapsed
- switching projects must remain task-local to `flash`
- project selection should not rely on a special “only when no project is selected” branch

### 5. Add A Task-Local Clear Action For Monitor Console Output

Add a clear-history action owned by `monitor`.

Rules:

- it clears visible monitor log history only
- it does not silently disconnect the serial session
- it does not clear unrelated tunnel or flash state
- it is available from the console surface itself, not buried in settings

This keeps the console useful for real work and produces cleaner evidence captures.

### 6. Establish Artifact Hygiene Rules For `.codex-artifacts`

Split artifact handling into two concepts:

1. current evidence
2. archived history

Recommended repository rule:

- current evidence uses dated names such as `YYYY-MM-DD-<surface>-<screen>-<state>-current.png`
- stale `phase*`, `latest`, and `final` screenshots should be moved into an archive subdirectory or removed once superseded
- prototype references and essential XML dumps may remain, but should not compete with current evidence naming
- review docs should cite the dated current evidence paths rather than loose `latest` aliases

This keeps review reproducible without pretending old artifacts are still current.

## Tradeoffs

### Option A — Shared Settings Shell With Bottom Tabs

Pros:

- matches current user expectation created by the visible tab entry point
- aligns Android with preview
- reduces navigation dead ends
- minimizes special-case route behavior

Cons:

- slightly blurs the historical distinction between task routes and configuration
- may require updating `mobile-ui-spec.md`, which currently still allows settings outside bottom tabs

### Option B — Standalone Settings Screen With Explicit Back

Pros:

- keeps configuration semantically separate from execution routes
- may preserve older intent behind `settings` not imitating task pages

Cons:

- requires removing the misleading bottom-tab expectation or reworking the entry affordance
- forces a second navigation model that preview and Android must both maintain
- does not address the current inconsistency by itself

Recommended decision: Option A.

### Option C — Leave `.codex-artifacts` As An Unstructured Working Folder

Pros:

- no migration effort

Cons:

- current evidence remains ambiguous
- review notes degrade over time
- later phases will continue to relitigate which screenshots matter

Recommended decision: reject.

## Risks

1. shared shell changes could regress `monitor`, `tunnel`, or `flash` spacing if inset handling is patched inconsistently
2. reintroducing `settings` into shared shell primitives could accidentally inherit execution-page affordances or copy that do not belong there
3. a Flash selector refactor could accidentally globalize project selection or break current `FlashTaskPage` state assumptions
4. a naive monitor clear action could erase logs needed for active flash/tunnel diagnostics if state boundaries are not respected
5. artifact cleanup could remove historically useful files if the project does not distinguish archive from deletion

## Mitigations

- keep shell/inset changes covered by shared scaffold and route-level UI tests
- require preview and Android settings behavior to match before closure
- keep Flash selector state local to the route and verify reselection in tests
- add explicit tests proving monitor clear affects only monitor-visible log history
- archive stale artifacts into a dedicated subdirectory when deletion would be risky

## Acceptance Direction

This proposal should be considered successful only when all of the following are true:

- real-device screenshots no longer show route content under the status bar
- Android and preview agree on `settings` navigation structure
- `flash` exposes endpoint context at a consistent hierarchy with `tunnel`
- Flash project selection behaves like a real selector
- `monitor` exposes a visible clear-history action that preserves session safety
- current evidence in `.codex-artifacts` is unambiguous and review docs can cite it directly
