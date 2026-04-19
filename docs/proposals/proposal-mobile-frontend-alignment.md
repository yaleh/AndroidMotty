# Proposal: Mobile Frontend Alignment With Browser-Validated Prototype

**Status:** Reviewed Draft  
**Date:** 2026-04-19  
**Scope:** mobile-first frontend optimization, browser-validated design baseline, and Android UI alignment for `AndroidMotty`

**Repository Context:**

- Current shell and task pages live in [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt), [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt), and [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt).
- Current navigation and task boundaries are already documented in [proposal-task-oriented-ui.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-task-oriented-ui.md), [004-task-oriented-ui.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/004-task-oriented-ui.md), and [adr-task-oriented-ui-and-interaction-design.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/adr/adr-task-oriented-ui-and-interaction-design.md).
- The current theme foundation still uses the default starter palette in [Color.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/ui/theme/Color.kt) and [Theme.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/ui/theme/Theme.kt).

**Observed Prototype Baseline:**

The MCP browser was used in mobile layout (`390x844`) against `http://localhost:3003/` on 2026-04-19. The prototype currently demonstrates these stable visual rules:

- a dark, compact operational shell with rounded cards and blue primary emphasis
- one dense serial-target card at the top of task pages
- one dense task content card below it, not a long stack of independent form sections
- a large bottom primary CTA
- a fixed bottom task navigation bar with icon-first items
- monitor and flash pages that preserve the same shell while changing the middle task card

The prototype also demonstrates incomplete areas that must not be misread as final product behavior:

- tunnel/monitor/flash interactions are not yet fully implemented
- settings are only partial
- no actual Android runtime integration exists in the prototype
- some control labels and states are placeholders for design validation only

---

## Background

The repository already moved away from the old `projects -> monitor` structure, but the frontend still behaves like a partially refactored internal tool instead of a coherent mobile-first product.

The current Android implementation has real architectural progress:

- [AppDestination.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppDestination.kt) already exposes peer `monitor`, `tunnel`, and `flash` routes
- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) already defaults to `monitor` when config is valid
- [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt) already splits tunnel and flash into separate task pages
- [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt) no longer mixes flash and tunnel primary actions into the monitor page

But the current frontend still falls short in product terms:

- task pages are still mostly vertical forms built from default `Button`, `OutlinedButton`, `OutlinedTextField`, and `Card` stacking
- repeated operational values such as selected device, baud, permission, and state consume too much height before the working area begins
- the top app bar and bottom navigation exist, but they do not form a visually unified shell with the task body
- the theme still inherits default purple-centric starter colors rather than a deliberate operational device-tool palette
- there is no browser-renderable frontend baseline inside the repository that can be checked with MCP at every phase

That last point is now a delivery problem, not just a design preference.

The requested workflow explicitly requires browser-based mobile checks during every development phase. A pure Android Compose implementation cannot satisfy that requirement on its own, because MCP browser validation needs a stable web-renderable surface. The local prototype at `http://localhost:3003/` proves the visual direction, but it is external to the repository and incomplete in behavior.

The project therefore needs a frontend optimization proposal that treats browser validation as a first-class design artifact while keeping Android Compose as the production implementation path.

---

## Goals

Primary goals:

1. align the app's mobile frontend with the observed prototype's compact operational visual language
2. define a browser-renderable mobile design baseline that can be inspected with MCP during every phase
3. preserve the existing task-oriented information architecture instead of reopening route debates already settled in earlier docs
4. make monitor, tunnel, flash, and settings feel like one coherent shell rather than four unrelated Compose forms
5. document which parts of the prototype are visual references only and must not be treated as completed interaction or runtime behavior
6. require mobile-layout browser review as a phase gate, with explicit comparison against the prototype baseline

Secondary goals:

1. reduce vertical waste above logs, diagnostics, and task content
2. tighten typography, spacing, color, and action hierarchy for one-handed mobile scanning
3. create a practical bridge between browser-visible design proof and Android Compose implementation

Non-goals:

- replacing Android Compose with a production web app
- adopting prototype interactions as-is without runtime validation
- changing `MonitorSessionRuntime` ownership semantics
- redesigning monitor/tunnel/flash domain behavior beyond what is necessary for frontend clarity

---

## Current Gaps Versus Prototype

### 1. Shell Cohesion Gap

The prototype presents one consistent mobile tool shell:

- dark surface
- dense top device card
- dense content card
- strong bottom CTA
- fixed bottom navigation

The current implementation is functionally split by route, but visually fragmented:

- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) uses a standard `TopAppBar` plus default `NavigationBar`
- [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt) renders task content as vertically spaced text blocks and full-width buttons
- [UsbMonitorScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt) still starts with textual `State` and `Owner` rows rather than a compact structured task card

This means the code already implements task separation, but not the overall visual system implied by the prototype.

