# Proposal: Tunnel And Flash Prototype Fidelity Closure

**Status:** Reviewed Draft  
**Date:** 2026-04-21  
**Scope:** strict prototype-driven redesign of the `tunnel` and `flash` task pages, including deterministic review states, task-specific information architecture, fixed bottom primary actions, compact selector controls, and browser/emulator visual validation

## Background

The project already has a task-oriented UI architecture in [proposal-task-oriented-ui.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-task-oriented-ui.md) and [004-task-oriented-ui.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/004-task-oriented-ui.md). The broader mobile visual system is documented in [proposal-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-mobile-frontend-alignment.md) and [005-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/005-mobile-frontend-alignment.md). The `monitor` page then received its own focused fidelity initiative in [proposal-monitor-prototype-fidelity.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-monitor-prototype-fidelity.md) and [006-monitor-prototype-fidelity.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/006-monitor-prototype-fidelity.md).

That sequence improved the shell and moved `monitor` much closer to the mobile prototype. The remaining product problem is now concentrated on the peer task pages:

- `tunnel` exists as a route, but it still reads as a generic Compose form rather than the prototype's bridge supervision surface.
- `flash` exists as a route, but it still reads as a project card plus button stack rather than the prototype's guided flashing task.
- both pages lack deterministic prototype-parity review states, so emulator screenshots currently show legitimate live empty states instead of the prototype's selected-device, ready-to-execute design states.

Recent visual comparison used these artifacts:

- [mobile-home.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/mobile-home.png) as the current Tunnel prototype reference
- [mobile-flash.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/mobile-flash.png) as the current Flash prototype reference
- [emulator-tunnel-latest.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/emulator-tunnel-latest.png) as the archived Android Tunnel evidence that motivated this proposal
- [emulator-flash-latest.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/emulator-flash-latest.png) as the archived Android Flash evidence that motivated this proposal
- [task-oriented-ui-prototype-tunnel.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-tunnel.md) and [task-oriented-ui-prototype-flash.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/task-oriented-ui-prototype-flash.md) as the ASCII information-architecture references

The current implementation lives primarily in:

- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt)
- [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt)
- [TaskChrome.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskChrome.kt)
- [preview/mobile/index.html](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/index.html)
- [preview/mobile/app.js](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/app.js)
- [preview/mobile/styles.css](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/styles.css)

The user direction for this scope is explicit: execute the prototype design decisively. The plan should not dilute the prototype into optional polish or explain major page-structure drift as acceptable.

One clarification is necessary at the proposal layer: [005-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/005-mobile-frontend-alignment.md) and [mobile-frontend-alignment-review.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/mobile-frontend-alignment-review.md) recorded meaningful shell progress and earlier page-split progress, but that history is not sufficient to claim strict prototype closure for `tunnel` and `flash`. This proposal explicitly reopens those two routes as still-incomplete fidelity work while preserving the earlier shell, route, and ownership decisions as dependencies.

## Goals

Primary goals:

1. make `tunnel` and `flash` materially match their current prototype screenshots and ASCII task references
2. add deterministic prototype-parity review states for `tunnel` and `flash` so strict visual comparison is not blocked by live empty-device state
3. move `Start tunnel` and `Start flash` into the fixed bottom action zone above task navigation
4. replace generic card/form/button stacks with task-specific compact selector, status, log, artifact, progress, and result regions
5. keep all task behavior compatible with `MonitorSessionRuntime` ownership rules and task-local selected-device state
6. require fresh browser and emulator evidence before any phase can be called complete

Secondary goals:

1. make `tunnel` and `flash` feel like peer operational tools beside the improved `monitor` page
2. reduce repeated explanatory copy and normal-state telemetry that adds height without improving execution confidence
3. keep the repository preview aligned with Android so browser review remains predictive
4. make residual deviations explicit and evidence-backed rather than implicit

Non-goals:

- changing `MonitorSessionRuntime` ownership semantics
- reintroducing a generic `projects`, `home`, or `workbench` route
- making device selection global across `monitor`, `tunnel`, and `flash`
- treating prototype fixture states as production runtime success
- reopening the `monitor` closure plan except for shared shell or component reuse needed by `tunnel` and `flash`

