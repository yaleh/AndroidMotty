# Proposal: Task Page UI Interaction Fixes

**Status:** Reviewed Draft  
**Date:** 2026-04-25  
**Scope:** repair `monitor`, `tunnel`, and `flash` task-page interaction and density defects that remain after `015-task-surface-density-and-interaction-repair`

## Background

The current Android task surfaces already reflect the broader density and action-hierarchy work from:

- [proposal-task-surface-density-and-interaction-repair.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-task-surface-density-and-interaction-repair.md)
- [015-task-surface-density-and-interaction-repair.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/015-task-surface-density-and-interaction-repair.md)
- [proposal-flash-task-information-architecture-cleanup.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-flash-task-information-architecture-cleanup.md)
- [proposal-service-endpoint-default-and-history.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-service-endpoint-default-and-history.md)

Fresh emulator review on 2026-04-25 still shows several concrete UI and interaction defects in production surfaces:

- [monitor-runtime3.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/2026-04-25-emulator/monitor-runtime3.png)
- [monitor-prototype.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/2026-04-25-emulator/monitor-prototype.png)
- [tunnel-runtime3.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/2026-04-25-emulator/tunnel-runtime3.png)
- [tunnel-prototype.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/2026-04-25-emulator/tunnel-prototype.png)
- [flash-runtime3.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/2026-04-25-emulator/flash-runtime3.png)
- [flash-prototype.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/artifacts/ui-review/2026-04-25-emulator/flash-prototype.png)

Relevant implementation points:

- [TaskChrome.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskChrome.kt)
- [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt)
- [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt)
- [ServiceConfig.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/config/ServiceConfig.kt)

The remaining defects are narrower than the earlier task-surface rewrite:

1. `monitor`, `tunnel`, and `flash` still expose baud as free-form text entry rather than a constrained common-baud selector.
2. `tunnel` and `flash` still render endpoint context with a visible `Service endpoint` title even though the card itself remains useful.
3. `monitor` still scrolls at the full task-page level because [`TaskPageFrame`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskChrome.kt:51) applies `verticalScroll` to the whole page.
4. `monitor` still gives `Clear` a dedicated row above console content instead of grouping it with the line-ending control in the input area.

The user has also explicitly confirmed two constraints for this follow-up:

- keep the endpoint card on `tunnel` and `flash`
- keep the default endpoint as `http://localhost`

## Goals

Primary goals:

1. replace free-form baud entry with a dropdown of common baud rates on `monitor`, `tunnel`, and `flash`
2. keep endpoint context visible on `tunnel` and `flash` while removing the redundant `Service endpoint` title text
3. make only the monitor terminal output independently scrollable; task controls outside the terminal must stay fixed in place
4. move `Clear` into the monitor input-side control area so it no longer consumes a dedicated row

Secondary goals:

1. preserve the current bottom CTA and tab-shell hierarchy while fixing monitor scrolling behavior
2. keep task-local baud ownership and read-only locking during active ownership intact
3. preserve endpoint editing access and current default-endpoint semantics

Non-goals:

- changing the built-in default endpoint away from `http://localhost`
- removing the endpoint card from `tunnel` or `flash`
- redesigning flash project/package information architecture beyond the affected surfaces
- changing serial ownership semantics in `MonitorSessionRuntime`
- introducing new routes, dialogs, or advanced settings flows for baud

## Problem Statement

### 1. Baud Is Editable As Arbitrary Text Instead Of A Constrained Task Control

The current implementations use `OutlinedTextField` for baud:

- [`MonitorBaudField`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt:376)
- [`CompactBaudField`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt:515)

That creates three concrete problems:

- the UI does not match the expected control type for a small fixed set of common baud rates
- users can type arbitrary values, including temporary invalid intermediate states
- the field visually reads like low-level editing rather than fast operational selection

This is not only a stylistic defect. It weakens input constraints for a high-frequency operational control.

### 2. Tunnel And Flash Endpoint Context Still Spend Copy On A Redundant Title

[`EndpointContextPanel`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt:611) still renders:

- endpoint icon
- `Service endpoint` title text
- endpoint value
- settings action

The card itself remains valuable because it keeps environment context and endpoint editing reachable. The user has confirmed it must remain. The remaining drift is the extra title copy, which adds height and repeated labeling without adding information when the endpoint value is already visible in the same small card.

### 3. Monitor Scroll Ownership Is Attached To The Whole Page, Not The Terminal

[`TaskPageFrame`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskChrome.kt:51) applies `verticalScroll(rememberScrollState())` to the entire task page. `UsbMonitorScreen` places the device header, console surface, and primary CTA inside that container.

As a result, once terminal output grows, the monitor page scroll interaction belongs to the whole surface rather than to the console body itself. That is the wrong ownership boundary for an interactive terminal task:

- the device/permission header should remain stable
- the input controls should remain stable
- the bottom primary action should remain in its dedicated shell area
- only the console output region should absorb overflow and scrolling

### 4. Monitor Clear Action Still Wastes Vertical Space

[`MonitorConsolePanel`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt:407) currently renders a top row that is only used by `Clear`, then a separate footer row for input, line ending, and send.

