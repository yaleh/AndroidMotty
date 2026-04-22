# Proposal: Monitor Prototype Fidelity Closure

**Status:** Reviewed Draft  
**Date:** 2026-04-20  
**Scope:** strict prototype-driven closure for the `monitor` page, including iconography, bottom CTA anchoring, terminal footer parity, and browser-vs-emulator validation workflow

## Background

The repository already has a broader mobile-alignment proposal in [proposal-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-mobile-frontend-alignment.md) and its execution plan in [005-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/005-mobile-frontend-alignment.md). That work established the preview baseline, dark shell, compact device panel direction, and a denser `monitor` layout.

However, the latest real visual comparison between:

- [prototype-monitor-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/prototype-monitor-current.png)
- [preview-monitor-stage2.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/preview-monitor-stage2.png)
- [emulator-monitor-stage2.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/emulator-monitor-stage2.png)

shows that `monitor` still fails a strict prototype-fidelity review in several visible areas:

- the Android implementation does not yet use the prototype's icon-led language for device, permission, refresh, tabs, and send action
- the page-level `Connect` CTA is visually near the tabs, but it is not implemented as a stable bottom action zone anchored above navigation
- the line-ending control in [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt) still reads as a generic Compose button rather than the prototype's terminal chip
- the send action exists as `TX`, but it is not represented as the prototype's compact send icon action
- the current Android visual evidence is captured from an empty-device runtime state, while the prototype reference is an optimistic connected sample, which creates repeated comparison noise

The current shell and page structure relevant to this work lives in:

- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt)
- [TaskChrome.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskChrome.kt)
- [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt)
- [UsbMonitorScreenTest.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/androidTest/java/com/example/androidmotty/usb/UsbMonitorScreenTest.kt)
- [TaskDestinationScaffoldTest.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/androidTest/java/com/example/androidmotty/app/TaskDestinationScaffoldTest.kt)
- [preview/mobile/app.js](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/app.js)
- [preview/mobile/styles.css](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/styles.css)

The user requirement for this scope is explicit: prototype design must be executed decisively, and visual comparison in browser mobile mode and emulator must remain a hard gate.

## Goals

Primary goals:

1. make the Android `monitor` page materially match the current prototype's visual hierarchy
2. replace text-led affordances in `monitor` with the prototype's icon-led operational language where feasible
3. anchor the primary `Connect`/`Disconnect` CTA as a stable bottom action above tabs rather than a scroll-flow button
4. reshape the terminal footer so line-ending and send affordances visually match the prototype
5. establish a deterministic prototype-parity review state so browser and emulator comparisons do not depend only on live empty-device runtime conditions

Secondary goals:

1. preserve real runtime behavior and session ownership boundaries while improving visual fidelity
2. keep the preview and Android implementations close enough that browser review remains predictive
3. document any remaining differences that are forced by runtime or platform constraints rather than design drift

Non-goals:

- redesigning `tunnel`, `flash`, or `settings` in this focused follow-up
- changing `MonitorSessionRuntime` behavior contracts beyond what is required for visual review state injection
- replacing Compose-native controls with a custom rendering system across the entire app

## Current Gaps

### 1. Iconography Gap

The prototype monitor screen uses icons to encode operational meaning:

- a device icon at the left edge of the top panel
- a status icon beside permission state
- an icon-led refresh affordance
- icon-first bottom tabs
- a send icon in the terminal footer

The Android implementation currently relies on text and simple glyph placeholders:

- selector arrows are rendered as literal `v`
- permission status is represented by styled text with a simple circle treatment
- refresh is still a text button
- bottom navigation is text-first
- the terminal action is still a labeled button

This makes the screen feel like Compose business UI rather than the prototype's device console.

### 2. Bottom CTA Anchoring Gap

The prototype shows the large `CONNECT` action as a stable bottom action zone above the tab bar. In the current Android implementation, the primary button appears in the page flow inside [TaskPageFrame](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskChrome.kt), which means:

- it is visually separated from the tab bar by page spacing rather than action-zone layout
- it remains coupled to content height and scroll treatment
- it does not read as a persistent task action

### 3. Terminal Footer Chrome Gap

The prototype footer is one compact terminal-control strip:

- left prompt symbol
- muted placeholder/input region
- one line-ending chip
- one send icon button

The current footer in [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt) is structurally closer than before, but still exposes generic button affordances:

- the line-ending control is an `OutlinedButton`
- the send affordance is a text-labeled `Button`
- control sizes and shapes still reflect standard Material form widgets

### 4. Comparison-State Gap

The prototype reference screen is not an empty disconnected state. It shows:

- a selected device
- granted permission
- populated monitor logs
- a visible send affordance in a ready-looking footer

The current emulator evidence often reflects a legitimate runtime empty state. That is useful for behavior validation, but not sufficient for design parity closure. The project needs a deterministic visual-review state for Android and preview so strict visual comparison does not repeatedly stall on state mismatches instead of UI mismatches.

## Proposed Design

### 1. Add A Dedicated Monitor Action Zone

Refactor the task shell so `monitor` can provide a dedicated bottom action area above tabs. The large `Connect`/`Disconnect` control should live in that action zone rather than inside the scrollable content column.

Design rules:

