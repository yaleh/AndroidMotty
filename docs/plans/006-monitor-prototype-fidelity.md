# Plan: Monitor Prototype Fidelity Closure

**Plan ID:** 006  
**Date:** 2026-04-20  
**Proposal:** `docs/proposals/proposal-monitor-prototype-fidelity.md`

---

## Phase Overview

### Phase 1. Deterministic Review State And Evidence Guardrails

Dependency: `005-mobile-frontend-alignment`

Goal:

- make strict prototype comparison meaningful by introducing deterministic review-state infrastructure and explicit evidence rules for `monitor`

Stages:

1. `P1-S1` Add failing tests for review-state routing or fixture selection, and document required `monitor` evidence pairs.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Implement preview and Android debug review-state plumbing for `monitor` without changing production runtime behavior.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Capture initial dual-state evidence and record unresolved visual drift in review docs.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- `monitor` has a deterministic prototype-parity review state in preview and Android validation paths
- the review state is debug/review-only and does not become the production default path
- review docs explicitly require both real runtime evidence and prototype-parity evidence
- touched routing or fixture-selection logic has >=80% automated coverage

### Phase 2. Shell Action Zone And Bottom Navigation Parity

Dependency: Phase 1

Goal:

- close the bottom-of-screen hierarchy gap by anchoring the primary CTA above tabs and making the tab bar materially closer to the prototype

Stages:

1. `P2-S1` Add failing tests for route-owned bottom action-slot behavior, anchored CTA semantics, and icon-first task navigation expectations.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Refactor `TaskDestinationScaffold` and preview shell to expose an optional fixed action zone above tabs without forking the shell per route.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Introduce icon-first bottom navigation treatment for preview and Android while preserving testable labels and route locking behavior.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- the `Connect`/`Disconnect` CTA is visually anchored above tabs rather than remaining in scroll-flow content
- the scaffold stays single-path with an optional route-owned action slot
- bottom navigation is icon-first and still accessible through semantic labels
- browser and emulator evidence show improved shell hierarchy parity against the prototype
- touched shell/navigation code has >=80% automated coverage

### Phase 3. Device Panel And Terminal Footer Fidelity

Dependency: Phase 2

Goal:

- replace the remaining text-led `monitor` affordances with prototype-like iconography and terminal chrome

Stages:

1. `P3-S1` Add failing Compose and preview tests for icon affordances, selector-chevron treatment, terminal chip behavior, and send-action semantics.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Refactor the top device panel in preview and Android to add device, permission, refresh, and selector iconography.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Rebuild the terminal footer in preview and Android as prompt + input region + line-ending chip + send icon action while preserving real input behavior.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- `monitor` no longer relies on literal `v`, text refresh buttons, or text-first send actions for core affordances
- the line-ending control reads as terminal chrome rather than a generic Material button
- the send action is visually icon-led but remains accessible and testable
- browser and emulator evidence show top-panel and footer parity materially closer to the prototype
- touched `monitor` page code has >=80% automated coverage

### Phase 4. Final Visual Closure And Architect Sign-Off

Dependency: Phase 3

Goal:

- close the remaining visual drift on `monitor` and produce a final architect-grade comparison outcome

Stages:

1. `P4-S1` Add failing validation hooks or assertions for final artifact capture and unresolved-drift reporting.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 3
2. `P4-S2` Perform final parity refinements in preview and Android, limited to issues still visible in side-by-side comparison.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Capture final browser and emulator screenshots, then update review docs with strict architect findings and final disposition.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- final evidence includes both runtime-state and prototype-parity screenshots for `monitor`
- unresolved differences, if any remain, are explicitly justified as runtime or platform constraints rather than silent drift
- architect review states whether `monitor` prototype fidelity is fully closed or exactly which items remain open
- touched validation/documentation helpers have >=80% coverage where executable

---

## Cross-Phase Rules

- Keep Android Compose as the production implementation.
- Keep `monitor` prototype-parity review state debug-only and review-only.
- Do not change `MonitorSessionRuntime` ownership semantics to fake visual parity.
- Do not fork `TaskDestinationScaffold` into separate per-route shell implementations.
- Use TDD in every stage: tests or deterministic validation hooks must fail before implementation.
- Every phase must end with:
  - browser mobile review against the repository preview
  - emulator review against the Android implementation
  - side-by-side comparison against the current prototype artifact
  - a strict architect-style completion check written into review notes
- Every recorded review must include exact artifact paths and viewport used.
- Keep each Stage independently reviewable and within the code-size limit.

---

## TDD And Coverage Strategy

TDD expectation:

- use unit tests for review-state selection and shell-slot gating logic
- use instrumentation/Compose tests for fixed CTA presence, icon semantics, terminal footer behavior, and accessibility labels
- use deterministic preview-state assertions for browser validation fixtures where executable logic exists

Coverage target:

- >=80% coverage for touched Android logic and executable preview/helpers in each phase
- if a change is primarily structural UI, increase semantics and route-state assertions rather than relying only on screenshots

Preferred validation commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest
```

Required visual validation per phase:

1. launch the repository preview locally and open the relevant `monitor` review state in mobile mode
2. capture a preview screenshot under `.codex-artifacts/`
3. launch the Android app into the corresponding `monitor` state on emulator
4. capture an emulator screenshot under `.codex-artifacts/`
5. compare both against the current prototype artifact and record differences before phase closure

---

## Dependency Notes

- Phase 1 exists first because visual closure cannot be judged fairly while evidence depends on mismatched runtime state.
- Phase 2 depends on Phase 1 because bottom action anchoring must be validated in deterministic screenshots.
- Phase 3 depends on Phase 2 because iconography and footer chrome should be tuned inside the final bottom-of-screen hierarchy.
- Phase 4 depends on Phase 3 because final parity review is only meaningful after the major shell and footer mismatches are removed.

---

## Review Notes

- This plan is intentionally narrow and should not be used to reopen broader `tunnel`, `flash`, or `settings` redesign work.
- The plan stays aligned with `005` by treating this as residual `monitor` closure work, not as a replacement for the broader mobile-alignment plan.
- The action-zone work is constrained to an optional shell slot so the code-size and architecture limits remain executable.
