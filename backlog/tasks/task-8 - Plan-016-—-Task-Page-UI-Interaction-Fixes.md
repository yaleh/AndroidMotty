---
id: TASK-8
title: Plan 016 — Task Page UI Interaction Fixes
status: To Do
assignee: []
created_date: '2026-05-07 06:33'
updated_date: '2026-05-07 06:45'
labels:
  - plan-016
dependencies: []
documentation:
  - docs/plans/016-task-page-ui-interaction-fixes.md
  - docs/proposals/proposal-task-page-ui-interaction-fixes.md
ordinal: 8000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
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
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
# Plan: Task Page UI Interaction Fixes

**Plan ID:** 016  
**Date:** 2026-04-25  
**Proposal:** `docs/proposals/proposal-task-page-ui-interaction-fixes.md`

---

## Phase Overview

### Phase 1. Shared Baud Selector Conversion

Dependency: `015-task-surface-density-and-interaction-repair`, `008-service-endpoint-default-and-history`

Goal:

- replace free-form baud text entry with a shared common-baud selector on `monitor`, `tunnel`, and `flash` while preserving current task-local state and active-owner locking

Stages:

1. `P1-S1` Add failing Compose and route-state tests that assert baud is exposed as a selector control rather than an editable text field on `monitor`, `tunnel`, and `flash`.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Introduce a shared selector model and UI component that renders the common preset list and preserves seeded non-preset baud values safely.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Replace existing baud text fields in [`UsbMonitorScreen.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt) and [`TaskPages.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt), keeping active-owner read-only behavior unchanged.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- `monitor`, `tunnel`, and `flash` no longer expose baud as a free-form text field
- the common preset list is visible through the selector interaction
- seeded baud from project or local package state remains representable even when not in the standard preset list
- active task ownership still disables baud changes
- touched selector and route-state logic has >=80% automated coverage

### Phase 2. Monitor Scroll Boundary And Footer Repair

Dependency: Phase 1

Goal:

- make monitor overflow belong to the terminal output region rather than the whole task page, and move `Clear` into the input-side control area

Stages:

1. `P2-S1` Add failing tests for monitor layout ownership: fixed preflight area, fixed input/control area, scrollable console body, and no dedicated top row that only contains `Clear`.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Refactor monitor page structure so the monitor route uses a bounded layout instead of inheriting whole-page scroll behavior from the generic task frame.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Recompose the monitor console footer so `Clear` sits with `Line Ending` in the input-side controls and the console body owns log overflow scrolling.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- long monitor output no longer drags the device panel or input controls with it
- only the monitor terminal output region scrolls for overflow in the normal task flow
- `Clear` no longer occupies a dedicated row above terminal content
- the new monitor footer leaves room for future input-related controls
- touched monitor UI logic has >=80% automated coverage

### Phase 3. Endpoint Card Copy Tightening And Final Validation

Dependency: Phase 2, `012-flash-task-information-architecture-cleanup`

Goal:

- preserve `tunnel` and `flash` endpoint cards while removing redundant title copy, and validate that endpoint-default policy remains unchanged

Stages:

1. `P3-S1` Add failing UI tests that assert `tunnel` and `flash` still render endpoint context and edit affordances, but no longer render visible `Service endpoint` title text.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Update endpoint-card rendering to remove title text without removing the endpoint value, icon, or edit/settings access path.
   - Scope limit: <=160 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Run final emulator validation and tighten proposal/plan-linked assertions that `http://localhost` remains the default endpoint policy and that the repaired task-page surfaces match the reviewed direction.
   - Scope limit: <=120 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- `tunnel` and `flash` still show endpoint cards
- the cards no longer render visible `Service endpoint` title copy
- endpoint value and edit affordance remain reachable and legible
- no code path in this plan changes `ServiceConfig.DEFAULT_BASE_URL` or the default endpoint policy
- touched endpoint presentation logic has >=80% automated coverage

---

## Cross-Phase Rules

- Keep `http://localhost` as the built-in default endpoint throughout this plan.
- Do not remove endpoint cards from `tunnel` or `flash`.
- Do not reintroduce global cross-route baud state while adding the shared selector component.
- Do not solve monitor overflow by removing page scrolling from unrelated routes such as `flash`.
- Preserve owner-driven read-only locking for baud selection during active monitor, tunnel, or flash ownership.
- Keep each stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines of planned production churn, excluding tests and fixtures where practical.
- Use TDD in every stage before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing UI tests first for selector affordance and disabled-state behavior
- write failing monitor-layout tests first for scroll-boundary ownership and console-footer composition
- write failing endpoint-card tests first for title removal while preserving endpoint context and edit affordance
- keep emulator validation mandatory before closure

Coverage target:

- >=80% coverage for all touched selector state, monitor layout, and endpoint presentation logic

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.usb.UsbMonitorScreenTest,com.example.androidmotty.app.TunnelTaskPageTest,com.example.androidmotty.app.FlashTaskPageTest"
```

Manual validation expectations:

1. install the latest debug build on the emulator and a physical device when available
2. verify `monitor`, `tunnel`, and `flash` expose baud through dropdown selection instead of free-form text entry
3. verify a seeded non-preset baud, if present in test state, remains visible and selectable rather than being coerced silently
4. verify monitor terminal overflow scrolls inside the terminal body while the device panel and input controls remain stable
5. verify `Clear` sits with the monitor input-side controls instead of occupying its own top row
6. verify `tunnel` and `flash` still show endpoint cards with endpoint value and edit action, but without visible `Service endpoint` title text
7. verify default endpoint behavior still resolves to `http://localhost` when no persisted override is present

---

## Dependency Notes

- Phase 1 lands first because selector semantics must be stable before downstream layout and review work can rely on the new control model.
- Phase 2 depends on Phase 1 because monitor footer and layout work should be done against the final baud-control affordance, not against a temporary text-field implementation.
- Phase 3 depends on Phase 2 because endpoint-card polish and final validation should be done after the larger interaction fixes have stabilized.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan preserves the user-confirmed endpoint-card boundary instead of removing endpoint context entirely
- the plan preserves the user-confirmed `http://localhost` default endpoint policy
- the plan scopes scroll-boundary repair to `monitor` so `flash` can keep page-level scrolling for long artifact content
- the plan explicitly covers non-preset seeded baud values so selector conversion does not lose valid runtime state
- the plan keeps implementation slices small enough for iterative TDD review
<!-- SECTION:PLAN:END -->
