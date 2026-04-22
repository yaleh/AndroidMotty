# Plan: UI Shell Consistency And Evidence Hygiene

**Plan ID:** 010  
**Date:** 2026-04-22  
**Proposal:** `docs/proposals/proposal-ui-shell-consistency-and-evidence-hygiene.md`

---

## Phase Overview

### Phase 1. Safe Insets And Settings Navigation Contract

Dependency: `005-mobile-frontend-alignment`, `007-tunnel-flash-prototype-fidelity`, `008-service-endpoint-default-and-history`

Goal:

- restore safe top layout on Android and make `settings` follow the same user-visible navigation contract as the shared tab entry point

Stages:

1. `P1-S1` Add failing tests for shared shell inset behavior and `settings` navigation expectations in Android and preview-facing seams where executable.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Refactor shared scaffold and page-frame primitives so route content renders below the status bar while preserving the existing bottom action and bottom nav model.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Move `settings` onto the shared shell contract, keep the tab bar visible with `settings` selected, and update stale spec text that still describes settings as outside bottom task navigation.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- real-device route content no longer renders underneath the status bar
- `settings` remains reachable from the shared tab bar and does not strand the user without an obvious in-app navigation affordance
- preview and Android agree on the chosen `settings` navigation structure
- stale settings-navigation exceptions in `docs/mobile-ui-spec.md` are removed or replaced
- touched scaffold, route, and settings logic reaches >=80% automated coverage where executable

### Phase 2. Endpoint Context And Flash Selector Repair

Dependency: Phase 1, `007-tunnel-flash-prototype-fidelity`, `009-flash-package-download-and-firmware-contract`

Goal:

- make environment context and project selection interactions consistent across `tunnel` and `flash`

Stages:

1. `P2-S1` Add failing tests for endpoint visibility parity and Flash project reselection behavior after a project is already chosen.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Refactor Flash page structure so it exposes effective endpoint context at comparable hierarchy with Tunnel without globalizing endpoint or project state.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Replace the decorative Flash project field with a real selector interaction and keep the selected-project summary stable when collapsed.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- `tunnel` and `flash` both show effective endpoint context in a predictable task-local location
- Flash project selection is re-openable after a project is selected
- chevron-bearing Flash selector affordances open a real selection surface
- project reselection remains local to `flash` and does not alter other task routes
- touched Flash/task interaction logic reaches >=80% automated coverage where executable

### Phase 3. Monitor Console Reset And Runtime Boundary Protection

Dependency: Phase 1

Goal:

- add a clear-history capability to `monitor` without breaking session ownership, flashing, or tunnel behavior

Stages:

1. `P3-S1` Add failing tests for monitor clear-history behavior, including proof that clearing log output does not disconnect the session or mutate unrelated task state.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P3-S2` Implement a task-local clear-history action in monitor runtime/state plumbing and expose it in the monitor console UI.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Tighten copy, placement, and semantics so the clear action is visible and understandable without competing with send or line-ending controls.
   - Scope limit: <=150 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- `monitor` exposes a visible clear-history action on the console surface
- clearing history only affects monitor-visible log content
- serial ownership, connection state, tunnel flow, and flash flow remain unchanged by clear-history use
- monitor runtime and UI tests for the touched logic reach >=80% coverage where executable

### Phase 4. Evidence Hygiene, Preview Parity, And Closure

Dependency: Phases 1, 2, and 3

Goal:

- make current review evidence unambiguous and close the loop between proposal, preview, Android, and artifact organization

Stages:

1. `P4-S1` Add or tighten validation hooks, docs checks, or lightweight tests around current artifact naming and preview/Android review-path expectations where executable.
   - Scope limit: <=150 lines changed
   - Dependency: Phases 1, 2, and 3
2. `P4-S2` Re-capture fresh preview and real-device evidence for `monitor`, `tunnel`, `flash`, and `settings`, then archive or remove superseded `phase*`, `latest`, and `final` captures according to the agreed naming policy.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Update review notes and any adjacent docs so they cite the dated current evidence set and record final architect disposition for remaining drift, if any.
   - Scope limit: <=150 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- `.codex-artifacts` has one clear dated current-evidence set for the reviewed screens
- superseded screenshot aliases such as `latest` and `final` no longer compete with current evidence without clear archival meaning
- updated review notes point to the dated current artifacts rather than ambiguous aliases
- preview and device screenshots reflect the post-fix UI, not stale pre-fix behavior
- closure documentation clearly lists any residual drift instead of silently inheriting older evidence

---

## Cross-Phase Rules

- Keep the task-oriented route model from `004-task-oriented-ui`.
- Do not globalize device, endpoint, or project state to simplify shell consistency.
- Keep `settings` semantically distinct from execution pages even if it reuses the shared shell.
- Do not remove edge-to-edge wholesale; fix content safety while preserving intentional full-screen styling.
- Do not treat artifact cleanup as permission to delete prototype references or historically important dumps without an archive path when needed.
- Keep each stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines total planned production churn, excluding tests and evidence files where practical.
- Use TDD in every phase before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing tests first for shared scaffold inset behavior, settings route navigation behavior, Flash project reselection, endpoint visibility, and monitor clear-history semantics
- prefer deterministic unit, Compose, or instrumentation assertions over screenshot-only reasoning
- use route/state tests to prove task-local boundaries remain intact when shell behavior is unified

Coverage target:

- >=80% coverage for all touched shared-shell, Flash interaction, monitor runtime, and settings route logic where executable
- keep regression focus on `monitor`, `tunnel`, `flash`, and `settings` because this scope crosses shared UI primitives

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug
```

Manual validation expectations:

1. install the current debug build on a real device
2. verify `monitor`, `tunnel`, `flash`, and `settings` all start below the status bar
3. verify `settings` can be entered and exited without relying on the system back button as the only obvious path
4. verify `flash` visibly shows endpoint context and allows reselection after a project is chosen
5. verify `monitor` clear-history removes visible console lines without disconnecting the session
6. capture fresh dated screenshots for preview and device and store them under `.codex-artifacts/`

---

## Dependency Notes

- Phase 1 lands first because later interaction and evidence work is not credible while the shared shell still renders under the status bar and `settings` remains on a split navigation model.
- Phase 2 depends on Phase 1 because endpoint and selector hierarchy should be refined on top of the settled shell contract, not in parallel with it.
- Phase 3 depends only on Phase 1 because monitor clear-history is logically separate from Flash selector repair but still relies on stable shared shell behavior.
- Phase 4 depends on all earlier phases because artifact cleanup and final screenshots are only trustworthy after the UI contract is stable.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan directly implements every primary goal from the proposal: safe insets, settings navigation consistency, endpoint parity, Flash selector repair, monitor clear-history, and artifact hygiene
- the plan treats `settings` shell unification as a deliberate architectural reversal of stale `mobile-ui-spec.md` exceptions rather than as incidental polish
- the plan keeps task-local runtime boundaries intact instead of authorizing global endpoint or project state
- the plan separates Flash interaction repair from monitor runtime cleanup so the stages stay small and reviewable
- the plan makes fresh dated evidence capture and stale artifact handling explicit closure work instead of an afterthought