This creates unnecessary panel height and pushes actual terminal content downward. The user direction is more appropriate:

- reserve the extra row near the input controls for small console actions
- place `Clear` next to `Line Ending`
- keep room for future input-related controls

## Proposed Design

### 1. Replace Baud Text Fields With A Shared Common-Baud Selector

Across `monitor`, `tunnel`, and `flash`, replace the current free-form `OutlinedTextField` baud inputs with a shared selector pattern that presents a curated set of common baud rates, for example:

- `9600`
- `115200`
- `230400`
- `460800`
- `921600`
- `2000000`

Rules:

- the control remains visible directly in the main task surface
- the selected baud remains task-local per page
- the selector becomes read-only while the owning task is active, matching the existing locking intent
- existing project- or package-derived baud initialization on `flash` still seeds the selected option
- if the seeded baud is not in the common preset list, the selector must still represent that current value rather than silently coercing it to a different preset

The proposal does not require a free-form fallback field in this phase. The reviewed requirement is to prefer the common operational set as the primary control.

### 2. Keep Endpoint Cards But Remove The Title Label

For `tunnel` and `flash`:

- keep the compact endpoint card
- keep the endpoint value text
- keep the endpoint icon and edit/settings affordance
- remove the visible `Service endpoint` title label from the card body

This preserves context while reducing redundant copy and card height. The endpoint value itself becomes the primary textual content.

### 3. Move Scroll Ownership Into The Monitor Console Output Region

Refactor monitor layout so that:

- the monitor route no longer relies on whole-page scrolling for normal monitor use
- the device panel remains fixed above the console
- the console output area becomes the only vertically scrollable region for log overflow
- the input row remains attached to the console surface rather than scrolling away with long output

This should be done by introducing a bounded monitor-specific layout rather than by removing page scrolling from every task surface. `flash` still needs page-level scrolling for package and artifact content, so the scroll-boundary repair must be scoped to `monitor`.

### 4. Recompose Monitor Console Footer Around Input Actions

Restructure the monitor console surface into:

1. scrollable output region
2. input field row
3. compact action row beneath input for line-ending mode, clear-history, and future input-side controls

Or, if the resulting layout is cleaner at target phone width:

1. scrollable output region
2. input row
3. same-width compact control row with `Line Ending` and `Clear`

The essential rule is that `Clear` no longer owns a dedicated top row above console output.

### 5. Preserve Existing Endpoint Default Semantics

No proposal change is made to:

- [`ServiceConfig.DEFAULT_BASE_URL`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/config/ServiceConfig.kt)
- startup fallback behavior established by [proposal-service-endpoint-default-and-history.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-service-endpoint-default-and-history.md)

`http://localhost` remains the built-in default. This follow-up only adjusts task-page presentation, not endpoint policy.

## Tradeoffs

### Option A: Keep Free-Form Baud Editing

Pros:

- allows arbitrary baud values without extra UI flow
- minimal code churn

Cons:

- weaker input constraints
- worse affordance for the common case
- visually mismatched with the intended mobile control model

Recommended decision: reject for this phase.

### Option B: Keep Endpoint Card But Remove Only The Title Text

Pros:

- preserves context and endpoint edit affordance
- reduces card noise without removing useful information
- aligns with the user-confirmed boundary

Cons:

- endpoint value must carry more of the card's identity alone

Recommended decision: accept.

### Option C: Solve Monitor Overflow By Keeping Whole-Page Scroll

Pros:

- cheaper implementation
- little structural refactoring

Cons:

- terminal overflow still displaces device controls
- interactive monitor ergonomics remain wrong
- shell-fixed CTA intent is undermined by page-level motion

Recommended decision: reject.

## Risks

1. a dropdown-only baud selector may omit a rare baud rate that some advanced device needs
2. changing monitor scroll ownership could create nested-scroll bugs or clipped console height if the layout bounds are not explicit
3. moving `Clear` may reduce discoverability if the control row becomes too dense
4. removing endpoint title text could make the card ambiguous if icon, value, and edit affordance do not remain visually coherent
5. refactoring monitor layout could regress tests that currently assume whole-page structure
6. a project- or package-derived non-preset baud could become unselectable if the selector model only supports fixed known values

## Mitigations

- define and document the supported common-baud set in tests and UI copy assumptions
- add Compose tests for baud selector presence and disabled state while active
- add state coverage for non-preset seeded baud values so the selector model preserves current values safely
- add Compose tests for monitor console semantics and bounded scroll ownership
- keep the endpoint icon and endpoint value together so the card still reads as endpoint context
- add targeted tests for `Clear` and line-ending control presence in the new footer layout

## Acceptance Direction

This proposal should be considered successful only when all of the following are true:

- `monitor`, `tunnel`, and `flash` each expose baud as a common-rate dropdown rather than a free-form text field
- active task ownership still locks baud editing
- `tunnel` and `flash` still show endpoint context cards, but those cards no longer render the visible title text `Service endpoint`
- `monitor` terminal overflow scrolls inside the terminal output region instead of dragging the whole task page
- `monitor` no longer gives `Clear` a dedicated row above terminal content
- `http://localhost` remains the default effective endpoint behavior unless changed by a separate future proposal
