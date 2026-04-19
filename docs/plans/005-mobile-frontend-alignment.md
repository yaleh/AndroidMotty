# Plan: Mobile Frontend Alignment With Browser-Validated Prototype

**Plan ID:** 005  
**Date:** 2026-04-19  
**Proposal:** `docs/proposals/proposal-mobile-frontend-alignment.md`

---

## Phase Overview

### Phase 1. Browser Validation Baseline And Mobile UI Spec

Dependency: existing Android task-oriented shell from `004-task-oriented-ui`

Goal:

- create a repository-owned mobile browser validation surface and a shared UI spec so every later phase can be checked in MCP against the localhost prototype

Stages:

1. `P1-S1` Add failing tests or verification scaffolding for deterministic frontend preview states and document the baseline screens that must exist in browser review.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Add the repository-owned browser preview surface for canonical `monitor`, `tunnel`, `flash`, and `settings` mobile states without production business logic.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Add the shared mobile UI spec documentation covering tokens, shell rules, card structure, action hierarchy, and browser review procedure.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- the repository contains a local browser-renderable mobile preview surface
- preview states for `monitor`, `tunnel`, `flash`, and `settings` are deterministic and reviewable
- the UI spec explicitly distinguishes visual baseline from unfinished runtime behavior
- MCP browser review is documented with required viewport, visited screens, and comparison notes
- touched preview/spec code has >=80% coverage where executable tests are practical

### Phase 2. Theme Tokens And Unified Mobile Shell

Dependency: Phase 1

Goal:

- replace the current starter-theme feel with a deliberate mobile operational shell in both the preview baseline and Android Compose shell

Stages:

1. `P2-S1` Add failing tests for shell token usage, task-shell structure, and route-level visual constraints that should remain stable across pages.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Implement shared color, typography, spacing, and surface tokens in the browser preview and align Android theme primitives with that spec.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Refactor the Android top-level shell and preview shell so bottom navigation, action emphasis, and page framing read as one coherent mobile system.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- the default purple starter-theme feel is removed from the main task shell
- the plan explicitly resolves whether Android dynamic colors remain enabled for prototype-critical task surfaces
- browser preview and Android shell share the same core mobile visual language
- bottom navigation and top-level framing are visually cohesive rather than generic Material defaults
- MCP browser review in mobile layout confirms shell parity against the localhost prototype baseline
- changed shell/theme code reaches >=80% coverage for touched logic and visual-state tests

### Phase 3. Compact Serial Target And Environment Cards

Dependency: Phase 2

Goal:

- replace vertically stacked preflight controls with compact serial/environment cards that match the prototype's mobile density without globalizing task state

Stages:

1. `P3-S1` Add failing UI tests for compact device-and-baud layout, fixed-height state row behavior, and task-local editability rules.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Implement the shared serial/environment card in the browser preview for canonical idle, locked, permission, and error states.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Refactor Android Compose monitor, tunnel, and flash preflight sections to consume the same visual/card rules while keeping selected-device state task-local.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- selected device and baud are presented in one compact mobile region where feasible
- normal-state telemetry is reduced to the minimum useful information density
- error and lock states preserve layout stability instead of replacing the card
- no global selected-device scope is introduced
- MCP browser review confirms card density and spacing against the prototype baseline
- changed card/state code reaches >=80% coverage

### Phase 4. Monitor, Tunnel, And Flash Page Parity

Dependency: Phase 3

Goal:

- bring the three task pages into visual parity with the prototype shell while preserving real Android behavior boundaries

Stages:

1. `P4-S1` Add failing Compose and preview tests for task-content card composition, bottom CTA hierarchy, and absence of cross-task primary actions.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 3
2. `P4-S2` Refactor `monitor` and `tunnel` pages in preview and Android Compose to use dense content cards, clearer status hierarchy, and mobile-first action placement.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Refactor `flash` page in preview and Android Compose to present project readiness, artifact summary, and flash execution inside the same compact shell.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- `monitor`, `tunnel`, and `flash` each render as focused mobile task pages rather than long forms
- each page keeps its primary action hierarchy inside its own task context
- browser preview and Android Compose show materially aligned card structure and CTA placement
- unfinished prototype interactions are not treated as completed runtime behavior without Android validation
- MCP browser review confirms parity for `monitor`, `tunnel`, and `flash`
- changed page/state code reaches >=80% coverage

