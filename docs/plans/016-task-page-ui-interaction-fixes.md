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
