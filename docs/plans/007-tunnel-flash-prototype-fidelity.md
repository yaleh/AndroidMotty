# Plan: Tunnel And Flash Prototype Fidelity Closure

**Plan ID:** 007  
**Date:** 2026-04-21  
**Proposal:** `docs/proposals/proposal-tunnel-flash-prototype-fidelity.md`

---

## Phase Overview

### Phase 1. Deterministic Review States And Evidence Guardrails

Dependency: `005-mobile-frontend-alignment`, `006-monitor-prototype-fidelity`

Goal:

- make strict Tunnel/Flash comparison meaningful by adding explicit runtime/prototype review-state pairs in preview and Android validation paths

Stages:

1. `P1-S1` Add failing tests or validation hooks for Tunnel/Flash review-state parsing, preview fixture selection, and required artifact pairing.
   - Scope limit: <=150 lines changed
   - Dependency: none
2. `P1-S2` Implement debug/review-only Tunnel and Flash review states in Android and preview without changing production runtime defaults.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Capture baseline runtime/prototype evidence pairs for both routes and record the unresolved UI drift explicitly.
   - Scope limit: <=100 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- `tunnel` and `flash` each expose deterministic runtime and prototype review states in both preview and Android validation paths
- review-state plumbing is debug-only and review-only
- browser and emulator evidence is captured in explicit route/state pairs rather than one ambiguous screenshot per route
- touched routing, fixture-selection, or review-helper logic has >=80% automated coverage

### Phase 2. Fixed Bottom Primary Actions And Shared Shell Integration

Dependency: Phase 1

Goal:

- align Tunnel and Flash with the prototype's bottom execution hierarchy by moving route-primary actions into the fixed shell action zone

Stages:

1. `P2-S1` Add failing tests for Tunnel/Flash bottom-action ownership, CTA semantics, and absence of duplicate in-flow primary CTAs.
   - Scope limit: <=150 lines changed
   - Dependency: Phase 1
2. `P2-S2` Refactor Android scaffold usage so Tunnel and Flash provide route-owned fixed bottom actions through `TaskDestinationScaffold.bottomAction`.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Refactor preview shell states for Tunnel and Flash so the same fixed-action hierarchy exists in browser review.
   - Scope limit: <=100 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- `Start tunnel` and `Start flash` live in the fixed bottom action zone rather than inside task-body button stacks
- secondary actions remain task-local and compact
- no route-specific scaffold fork is introduced
- browser and emulator evidence show the CTA hierarchy materially closer to the prototype
- touched shell/action-slot code has >=80% automated coverage

### Phase 3. Tunnel Task Surface Reconstruction

Dependency: Phase 2

Goal:

- rebuild Tunnel from a generic form layout into a bridge supervision surface that matches the prototype's information architecture

Stages:

1. `P3-S1` Add failing tests for Tunnel compact selector rows, endpoint visibility, status/log separation, and removal of cross-task controls.
   - Scope limit: <=150 lines changed
   - Dependency: Phase 2
2. `P3-S2` Refactor Tunnel preview state and Android page structure into serial-target strip, endpoint strip, compact action row, status block, and bridge log block.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Tighten Tunnel copy, iconography, and density while preserving runtime-driven lock/error semantics and review-state parity.
   - Scope limit: <=100 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- Tunnel no longer reads as a generic two-card settings form
- selected device, baud, endpoint, tunnel status, bridge log, and lock/error states are presented in prototype-like hierarchy
- monitor shell input and flash controls are absent from Tunnel
- browser and emulator evidence show materially improved Tunnel parity against the prototype screenshot and ASCII reference
- touched Tunnel page and related preview/helpers have >=80% automated coverage

### Phase 4. Flash Task Surface Reconstruction

Dependency: Phase 2

Goal:

- rebuild Flash into a guided firmware task that makes project selection, artifacts, progress, and result first-class surfaces

Stages:

1. `P4-S1` Add failing tests for Flash compact selectors, artifact/result visibility, progress stability, and cancellation affordance placement.
   - Scope limit: <=150 lines changed
   - Dependency: Phase 2
2. `P4-S2` Refactor Flash preview state and Android page structure into serial-target strip, project selector, artifact/erase summary, compact action row, progress block, and result/error block.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Tighten Flash copy, density, and iconography while preserving task-local selection, flashing safety affordances, and review-state parity.
   - Scope limit: <=100 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- Flash no longer reads as a generic project card plus button stack
- selected project, artifact summary, erase mode, progress, result/error, and cancel affordance are all first-class task surfaces
- project selection remains inside Flash rather than becoming a global or cross-route selection context
- browser and emulator evidence show materially improved Flash parity against the prototype screenshot and ASCII reference
- touched Flash page and related preview/helpers have >=80% automated coverage