- the bottom action zone is fixed above the bottom tab bar
- `monitor` owns the zone while other routes may leave it empty or provide their own route-specific action treatment later
- the scrollable content region ends above the action zone
- the bottom action zone uses the same prototype-led spacing and width constraints in preview and Android

This closes the largest remaining hierarchy mismatch.

### 2. Introduce Explicit Monitor Iconography

Add route-local iconography for the `monitor` screen, plus the minimum shared tab iconography needed to make the bottom shell read like the prototype:

- top panel device icon
- permission status icon
- refresh icon button
- icon-based selector chevrons
- send icon button
- icon-first bottom nav for `monitor`, `tunnel`, `flash`, and `settings`, without reopening non-monitor page content design

The implementation may use Compose Material icons if they are visually tuned to the shell token system, or custom vector assets if the built-in set cannot approximate the prototype closely enough.

### 3. Rebuild The Terminal Footer As Shell Chrome, Not Form Controls

The line-ending control should be rendered as a compact terminal chip with one visible mode label at a time, not as a generic outline button. The send action should be rendered as an icon action at the far right of the footer. The input region should keep runtime functionality but visually read as part of terminal chrome rather than as a standard form field.

Required rules:

- the footer remains a single horizontal control strip
- the line-ending control exposes current mode only
- the send action remains available and testable through semantics even if visually icon-only
- the footer preserves disabled and locked states without layout jump

### 4. Add A Deterministic Prototype-Parity Review State

Add a visual-review state for `monitor` in both preview and Android debug validation. This state should emulate the connected sample shown in the prototype without pretending to be production runtime completion.

The review state may be driven by:

- preview fixture data for the browser baseline
- debug-only route arguments or local fake state injection for Android screenshots/tests

Constraints:

- production runtime ownership and USB behavior remain untouched
- the review state must be clearly documented as visual-validation infrastructure
- the review state must not become the default production launch path
- real empty/error states must still remain test-covered

### 5. Extend The Review Workflow For Dual-State Evidence

The current review workflow should be extended so `monitor` captures both:

1. real runtime state evidence
2. prototype-parity fixture evidence

This prevents visual review from conflating state mismatch with component mismatch. It also gives the architect review a stable artifact set for closure.

## Tradeoffs

### Benefits

- gives the `monitor` page a credible path to strict prototype closure instead of open-ended refinement
- separates visual-fidelity work from runtime-state variability
- reduces the remaining "generic Material app" feel on the most visible route
- provides sharper acceptance gates than the broader `005` plan

### Costs

- introduces more route-specific shell behavior than the current generic task scaffold
- adds debug/review-only state infrastructure that must be documented carefully to avoid confusion
- may require new icon dependencies or assets
- increases test surface across shell layout, semantics, and review fixtures

### Alternatives Considered

1. Continue iterative tweaks under `005` without a focused proposal.
   - Rejected because the remaining issues are now concentrated and architectural: action-zone ownership, iconography policy, and review-state strategy all need explicit alignment.

2. Accept runtime empty-state screenshots as sufficient for final comparison.
   - Rejected because this blocks strict prototype closure on state mismatch rather than UI mismatch.

3. Push all remaining differences into "intentional deviation" notes.
   - Rejected because the current gaps are still user-visible fidelity misses, not proven platform constraints.

## Risks

1. **Shell complexity risk**
   - A dedicated monitor action zone could over-specialize the scaffold if not isolated cleanly.
   - Mitigation: keep the action zone route-owned and optional rather than branching the entire scaffold implementation.

2. **Accessibility and semantics risk**
   - Icon-only controls can reduce testability and accessibility if labels are not preserved.
   - Mitigation: require semantic labels and Compose tests for icon affordances.

3. **Review-state confusion risk**
   - A prototype-parity fixture could be mistaken for real runtime behavior.
   - Mitigation: keep it debug/review-only and document it in review workflow notes.

4. **Prototype drift risk**
   - The localhost prototype may still evolve.
   - Mitigation: record the exact artifact/date used for comparison and keep browser review mandatory before closure.

5. **Scaffold fragmentation risk**
   - A `monitor`-specific bottom action zone could accidentally fork the task scaffold into route-by-route layout branches.
   - Mitigation: expose one optional route-owned action slot from the scaffold rather than duplicating shell structure.

## Architect Review Notes

- This proposal is intentionally narrower than [proposal-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-mobile-frontend-alignment.md): it does not reopen the broader shell strategy, only the unresolved fidelity gap on `monitor`.
- The proposal is compatible with [005-mobile-frontend-alignment.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/005-mobile-frontend-alignment.md), but it treats the remaining `monitor` drift as still-open work rather than "intentional deviation."
- The implementation path must prefer one optional action-slot extension to [TaskDestinationScaffold](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) over route-specific scaffold forks.
- The prototype-parity review state is acceptable only as debug/review infrastructure. It must not alter production startup behavior or hide real runtime empty/error-state regressions.

## Recommendation

Approve a focused follow-up initiative for `monitor` prototype fidelity closure, implemented as a new narrow plan that:

- preserves the broader `005` direction
- treats current `monitor` gaps as unresolved architectural work rather than cosmetic polish
- requires TDD plus browser/emulator visual comparison at each phase gate
- commits to explicit closure of iconography, action-zone anchoring, terminal footer chrome, and prototype-parity review state