## Current Gaps

### 1. Review-State Gap

`monitor` has deterministic prototype review-state plumbing. `tunnel` and `flash` do not.

Current `tunnel` and `flash` launches in [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) feed directly from live `runtimeState`. That is correct for production, but insufficient for strict visual review. The latest emulator screenshots show empty-device states:

- no USB serial device
- disabled primary action
- no selected endpoint/project details
- no realistic tunnel status, bridge log, artifact list, progress, or result surface

The prototype references show optimistic ready states. Without deterministic review states, visual review repeatedly conflates state mismatch with UI mismatch.

The same precision problem exists in the repository preview. [preview/mobile/index.html](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/index.html) currently defines one canonical `tunnel` state and one canonical `flash` state, rather than the explicit runtime/prototype state pair that `monitor` already uses. Browser review is therefore also underspecified for these routes.

### 2. Tunnel Information-Architecture Gap

The Tunnel prototype is structured as:

1. compact serial target region
2. endpoint selector region
3. retry/endpoint action row
4. tunnel status block
5. bridge log block
6. ownership/lock explanatory state
7. no monitor shell input or flash controls

The current [TunnelTaskPage](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt) is structured as:

1. `TaskHero`
2. generic `Serial target` card
3. `MetricRow` chips
4. device selector or no-device paragraph
5. `OutlinedTextField` baud form control
6. generic `Tunnel link` card
7. inbound/outbound chips
8. full-width `Start tunnel`, `Disconnect tunnel`, and `Refresh USB devices` buttons

This is functionally reasonable, but visually wrong. It reads as a settings form, not as a bridge supervision tool.

### 3. Flash Information-Architecture Gap

The Flash prototype is structured as:

1. compact serial target region
2. project selector
3. artifact summary and erase mode
4. cancel/details action row
5. progress block
6. result/error block
7. ownership/lock explanatory state
8. project selection inside flash, not as app home

The current [FlashTaskPage](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt) is structured as:

1. `TaskHero`
2. generic `Serial target` card
3. project summary chip inside serial card
4. generic `Project readiness` card
5. large project selection card
6. optional progress lines inside the same card
7. optional error line inside the same card
8. full-width `Start flash`, `Cancel flash`, and `Refresh USB devices` buttons

This underplays the risk and specificity of flashing. The prototype makes firmware artifacts, erase mode, progress, and result first-class task surfaces; the current page treats them as appended text inside a generic readiness card.

### 4. CTA Hierarchy Gap

The improved shell already supports an optional fixed `bottomAction` in `TaskDestinationScaffold`. `monitor` uses that slot. `tunnel` and `flash` do not.

As a result:

- `Start tunnel` and `Start flash` remain scroll-flow card buttons
- primary and secondary actions appear in the same vertical button stack
- the page does not match the prototype's bottom execution action hierarchy
- disabled empty-state CTAs consume space inside task content instead of occupying a stable action region

This is a shared issue between `tunnel` and `flash` and should be corrected before fine styling.

### 5. Control-Type And Density Gap

The prototypes are icon-led and selector-led:

- device and baud appear as compact selector fields
- endpoint and project appear as compact selectors
- refresh/retry/cancel/details are smaller operational controls
- status, logs, artifacts, progress, and result are dense content regions

The current implementation uses:

- large rounded cards
- large `SelectableDeviceCard` rows
- `OutlinedTextField` for baud
- full-width buttons for repeated operations
- explanatory paragraphs in normal state

This creates excess vertical weight and makes the pages feel less like a focused device console.

## Proposed Design

### 1. Add Tunnel And Flash Prototype Review States

Introduce deterministic visual-review states for both task pages.

Tunnel review state should include:

- selected USB serial target matching the prototype's compact device identity style
- baud value in the selector row
- configured endpoint
- permission granted or equivalent ready marker
- tunnel status such as socket connected and serial reconnecting
- bridge log entries
- route-owned bottom action copy matching the prototype target state