### 2. Density Gap

The prototype uses compact horizontal grouping:

- selected device and baud share the same top card row
- permission is reduced to a small status line
- the primary task surface begins quickly

The current Compose pages use repeated stacked blocks:

- device information is shown per-card with full text rows
- actions are mostly full-width buttons on separate rows
- tunnel and flash pages render each subsection as another vertically expanding block

That wastes vertical space on mobile and pushes the actual working area down the screen.

### 3. Theme Gap

The prototype establishes a deliberate dark operational palette with bright blue emphasis. The current app theme still exposes the default starter purple palette in [Color.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/ui/theme/Color.kt), with [Theme.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/ui/theme/Theme.kt) still permitting stock dynamic theming behavior.

That is a direct mismatch with the intended visual identity.

### 4. Validation Gap

The repository currently contains Android code and Android tests, but no repository-owned browser frontend surface for continuous visual review. Existing workflow guidance in [codex-android-development-workflow.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/codex-android-development-workflow.md) correctly emphasizes Android builds and device evidence, but it does not define how browser-based mobile review should be integrated into design-heavy frontend work.

Without a repository-owned browser validation layer:

- the MCP browser requirement becomes informal and fragile
- design drift can only be caught late in Android screenshots
- the local prototype remains a one-off artifact rather than a phase gate

### 5. Interaction Interpretation Gap

The prototype shows visual states such as `Permission Granted`, `Ready to Flash`, a disabled monitor input row, and a fixed `Connect` CTA. Those are useful as UI references, but they do not yet define the final behavior contract.

If implementation treats the prototype as a finished interaction spec, the project will likely encode placeholder behavior incorrectly:

- tunnel lifecycle details are still incomplete in the prototype
- monitor input enablement is only partially represented
- flash selection and artifact readiness are visually shown but not runtime-driven
- settings are surfaced as a tab, but the final app may still need modal or route-specific configuration details

The proposal must therefore separate visual baseline from behavior baseline.

---

## Proposed Design Architecture

### 1. Keep Android Compose As Production UI, Add A Repository-Owned Browser Validation Layer

The production app remains Android Compose.

However, the repository should also own a lightweight browser-renderable mobile frontend surface that mirrors the intended visual shell and page composition rules for:

- `monitor`
- `tunnel`
- `flash`
- `settings`

This layer is not a second product and not a feature-complete web app. Its job is narrower:

- encode layout tokens, spacing rules, color rules, card structure, and mobile shell composition
- express canonical normal, locked, and error visual states
- provide a stable target for MCP browser checks during every phase
- preserve side-by-side comparability with the original localhost prototype until Android implementation catches up

This can be delivered as a small local frontend preview inside the repository, or as repository-owned static/mobile pages, as long as:

- it runs locally in a browser
- its state can be switched deterministically
- it is versioned with the repo
- it is treated as design-validation infrastructure, not production business logic

### 2. Introduce A Shared Mobile UI Spec Layer

The project needs an explicit frontend spec that sits above individual Compose components and below product requirements.

That spec should define:

- color tokens and elevation/surface rules
- spacing scale and card padding rules
- type scale and monospace usage for technical values and logs
- bottom navigation height, icon usage, and label behavior
- primary CTA placement and minimum touch sizes
- compact serial-target card layout
- task content card layout for monitor, tunnel, flash, and settings
- empty, loading, locked, permission, error, and active-state visuals

This UI spec can be documented in markdown plus mirrored in the browser validation layer. The important point is that Android implementation should consume a defined visual system instead of ad hoc component styling.

### 3. Reframe Existing Task Pages Around Two Stable Mobile Regions

Each task page should follow the same macro structure on mobile:

1. top serial-target / environment card
2. task-specific content card

Below that:

- one persistent bottom primary action zone for task execution pages
- one fixed task navigation bar

This is the strongest stable pattern visible in the prototype across monitor, tunnel, and flash. It should become the standard shell rule for the Android frontend.

`settings` should inherit the same shell language, spacing system, and bottom navigation, but it does not need to mimic the same always-present primary CTA if the page is primarily configuration editing.

The serial-target / environment card may include:

- device selection
- baud selection
- permission or anomaly state
- endpoint summary where the task depends on it

The task-specific content card may include:

- monitor log and input row
- tunnel diagnostics and connection summary
- flash project selection, readiness state, and artifact list
- settings forms grouped into dense technical controls

This architecture prevents task pages from degenerating into long vertical forms while staying compatible with the earlier task-oriented navigation proposal.

### 4. Separate Visual Parity From Functional Parity

The browser validation layer and the Android implementation should both distinguish three levels:

1. visual parity
2. interaction parity
3. runtime parity

Required rule:

- visual parity may be targeted before runtime parity

But:

- no phase may claim full completion unless runtime behavior is also validated where applicable

