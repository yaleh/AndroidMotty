# Plan: Default Service Endpoint And History For First-Run UX

**Plan ID:** 008  
**Date:** 2026-04-21  
**Proposal:** `docs/proposals/proposal-service-endpoint-default-and-history.md`

---

## Phase Overview

### Phase 1. Default Endpoint Startup Resolution

Dependency: existing `ServiceConfig`, `ServiceConfigStore`, `AppShell`, and debug launch override flow

Goal:

- remove the first-run config gate by resolving an effective endpoint from debug override, persisted value, or built-in default

Stages:

1. `P1-S1` Add failing unit tests for startup resolution and route selection when persisted config is missing.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Update `ServiceConfig` and `AppShell` so missing persisted endpoint falls back to `http://localhost` without persisting it.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Update diagnostics and settings-entry semantics so startup continues into `monitor` while preserving debug override precedence.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- first launch with no persisted endpoint starts in `monitor`
- effective endpoint precedence is `debug override > persisted endpoint > built-in default`
- invalid or corrupted persisted endpoint values are treated as absent for startup resolution instead of forcing `config`
- built-in default is not silently written into persisted storage during startup
- debug override remains temporary and does not rewrite persisted user config
- touched startup/config logic has >=80% unit coverage

### Phase 2. Endpoint History Persistence

Dependency: Phase 1

Goal:

- extend the configuration storage seam to support MRU endpoint history while preserving backward compatibility with the existing single-value key

Stages:

1. `P2-S1` Add failing unit tests for history loading, MRU ordering, normalization-based deduplication, size cap, and legacy-key compatibility.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Extend `ServiceConfigStore` and `SharedPreferencesServiceConfigStore` to read and write active endpoint plus MRU history.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Add migration-safe behavior proving existing `base_url` values remain the active endpoint after the history feature lands.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- saving an endpoint updates the active value and promotes it to the front of history
- history entries are normalized and deduplicated
- history length is capped to a small fixed maximum
- existing installs with only `base_url` continue to load correctly
- debug override does not enter persisted history
- touched persistence code has >=80% unit coverage

### Phase 3. Settings UI For Endpoint Editing And History

Dependency: Phase 2

Goal:

- surface the new endpoint model in settings without reintroducing first-run blocking behavior or overbuilding profile management

Stages:

1. `P3-S1` Add failing UI tests for settings rendering: current endpoint field, save action, default hint behavior, and recent-endpoint list interaction.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Update the settings/config composable to display recent endpoints compactly and let users apply a saved endpoint without retyping.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Tighten copy and interaction details so the UI makes clear that `http://localhost` is a default candidate, not proof of reachability.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- settings remains reachable as an edit/recovery surface, not a mandatory onboarding step
- current endpoint can be edited and saved from the settings route
- recent endpoints are visible and usable with compact interaction
- the UI does not imply that the built-in default is guaranteed reachable
- changed UI logic has >=80% coverage across unit and Compose/instrumentation tests for touched code

### Phase 4. Runtime Validation And Documentation Alignment

Dependency: Phases 1-3

Goal:

- align runtime behavior, tests, and local documentation with the new first-run and endpoint-history semantics

Stages:

1. `P4-S1` Update proposal-adjacent tests and docs assumptions that currently say missing config must route to `config`.
   - Scope limit: <=200 lines changed
   - Dependency: Phases 1-3
2. `P4-S2` Add validation notes covering first launch, settings-based endpoint switching, and fallback behavior when the default endpoint is unreachable.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Verify the final behavior remains consistent with debug-entrypoint semantics and task-oriented UI direction.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- stale tests and docs no longer describe first-run endpoint entry as mandatory
- validation notes clearly describe `http://localhost` as the built-in default and its Android reachability caveat
- debug-entrypoint behavior remains consistent with the updated endpoint precedence model
- documentation and tests describe one coherent startup/config model

---

## Cross-Phase Rules

- Keep `http://localhost` as the built-in default endpoint until a later proposal changes it.
- Do not silently persist the built-in default during startup fallback.
- Do not let debug override values enter MRU history or overwrite persisted config unless a normal save action occurs.
- Keep the history model to ordered URL strings only. Do not add labels, favorites, or profile metadata in this plan.
- Preserve backward compatibility with the existing `base_url` SharedPreferences key.
- Treat endpoint syntax validation and endpoint reachability as separate concerns.
- Treat invalid persisted endpoint data as recoverable startup state, not as a reason to block the whole app.
- Keep settings as the endpoint editing surface; do not reintroduce a mandatory onboarding gate solely for missing persisted config.

---

## TDD And Coverage Strategy

TDD expectation:

- write failing tests before changing startup resolution, store behavior, and settings interactions
- prefer unit tests for resolution precedence, normalization, migration, and MRU persistence logic
- use Compose or instrumentation tests for settings history rendering and tap-to-apply behavior

Coverage target:

- >=80% coverage for touched startup, persistence, and settings state code in each phase
- focus on deterministic tests around resolution precedence and MRU semantics before broader UI validation

Preferred validation commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon :app:testDebugUnitTest
.\gradlew.bat --no-daemon :app:assembleDebug
.\gradlew.bat --no-daemon :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest
```

Runtime validation expectations:

- verify that a clean install with no saved endpoint launches directly into `monitor`
- verify that saving endpoints creates usable MRU history
- verify that selecting a recent endpoint updates the active persisted endpoint only through explicit user action
- verify that debug deep-link or intent overrides still remain temporary
- capture notes when `http://localhost` is unreachable so the product behavior is evaluated as designed, not as a hidden regression

---

## Dependency Notes

- Phase 1 must land first because all later behavior depends on the new effective-endpoint resolution model.
- Phase 2 depends on Phase 1 because history storage must compose with the final startup precedence contract.
- Phase 3 depends on Phase 2 because the settings UI should render the real persisted history model, not a temporary placeholder.
- Phase 4 depends on Phases 1-3 because documentation and validation must describe the final integrated behavior rather than an intermediate state.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan implements the proposal's recommended option: runtime fallback default plus explicit MRU history
- the plan keeps debug override semantics temporary and non-persisted
- the plan explicitly preserves backward compatibility with the existing `base_url` key
- the plan records the architectural caveat that `http://localhost` is a chosen product default, not a guaranteed reachable Android host target
- the plan keeps scope limited to default resolution, MRU history, and settings UX rather than expanding into connection profiles
