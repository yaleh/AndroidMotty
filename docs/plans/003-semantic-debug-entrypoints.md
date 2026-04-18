# Plan: Semantic Debug Entry Points for Android MOTTY

**Plan ID:** 003  
**Date:** 2026-04-18  
**Proposal:** `docs/proposals/proposal-semantic-debug-entrypoints.md`

---

## Phase Overview

### Phase 1. Debug Route Contract

Dependency: existing `MainActivity`, `AppShell`, and service-config flow

Goal:

- introduce a debug-safe route/base-URL contract that can be parsed at app startup without bypassing normal navigation seams

Stages:

1. `P1-S1` Add failing unit tests for debug route parsing, route validation, and temporary base-URL override semantics.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Add a small app-boundary model/parser for debug launch arguments and wire `MainActivity` to pass parsed debug state into `AppShell`.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Update `AppShell` start-destination/config resolution to honor the debug contract while preserving persisted user config semantics.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- app launch can request `config`, `projects`, or `monitor` semantically through a debug contract
- invalid route/debug parameters fail closed rather than creating undefined navigation
- temporary debug base-URL override does not silently become permanent user configuration
- touched route/config logic has >=80% unit coverage

### Phase 2. Debug-Only External Entry Points

Dependency: Phase 1

Goal:

- expose narrowly scoped, debug-only deep-link and/or broadcast entry points for host-driven setup and diagnostics

Stages:

1. `P2-S1` Add failing instrumentation or manifest-level tests for debug entry-point availability and release-safe containment assumptions.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Add debug-only manifest/components under the appropriate source set and route them into the Phase 1 contract.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Add host-script validation notes and minimal device-driven checks proving the semantic entry points work without UI tapping.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- at least one semantic `am start` path can launch the app into a requested route
- at least one debug broadcast can set or clear app debug setup state or request diagnostics
- debug broadcast action names are distinct from the existing USB permission broadcast path
- entry points are isolated to debug behavior/build exposure and do not expand normal release behavior unintentionally

### Phase 3. Observability And Test Harness Integration

Dependency: Phases 1-2

Goal:

- make semantic entry points useful in practice by wiring diagnostics and updating the test workflow around them

Stages:

1. `P3-S1` Add failing tests for structured diagnostics and any reusable test helper layer that consumes the new entry points.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Implement stable log tags/diagnostic dumps for route resolution and high-level monitor session state, without introducing a second state source.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Update instrumentation/UI Automator workflow docs and real-device validation scripts to prefer semantic entry points over raw taps for regular regression work.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- diagnostics can confirm requested route, effective base URL source, and current monitor owner/state
- existing and new instrumentation can use semantic setup instead of replaying the full UI path where applicable
- the repository docs align with the implemented entry points and demote raw tap/swipe usage to fallback status
- touched logic and helpers meet >=80% coverage for changed code

---

## Cross-Phase Rules

- Keep `MonitorSessionRuntime` as the only owner of serial-port state transitions and writes. Debug entry points must not write directly to transport.
- Keep route control inside `MainActivity` plus `AppShell`; do not create per-screen standalone debug navigation flows unless the proposal is amended.
- Distinguish temporary debug override state from persisted `ServiceConfigStore` state.
- Do not reuse the existing USB permission broadcast action in `AndroidUsbSerialManager` for debug control.
- Prefer `src/debug` containment or equivalent runtime guards so debug-only entry points do not accidentally become a production control surface.
- Avoid introducing a remote-control protocol. This plan is limited to route selection, config override, and diagnostics.
- Each stage must stay independently reviewable and small enough to revert without destabilizing unrelated app behavior.

---

## TDD And Coverage Strategy

TDD expectation:

- write failing tests before adding route parsing, config override semantics, manifest entry points, and diagnostic formatting
- prefer host-side unit tests for parsing and state resolution
- use instrumentation only where Android component wiring itself must be proven
- use UI Automator only when a system UI or cross-app flow is part of the proof

Coverage target:

- >=80% coverage for touched parsing, route-resolution, and diagnostic logic in each phase
- prioritize deterministic unit coverage over flaky OEM-dependent end-to-end automation when both prove the same branch logic

Preferred validation commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon :app:testDebugUnitTest
.\gradlew.bat --no-daemon :app:assembleDebug
.\gradlew.bat --no-daemon :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest
```

Real-device validation expectations:

- validate semantic launch/setup on the connected Android phone with `adb shell am start` and, if implemented in the phase, `adb shell am broadcast`
- confirm that at least the monitor route can be reached without replaying the full visible UI path
- capture `uiautomator dump`, `dumpsys`, and/or `logcat` evidence showing the semantic request and resulting app state

---

## Dependency Notes

- Phase 1 must land first because both deep links and broadcasts need a stable route/config contract to target.
- Phase 2 depends on Phase 1 because Android component entry points should delegate to the same parser/state model rather than duplicate intent interpretation.
- Phase 3 depends on the first two phases because diagnostics and test harness updates are only meaningful after real semantic entry points exist.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan implements semantic debug entry points at the app boundary rather than inside screens
- the plan preserves `MonitorSessionRuntime` as the only transport authority
- the plan explicitly separates temporary debug override from persisted user config
- the plan treats debug broadcasts as narrow setup/diagnostic tools, not as a second control plane
- the plan keeps instrumentation and UI Automator as semantic consumers of the new entry points instead of replacing them