This matters because the current prototype is ahead in visual direction but behind in completed interactions and backend integration.

### 5. Update Workflow So Browser Review Is Mandatory For Frontend Phases

Each frontend-related phase must include mobile-layout browser review using MCP with:

- viewport recorded
- screen(s) visited recorded
- explicit comparison notes against the prototype baseline
- identified visual drift or unresolved divergence captured in docs or artifacts

This review must happen before phase closure, not only after the full redesign.

Because the production app is Android, browser review does not replace:

- Compose tests
- APK builds
- device screenshots
- real-device validation

It adds an earlier and cheaper design-quality checkpoint.

---

## Tradeoffs

### Option A: Only Polish The Existing Compose Screens

Pros:

- lowest immediate implementation cost
- no additional preview surface

Cons:

- cannot satisfy the requirement for browser review in every phase
- design drift remains hard to detect early
- visual decisions stay implicit in Compose code

Conclusion: reject.

### Option B: Build A Full Web Frontend In Parallel With Android

Pros:

- browser review becomes easy
- visual exploration becomes faster

Cons:

- creates a second product surface
- duplicates business logic and domain behavior
- too expensive for a project whose shipping target is still Android

Conclusion: reject.

### Option C: Keep Android As Product UI And Add A Narrow Browser Validation Layer Plus Shared UI Spec

Pros:

- satisfies MCP browser review requirements
- gives the team a stable mobile design baseline
- avoids dual-product complexity
- keeps runtime truth in Android while moving visual verification earlier

Cons:

- introduces a second maintained artifact, even if narrow
- requires discipline to keep the preview layer visual-only

Conclusion: recommended.

---

## Risks

### 1. Browser Preview Could Drift Away From Android Compose

If the preview layer becomes a loosely maintained mock, it stops being useful as a phase gate.

Mitigation:

- limit it to canonical states
- require visual review evidence in each phase
- keep the UI spec and preview in the same repo changes as related frontend work

### 2. Prototype Styling Could Override Product Reality

If the team copies every prototype control literally, the app may inherit placeholder labels, incorrect interaction assumptions, or impossible Android behaviors.

Mitigation:

- treat the prototype as a visual baseline only unless a behavior is already backed by Android runtime or explicit product rules

### 3. Frontend Work Could Reopen Settled Architecture

There is a risk that visual redesign work reintroduces debates about `projects`, a workbench route, or cross-task shared state that earlier proposal/ADR work already resolved.

Mitigation:

- explicitly inherit the task-oriented route model and runtime ownership rules from existing docs

### 4. Browser Review Could Be Performed Superficially

If the plan only says "check in browser" without specifying viewport, screens, and evidence, the requirement will degrade into a box-check.

Mitigation:

- define browser review as a documented acceptance gate with artifacts or written comparison notes

### 5. Theme Work Could Stay Cosmetic

If only colors are changed while layout density and shell cohesion remain untouched, the app will still feel like a form stack painted dark.

Mitigation:

- prioritize shell structure, spacing, and action hierarchy before palette polish

### 6. Android Dynamic Theme Could Undermine Prototype Parity

If Android continues to allow unrestricted dynamic color behavior for the redesigned shell, browser and Android comparisons may disagree even when component structure is correct.

Mitigation:

- define whether dynamic color remains allowed for the app shell
- if necessary, constrain or disable dynamic colors in task pages that require prototype parity

---

## Architect Review Result

This proposal is accepted with the following constraints:

1. It must inherit the current task-oriented information architecture instead of replacing it.
2. The repository must gain a browser-renderable mobile validation surface if browser review is required in every phase.
3. That browser layer must remain visual/design-oriented and must not become a second production client with duplicated business logic.
4. The original localhost prototype is a visual reference, not a final interaction contract.
5. Proposal and subsequent plan must require explicit comparison of mobile browser layouts against the prototype baseline.
6. Android Compose remains the production implementation and remains subject to Android build, test, and device validation.
7. Frontend optimization must address shell cohesion, layout density, and visual system definition, not only recolor existing screens.
8. Theme work must remove the current default starter-palette feel and replace it with a deliberate operational design system.
9. Phase closure must capture browser review evidence as well as Android-specific validation evidence where relevant.

With those constraints, the proposal is coherent, feasible, and materially better aligned with the user's stated workflow than incremental Compose-only polish.

---

## Conclusion

`AndroidMotty` should treat the localhost prototype as a mobile visual benchmark, not as a finished feature spec. The project should keep Android Compose as the production frontend, but add a repository-owned browser validation layer and shared mobile UI spec so that every frontend phase can be checked in MCP mobile layout against a stable visual baseline.

The resulting redesign should keep the current task-oriented architecture, replace the default starter look with a deliberate compact operational shell, standardize task pages around a dense serial/environment card plus a dense task card, and require browser comparison evidence throughout implementation.