### Phase 5. Settings, Workflow Integration, And Final Validation

Dependency: Phase 4

Goal:

- bring `settings` into the same visual system, integrate browser review into the repository workflow, and close the remaining gap between preview, prototype, and Android evidence

Stages:

1. `P5-S1` Add failing tests or validation hooks for settings-shell parity, browser review artifact capture, and documented comparison workflow.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 4
2. `P5-S2` Refactor `settings` preview and Android implementation to match the shared shell language without forcing task-page CTA conventions where they do not fit.
   - Scope limit: <=200 lines changed
   - Dependency: `P5-S1`
3. `P5-S3` Perform final browser-vs-prototype review and Android validation, then capture screenshots/notes proving mobile parity decisions and known intentional deviations.
   - Scope limit: <=200 lines changed
   - Dependency: `P5-S2`

Acceptance criteria:

- `settings` shares the same visual system without falsely imitating the execution-page CTA model
- repository workflow documentation includes mandatory MCP mobile browser review for frontend phases
- final evidence records which prototype differences are intentional because of runtime or platform constraints
- browser review artifacts and Android validation artifacts are stored under `docs/` or `.codex-artifacts/`
- changed settings/workflow code and tests reach >=80% coverage where executable

---

## Cross-Phase Rules

- Keep Android Compose as the production frontend.
- Keep the repository-owned browser layer narrow and visual; do not duplicate production business logic there.
- Use the localhost prototype as the visual benchmark, not as the final interaction contract.
- Preserve the existing task-oriented information architecture from `004-task-oriented-ui`.
- Do not reintroduce a `projects` landing route, `home` route, or cross-task selected-device scope.
- Prefer shell cohesion, spacing, and information density work before cosmetic recoloring.
- Every frontend phase must include MCP browser review in mobile layout before closure.
- Every browser review must record:
  - viewport used
  - screens reviewed
  - key matches to the prototype
  - intentional deviations or unresolved drift
- Android-specific phases still require Compose tests, build verification, and device/runtime evidence where behavior changes.
- Keep each Stage independently reviewable and within the code-size limit.

---

## TDD And Coverage Strategy

TDD expectation:

- write failing tests or deterministic preview assertions before changing shell structure, token usage, card composition, and task-page hierarchy
- prefer unit tests for token/state derivation and route-level gating behavior
- prefer Compose/instrumentation tests for Android task-page layout and control visibility
- use lightweight preview or component tests for the browser validation layer where the chosen stack supports them

Coverage target:

- >=80% coverage for touched Android logic and executable preview-layer logic in every phase
- when a preview artifact is mostly static, cover state selectors/build helpers rather than forcing brittle snapshot volume

Preferred validation commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon :app:testDebugUnitTest
.\gradlew.bat --no-daemon :app:assembleDebug
.\gradlew.bat --no-daemon :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest
```

Browser validation expectations per phase:

- launch the repository-owned preview locally
- inspect the relevant mobile screens with MCP browser in a mobile viewport
- compare them against the localhost prototype screens for the same task
- record the result in docs or artifacts before phase closure

---

## Dependency Notes

- Phase 1 must land first because later phases depend on a repository-owned browser surface for MCP review.
- Phase 2 depends on Phase 1 because shell and theme work needs the shared UI spec and preview baseline.
- Phase 3 depends on Phase 2 because the compact serial/environment card should inherit the final shell and token system.
- Phase 4 depends on Phase 3 because page parity work should consume the shared card model rather than duplicating layout logic.
- Phase 5 depends on Phase 4 because final workflow integration and evidence capture are only meaningful after the page system is in place.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan preserves Android Compose as the production frontend
- the plan adds a repository-owned browser validation layer because browser review is required in every phase
- the plan treats the localhost prototype as a visual benchmark, not a finished behavior contract
- the plan keeps the existing task-oriented architecture instead of reopening navigation design
- the plan sequences shell and density work before detailed page polish
- the plan makes MCP mobile browser review a concrete acceptance gate rather than a vague recommendation