Flash review state should include:

- selected USB serial target
- selected project, board, and chip
- artifact file list
- erase mode
- progress phase, percent, and detail
- result/error block
- route-owned bottom action copy matching the prototype target state

Constraints:

- review states are debug/review-only
- production runtime remains live-state driven
- review states must not fake actual USB ownership, tunnel connectivity, or flash completion
- runtime empty/error states remain available and tested separately

### 2. Move Tunnel And Flash Primary Actions To The Shell Action Zone

Use the existing `TaskDestinationScaffold.bottomAction` model for `tunnel` and `flash`.

Rules:

- `Start tunnel` belongs in the fixed action zone for Tunnel
- `Start flash` belongs in the fixed action zone for Flash
- the action remains disabled when production prerequisites are not met
- secondary actions such as retry, disconnect, cancel, details, and refresh remain task-local but become compact controls inside the page body
- the scrollable content should not include a second competing primary CTA

This aligns `tunnel` and `flash` with the improved `monitor` hierarchy and the prototype screenshots.

### 3. Rebuild Tunnel As A Bridge Supervision Surface

The `tunnel` page should stop using the generic two-card form pattern as its primary layout.

Target structure:

1. compact serial target strip
2. endpoint selector strip
3. compact retry/endpoint controls
4. `Tunnel status` block
5. `Bridge log` block
6. locked/owner explanation only when it affects the user

Detailed rules:

- show selected device and baud as compact selector fields, not stacked form rows
- show endpoint as an operational target, not hidden inside generic diagnostics
- show socket and serial states as named status lines
- show last error only in the status region
- show bridge events as a log surface
- do not show monitor shell input or flash controls
- reduce or remove explanatory prose in normal ready states

### 4. Rebuild Flash As A Guided Firmware Task

The `flash` page should stop using the generic readiness-card pattern as its primary layout.

Target structure:

1. compact serial target strip
2. project selector
3. artifact summary and erase mode row
4. compact cancel/details controls
5. `Progress` block
6. `Result / error` block

Detailed rules:

- project selection appears as a compact selector, not a large list card when one project is selected
- artifacts are visible as concrete files or summarized with a drill-in path
- erase mode is visible before execution
- progress is its own stable region, not incidental text
- result/error is its own stable region
- `Cancel` remains available when flashing owns the session
- the task should feel guided and high-confidence because flashing is the highest-risk workflow

### 5. Tighten Shared Task Components Without Regressing Monitor

Shared component work is allowed only where it helps `tunnel` and `flash` match the prototype without weakening `monitor`.

Likely shared pieces:

- compact task selector field
- compact serial target panel
- small icon action row
- task status block
- task log/result block
- route-owned bottom action helpers

Rules:

- do not reintroduce global selected-device state
- do not fork the entire scaffold per route
- do not make every page use the exact same generic card if the prototype gives the task a different structure
- preserve semantic labels and testability for icon-led controls

### 6. Keep Browser Preview And Android Evidence In Lockstep

Update the repository-owned preview so `tunnel` and `flash` can be inspected in both runtime and prototype states. Each implementation phase must capture:

- browser preview evidence in mobile viewport
- Android emulator evidence for the same route/state
- side-by-side notes against the current prototype screenshot and ASCII reference

The review process must distinguish:

- state mismatch
- component mismatch
- layout mismatch
- copy mismatch
- runtime/platform constraint

## Architect Review Result

This proposal is accepted with the following constraints:

1. It must inherit the route boundaries, task-local state rules, and ownership constraints already accepted in [proposal-task-oriented-ui.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-task-oriented-ui.md) and [004-task-oriented-ui.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/004-task-oriented-ui.md).
2. It must inherit the repository-owned preview and shell direction already established by [proposal-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-mobile-frontend-alignment.md), [005-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/005-mobile-frontend-alignment.md), [proposal-monitor-prototype-fidelity.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-monitor-prototype-fidelity.md), and [006-monitor-prototype-fidelity.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/006-monitor-prototype-fidelity.md).
3. It must explicitly treat the current `tunnel` and `flash` closure state as still open for strict prototype fidelity, even though earlier review notes recorded broader page-level alignment progress.
4. It must add deterministic runtime/prototype review-state pairs to both preview and Android validation paths before claiming visual closure.
5. It must keep review states debug-only and review-only. They cannot become default production behavior and cannot be used to fake real USB permission, tunnel transport success, or completed flashing.
6. It must move route-primary actions into the shared `bottomAction` slot rather than introducing route-specific scaffold forks.
7. It must preserve task-local selected-device, endpoint, and project semantics. No global execution scope may be introduced to simplify the visuals.
8. It must preserve explicit tunnel and flash safety affordances. Compact layouts may not hide disconnect, cancel, lock, error, progress, or result surfaces.
9. Shared component reuse is acceptable only at the primitive level. If a shared card would erase meaningful route-specific structure, the route-specific structure wins.
10. `monitor` must stay in the regression surface for any shared shell or task-chrome changes triggered by this work.

With those constraints, the proposal is coherent and necessary. Current evidence shows unresolved route-specific fidelity drift that should not remain folded into the historical `005` completion record.

## Tradeoffs

### Benefits

- gives `tunnel` and `flash` the same strict closure path that `monitor` received
- prevents broad mobile-alignment work from being treated as sufficient when visible page drift remains
- makes visual review deterministic instead of dependent on live USB/project state
- improves operator confidence for tunnel supervision and firmware flashing
- reduces generic Material form feel across the two remaining task pages

### Costs

- adds review-state infrastructure for two more routes
- requires route-specific layout work instead of only reusing generic cards
- expands preview and instrumentation tests
- may require additional compact components and icon treatments
- creates more visual evidence to capture per phase

### Alternatives Considered

1. Continue polishing `tunnel` and `flash` under the broad `005` plan.
   - Rejected because the current drift is too concrete and visible. The pages need a focused closure path, not another generic alignment pass.

2. Only add prototype review states and defer layout changes.
   - Rejected because deterministic state alone will make the mismatch clearer but will not fix the wrong information architecture.

3. Only restyle current cards and buttons.
   - Rejected because the main problem is structure and action hierarchy, not surface styling.

4. Use the prototype screenshots as exact production behavior.
   - Rejected because prototype state is visual validation data. Runtime ownership, USB permission, tunnel lifecycle, and flash execution must remain production-driven.

## Risks

1. **Review-state confusion risk**
   - Prototype fixture data could be mistaken for real device, tunnel, or flash success.
   - Mitigation: keep fixture paths debug/review-only and label review artifacts clearly.

2. **Runtime safety risk**
   - Flash visual changes could hide important prerequisites or cancellation affordances.
   - Mitigation: keep flash progress, result/error, and cancel semantics explicit and tested.

3. **Scaffold fragmentation risk**
   - Adding bottom actions for more routes could tempt per-route scaffold forks.
   - Mitigation: use the existing optional `bottomAction` slot and route-owned content.

4. **Shared-component overreach risk**
   - A common card could erase task-specific semantics and recreate the current generic form look.
   - Mitigation: share primitives, not whole page structures.

5. **Evidence drift risk**
   - Browser preview and Android could diverge again if evidence capture is not mandatory.
   - Mitigation: require paired browser and emulator evidence at every phase gate.

6. **Monitor regression risk**
   - Shared task chrome changes could unintentionally degrade the improved `monitor` page.
   - Mitigation: keep monitor tests and screenshots in the regression suite for shared component changes.

## Recommendation

Approve a focused `tunnel` and `flash` prototype-fidelity initiative that:

- treats the current prototype screenshots and ASCII references as hard visual targets
- adds deterministic review states before claiming visual parity
- moves both pages to fixed bottom primary actions
- rebuilds Tunnel as a bridge supervision surface
- rebuilds Flash as a guided firmware task
- keeps production runtime behavior and ownership semantics intact
- requires strict browser/emulator evidence before closure
