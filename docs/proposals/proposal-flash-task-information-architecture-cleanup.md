# Proposal: Flash Task Information Architecture Cleanup

**Status:** Reviewed Draft  
**Date:** 2026-04-23  
**Scope:** simplify `flash` task selection and review flow, remove redundant endpoint rendering from `tunnel` and `flash`, default `flash` to the first available project, hide normal-state readiness banners, and make progress and firmware review information visible at the right hierarchy

## Background

The current Android `tunnel` and `flash` pages were shaped by earlier route-level work:

- [proposal-task-oriented-ui.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-task-oriented-ui.md) plus [004-task-oriented-ui.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/004-task-oriented-ui.md)
- [proposal-tunnel-flash-prototype-fidelity.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-tunnel-flash-prototype-fidelity.md) plus [007-tunnel-flash-prototype-fidelity.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/007-tunnel-flash-prototype-fidelity.md)
- [proposal-flash-package-download-and-firmware-contract.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-flash-package-download-and-firmware-contract.md) plus [009-flash-package-download-and-firmware-contract.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/009-flash-package-download-and-firmware-contract.md)
- [proposal-ui-shell-consistency-and-evidence-hygiene.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-ui-shell-consistency-and-evidence-hygiene.md) plus [010-ui-shell-consistency-and-evidence-hygiene.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/010-ui-shell-consistency-and-evidence-hygiene.md)

Those efforts improved route separation and introduced package export, but recent real-device validation against the live endpoint `http://transformer.jx.lrfz.com:8765` exposed a simpler problem: the `flash` task now contains too much decorative state and not enough operationally relevant review information.

Fresh runtime evidence from 2026-04-23:

- [tunnel-runtime.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/tunnel-runtime.png)
- [flash-runtime.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/flash-runtime.png)
- [flash-after-select.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/flash-after-select.png)
- [flash-after-select-scrolled.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/flash-after-select-scrolled.png)

Relevant implementation points:

- [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt)
- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt)
- [ProjectRepository.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectRepository.kt)
- [HttpMottyApi.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/HttpMottyApi.kt)
- [preview/mobile/app.js](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/preview/mobile/app.js)
- [FlashTaskPageTest.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/androidTest/java/com/example/androidmotty/app/FlashTaskPageTest.kt)

Live `/api/projects` data from the target endpoint currently returns one project, `webesp`, with three actual flash artifacts:

- `Boot2` -> `boot2_bl616_isp_release_v8.1.8.bin` @ `0x000000`
- `Partition` -> `partition.bin` @ `0x00E000`
- `Application` -> `webesp_bl616.bin` @ `0x010000`

That is the information the operator needs before tapping `Start flash`, but the current `flash` page emphasizes readiness banners, package state, and a selector flow that implies no project has been chosen even while showing the first project name.

## Goals

Primary goals:

1. remove redundant endpoint rendering on both `tunnel` and `flash`
2. make `flash` default to the first available project when projects exist
3. show a clear empty-state message when no projects exist instead of a misleading partial selector
4. remove normal-state `FLASH READY` and `PACKAGE READY` banners and reserve error emphasis for actual blocking or failure states
5. make firmware review information materially useful by showing artifact file names and flash addresses, not only high-level labels
6. move progress information higher in the `flash` hierarchy so it is visible without extra scrolling during normal task use

Secondary goals:

1. reduce first-screen cognitive noise in `flash`
2. keep package download available as a secondary action without letting it dominate the task
3. align browser preview and Android so prototype review does not preserve known runtime UX defects

Non-goals:

- changing the backend project contract
- changing flash transport endpoints or package download transport
- redesigning the shared bottom navigation
- introducing per-task endpoint overrides
- changing monitor or tunnel session ownership behavior

Scope relationship to earlier docs:

- this proposal narrows and makes concrete the broader selector and endpoint concerns already raised in [proposal-ui-shell-consistency-and-evidence-hygiene.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-ui-shell-consistency-and-evidence-hygiene.md)
- this proposal intentionally preserves the package-download transport separation established by [proposal-flash-package-download-and-firmware-contract.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-flash-package-download-and-firmware-contract.md)

## Problem Statement

### 1. Endpoint Rendering Is Redundant Rather Than Informative

`EndpointContextPanel` computes a compact endpoint label by stripping protocol and then, when the full value differs, renders the original URL underneath it. The preview uses the same pattern.

Result:

- `transformer.jx.lrfz.com:8765` is shown first
- `http://transformer.jx.lrfz.com:8765` is shown immediately below it
- the user gets duplication rather than new information
- stripping `http://` has no operational value here because endpoint editing already belongs to settings

This is especially visible in [tunnel-runtime.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/tunnel-runtime.png) and [flash-runtime.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/flash-runtime.png).

### 2. Flash Pretends To Show A Selection While Still Claiming Nothing Is Selected

`AppShell` currently initializes `selectedFlashProjectId` to `null` in normal runtime even when `projectState.projects` is already populated. `FlashProjectPanel` then uses the first project name as a display fallback in the selector field while independently rendering `No project selected`.

Result:

- the selector shows `webesp`
- the body says `No project selected`
- the user must interpret an extra project card below the selector before the task becomes actionable
- the selector feels decorative instead of authoritative

This is not a backend or loading issue. It is a route-state and information-architecture mismatch.

### 3. Flash Highlights Readiness Banners Instead Of Action-Critical Review Data

After selection, the page renders `FLASH READY` and `PACKAGE READY`, then package filename and package download action, and only later a list of artifact labels.

Result:

- the top of the selected-project state is dominated by generic green-status language
- the operator cannot immediately verify the actual flashing files and addresses
- the page communicates optimistic status rather than reviewable execution inputs