### Phase 5. Shared Component Cleanup, Regression Safety, And Architect Closure

Dependency: Phases 3 and 4

Goal:

- close the remaining shared-shell drift, protect `monitor` from regression, and produce final architect-grade evidence for Tunnel and Flash

Stages:

1. `P5-S1` Add failing regression checks for shared task chrome, monitor non-regression, and final evidence completeness.
   - Scope limit: <=150 lines changed
   - Dependency: Phases 3 and 4
2. `P5-S2` Perform final shared-component cleanup limited to issues still visible in side-by-side comparison across Monitor, Tunnel, and Flash.
   - Scope limit: <=200 lines changed
   - Dependency: `P5-S1`
3. `P5-S3` Capture final preview/emulator runtime and prototype artifacts for Tunnel and Flash, update review notes, and record strict architect disposition.
   - Scope limit: <=100 lines changed
   - Dependency: `P5-S2`

Acceptance criteria:

- final evidence includes runtime and prototype screenshots for both Tunnel and Flash in preview and emulator
- shared shell/task-chrome adjustments do not regress Monitor fidelity or task ownership semantics
- unresolved differences, if any remain, are explicitly justified as runtime or platform constraints rather than silent drift
- architect review states whether Tunnel and Flash prototype fidelity are fully closed or exactly which items remain open
- touched shared helpers and validation logic have >=80% automated coverage where executable

---

## Cross-Phase Rules

- Keep Android Compose as the production UI and the repository preview as design-validation infrastructure.
- Keep Tunnel and Flash review states debug-only and review-only.
- Do not change `MonitorSessionRuntime` ownership semantics or task-local state boundaries to fake parity.
- Do not reintroduce a global selected-device, endpoint, or project scope.
- Do not fork `TaskDestinationScaffold`; use the optional shared action slot.
- Use TDD in every stage: add failing tests or deterministic validation hooks before implementation.
- Keep each Stage independently reviewable and within the code-size limit.
- Keep each Phase within <=500 lines total planned churn.
- Treat the current prototype screenshots and ASCII references as hard visual targets unless a runtime/platform constraint is explicitly proven and documented.
- Any shared task-chrome change triggered by this plan must keep `monitor` in the regression surface.
- Every phase must end with:
  - browser mobile review against the repository preview
  - emulator review against the Android implementation
  - side-by-side comparison against the current prototype artifacts
  - written notes distinguishing state mismatch, UI mismatch, and intentional constraint

---

## TDD And Coverage Strategy

TDD expectation:

- use unit tests for debug launch parsing, review-state selection, and preview fixture selection
- use Compose or instrumentation tests for fixed CTA placement, route-specific content visibility, compact selector presence, status/log/progress/result surfaces, and accessibility labels
- use deterministic preview assertions for state catalogs and route-specific shell composition where executable
- use regression tests to keep `monitor` protected when shared task-chrome primitives change

Coverage target:

- >=80% coverage for touched Android logic and executable preview/helpers in every phase
- when a phase is mainly structural UI, prefer semantics and routing assertions over brittle screenshot-only checks

Preferred validation commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest
```

Required visual validation per phase:

1. launch the repository preview locally and open the relevant Tunnel or Flash runtime/prototype state in mobile viewport
2. capture fresh preview screenshots under `.codex-artifacts/`
3. launch the Android app into the corresponding runtime/prototype state on emulator
4. capture fresh emulator screenshots under `.codex-artifacts/`
5. compare them against the current prototype screenshot and ASCII reference before phase closure

---

## Dependency Notes

- Phase 1 must land first because strict comparison is not meaningful while Tunnel and Flash only expose mismatched live or single-state evidence.
- Phase 2 depends on Phase 1 because bottom-action hierarchy should be judged on deterministic evidence, not arbitrary runtime emptiness.
- Phase 3 and Phase 4 both depend on Phase 2 because Tunnel and Flash content reconstruction should happen inside the final CTA hierarchy.
- Phase 5 depends on Phases 3 and 4 because final architect review is only meaningful after both route surfaces and shared primitives are stable.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan preserves the current route model and task-local ownership boundaries
- the plan explicitly reopens Tunnel and Flash as still-open fidelity work without disputing the broader shell progress already made
- the plan sequences deterministic review-state work before visual closure claims
- the plan uses the existing shared bottom action slot instead of authorizing route-specific scaffold forks
- the plan splits Tunnel and Flash reconstruction into separate route-focused phases because their information architecture is not interchangeable
- the plan keeps Monitor in the regression surface for any shared task-chrome cleanup