On the live endpoint, the actual operator-facing review items are the three artifacts and their flash addresses. Those details currently lose hierarchy to status banners.

### 4. Flash Artifact Rendering Drops The Most Important Details

The current artifact list renders only `artifact.name`.

Result:

- `Boot2`, `Partition`, and `Application` are visible
- file names are not visible
- flash addresses are not visible
- the operator cannot confirm that the intended image set matches the target device and layout

This is the most serious usability gap in the current `flash` screen because it suppresses the exact information needed for pre-flash verification.

### 5. Progress Is Placed Too Low In The Scroll Flow

`FlashProgressPanel` is rendered after endpoint context and the full project/package surface.

Result:

- `Progress` is below the fold on the tested device
- even after a project is selected, the user must scroll to find the execution-status surface
- the task separates initiation and status review in a way that slows real operation

Progress is not secondary decoration. Once flashing begins, it becomes one of the primary task surfaces.

## Proposed Design

### 1. Show One Endpoint Value, Not Two Representations Of The Same Value

Adopt one consistent rule for `tunnel` and `flash` endpoint context:

- show the configured endpoint exactly once
- prefer the full normalized URL
- if visual density requires shortening, use line truncation or ellipsis rather than protocol-stripping plus duplication
- keep endpoint editing as a settings action, not as a task-local form

This preserves context without introducing fake compactness.

### 2. Default Flash To The First Available Project

When `projectState.projects` is non-empty in normal runtime:

- initialize `selectedFlashProjectId` to the first project id
- render that selected project as the active task state immediately
- keep reselection available through the selector control
- preserve an existing valid selection across list refreshes instead of re-forcing the first item on every recomposition

When `projectState.projects` is empty:

- show a direct empty-state message such as `No project available`
- do not render a pseudo-selector that implies an unseen choice exists

This matches the user expectation created by a single-project environment and removes the contradictory `webesp` plus `No project selected` state.

### 3. Remove Normal-State Readiness Banners

In the selected-project state:

- remove `FLASH READY` and `PACKAGE READY`
- show errors only when there is a real blocking condition or failed operation
- if non-error context is still needed, fold it into quieter supporting copy such as erase mode or availability notes
- keep truly blocking states explicit, for example project-load failure, flash-blocked state, or package-unavailable failure that matters to the secondary export action

This proposal does not hide failure states. It rejects constant banner noise in the healthy path.

### 4. Promote Firmware Review Details Above Secondary Package Export Detail

The selected-project surface should prioritize flash-review data in this order:

1. selected project identity
2. firmware artifact table or structured list showing:
   - logical label
   - file name
   - flash address
3. progress surface
4. package export action and package filename

This preserves package download as useful secondary functionality while restoring firmware review as the main operational concern.

### 5. Move Progress Into The Main Working Zone

Reposition `FlashProgressPanel` so it appears above the fold on common devices once the `flash` page is loaded.

Acceptable options:

- place progress directly below the selected-project header and above the firmware list
- place progress directly below the firmware list if both still remain visible above the fold

Unacceptable outcome:

- keeping progress below secondary package content such that it is routinely off-screen

### 6. Keep Preview Honest

Update the preview to follow the same endpoint and `flash` information hierarchy rules rather than preserving known Android defects for the sake of similarity.

Preview should help review the intended product behavior, not memorialize a runtime mistake.

## Tradeoffs

### Option A: Default To First Project Automatically

Pros:

- removes contradictory UI state immediately
- matches the common single-project runtime already observed on the live endpoint
- reduces taps before flashing

Cons:

- can hide the distinction between loaded data and explicit operator confirmation in multi-project environments

Recommended decision: accept, while preserving a real reselection control.

### Option B: Keep Explicit Selection Mandatory

Pros:

- forces an intentional operator step before flashing

Cons:

- preserves the current contradiction unless the selector architecture is substantially redesigned
- adds friction in the common one-project case
- still leaves first-screen hierarchy problems unresolved

Recommended decision: reject.

### Option C: Keep Readiness Banners But Add More Detail Below

Pros:

- minimal change to current code structure

Cons:

- does not solve the actual hierarchy problem
- continues to emphasize generic status over execution inputs
- leaves the operator scanning past low-value text before reaching critical data

Recommended decision: reject.

## Risks

1. defaulting to the first project could mask project-loading transitions if selection state is initialized too early or too often
2. removing readiness banners without replacing true error messaging could make blocked states too quiet
3. moving progress higher could crowd the first screen if the artifact presentation is not kept compact
4. changing preview and Android together could break existing fidelity tests that still assert old copy
5. surfacing file names and addresses may reveal assumptions in tests that currently only expect label names
6. default-selection behavior can regress multi-project review state if prototype/debug fixtures depended on `null` selected state

## Mitigations

- initialize the default selection only when the project list becomes non-empty and there is no prior valid selection
- preserve explicit error text for flash-blocked, package-unavailable, and load-failure states
- use compact rows for firmware review data instead of large cards
- update Compose and preview assertions together under TDD
- add tests that assert file-name and address visibility for selected projects
- add route-level tests for first-project auto-selection, no-project empty state, and selection persistence across project-list refresh

## Acceptance Direction

This proposal should be considered successful only when all of the following are true:

- `tunnel` and `flash` each show a single endpoint value without redundant protocol-stripped duplication
- `flash` auto-selects the first project when projects exist
- `flash` shows an explicit no-project message when no projects exist
- the normal healthy path shows no `FLASH READY` or `PACKAGE READY` banners
- selected-project review data includes artifact labels, file names, and flash addresses
- progress is visible in the main task working zone without requiring extra exploratory scrolling
- preview and Android reflect the same information hierarchy
