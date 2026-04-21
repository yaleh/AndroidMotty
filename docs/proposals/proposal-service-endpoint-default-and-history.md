# Proposal: Default Service Endpoint And History For First-Run UX

**Status:** Reviewed Draft  
**Date:** 2026-04-21  
**Scope:** first-run service endpoint behavior, endpoint editing UX, and endpoint history persistence for `AndroidMotty`  
**Repository Context:** current startup/config behavior lives in [`AppShell.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt), [`ServiceConfig.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/config/ServiceConfig.kt), [`ServiceConfigStore.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/config/ServiceConfigStore.kt), and [`SharedPreferencesServiceConfigStore.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/config/SharedPreferencesServiceConfigStore.kt).

---

## Background

The current app treats the MOTTY service endpoint as a hard precondition for entering the product.

That behavior is visible in the current code:

- [`AppShell.startDestination`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) routes to `config` when `baseUrl` is null or blank.
- [`AppShell.effectiveBaseUrl`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) only considers persisted config and debug override; it does not fall back to a product default.
- [`ServiceConfigStore`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/config/ServiceConfigStore.kt) exposes only `loadBaseUrl()` and `saveBaseUrl(baseUrl)`, so the storage seam cannot represent history or multiple user environments.
- [`SharedPreferencesServiceConfigStore`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/config/SharedPreferencesServiceConfigStore.kt) persists exactly one `base_url`.
- [`ServiceConfig.DEFAULT_BASE_URL`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/config/ServiceConfig.kt) already exists, but it currently appears only as helper text in the config screen rather than as real startup behavior.

The user impact is concrete:

- first launch is blocked by a low-frequency environment setting
- users cannot see the main `monitor` surface immediately
- switching between common project endpoints requires retyping the URL every time

This is also in tension with existing product direction:

- [`proposal-task-oriented-ui.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-task-oriented-ui.md) and [`adr-task-oriented-ui-and-interaction-design.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/adr/adr-task-oriented-ui-and-interaction-design.md) make `monitor` the default operational entry when configuration is valid
- the current implementation interprets "valid configuration" as "user has already manually saved an endpoint"
- the repository already models service endpoint editing as settings semantics after setup, not as the main operating path

The current first-run gate therefore overweights configuration correctness relative to product discoverability.

---

## Goals

1. Remove the first-run hard stop that forces manual endpoint entry before users can see the main app.
2. Make the app launch into `monitor` on first run by using a product default endpoint.
3. Keep endpoint editing as a settings action instead of a mandatory onboarding step.
4. Add endpoint history so users can switch between common project environments without retyping.
5. Preserve explicit normalization and validation rules for endpoint values.
6. Preserve the existing distinction between temporary debug override and persisted user configuration.

Non-goals:

- changing the server API contract
- introducing automatic endpoint discovery on the network
- adding per-task endpoint override semantics beyond the existing debug-only override path
- changing monitor/tunnel/flash ownership rules

---

## Proposed Product Behavior

### 1. First Launch Uses A Built-In Default Endpoint

The app should no longer treat "no persisted endpoint" as a blocking error.

Recommended product default:

- `http://localhost`

Expected behavior:

- if there is a valid debug override, use it temporarily
- else if there is a persisted user-selected endpoint, use it
- else use `ServiceConfig.DEFAULT_BASE_URL`
- with any effective endpoint available, launch directly into `monitor`

This changes the meaning of "missing configuration":

- "missing persisted config" is no longer a setup failure
- invalid or corrupted persisted endpoint data should be treated as absent for startup resolution, with diagnostics if helpful, rather than blocking entry into the app

### 2. Settings Still Own Endpoint Editing

The settings/config route remains the place to review and change the default service endpoint.

However, it should become:

- a secondary settings action during normal use
- a recovery/edit surface for endpoint changes
- the place where history is surfaced and managed

It should no longer be the mandatory first screen just because the user has never saved an endpoint before.

### 3. Endpoint History Becomes MRU-Based User Convenience

The app should persist a short "most recently used" endpoint history.

Recommended behavior:

- saving a normalized endpoint promotes it to the front of history
- duplicates are removed by normalized equality
- newest entry appears first
- history length is capped to a small fixed maximum such as 8 entries
- the active endpoint remains a single explicit current value, not an implicit "last history item" guess

This keeps the model simple:

- one active persisted endpoint
- one ordered history list
- optional built-in default presented as a candidate value even before any user saves occur

### 4. Built-In Default Must Not Pretend To Be User History

The built-in default should be available immediately, but it should not be silently written into persisted history on first launch.

That distinction matters because:

- product defaults may change in the future
- user history should represent deliberate choices, not internal fallback mechanics
- debug launches must not pollute the user's normal endpoint list

### 5. Failure Handling Moves To The Dependent Tasks

Using a default endpoint means some users may land on `monitor` or switch to `tunnel`/`flash` before the endpoint is actually reachable in their environment.

That is acceptable as long as the UI behaves coherently:

- app launch should still succeed
- endpoint-dependent operations should surface normal connection or load failures in context
- settings should remain easy to reach for correction or switching

The app should prefer "show the product, then let endpoint-dependent operations report their own failures" over "block the whole product behind configuration".

---

## Proposed Design

### 1. Extend The Configuration Model

The current store seam is too narrow for this product behavior.

`ServiceConfigStore` should evolve from a single-value persistence seam into a small endpoint configuration seam that can answer:

- what is the persisted active endpoint?
- what endpoint history exists?
- how should a new endpoint save update both active value and history?

One acceptable shape is:

- `loadBaseUrl(): String?`
- `saveBaseUrl(baseUrl: String)`
- `loadBaseUrlHistory(): List<String>`

The proposal intentionally keeps the write API narrow. `saveBaseUrl()` can remain the only mutation entry point if it is defined to update both active value and MRU history.

### 2. Keep Normalization Centralized

[`ServiceConfig.normalizeBaseUrl`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/config/ServiceConfig.kt) should remain the canonical normalization and validation boundary.

History behavior should rely on normalized values, not raw strings, so that:

- `http://localhost`
- `http://localhost/`
- ` http://localhost `

all resolve to the same stored endpoint.

### 3. Startup Resolution Uses A Three-Level Precedence Model

The startup effective endpoint should follow this precedence:

1. debug override
2. persisted active endpoint
3. built-in default endpoint

This remains consistent with [`proposal-semantic-debug-entrypoints.md`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-semantic-debug-entrypoints.md), which already requires temporary debug override to remain distinct from persisted user config.

### 4. History UI Should Be Compact And Explicit

The settings screen should show:

- the current editable endpoint field
- a clear save/apply action
- a compact list of recent endpoints that can be tapped to populate or activate the field

The design should avoid turning settings into a second complex navigator. This is a convenience affordance, not a full connection-profile management subsystem.

### 5. Reachability Is Not A Persistence Requirement

The app should validate endpoint syntax before save, but it should not require a successful network handshake at save time.

Reasons:

- endpoint availability may depend on Wi-Fi, VPN, tethering, or adb reverse state that changes over time
- forcing liveness validation in settings would make editing slower and more brittle
- the existing app already reports endpoint-related failures during real task execution

Syntactic validity is required at save time. Runtime reachability remains a task-time concern.

---

## Tradeoffs

## Option A: Keep The Current First-Run Blocking Config

Pros:

- simplest persistence model
- guarantees user explicitly sees the endpoint before any endpoint-dependent action

Cons:

- poor first-run UX
- contradicts the product goal of landing directly in the main operational surface
- makes low-frequency setup dominate high-frequency workflows
- offers no help for switching between common environments

Conclusion: reject.

## Option B: Auto-Persist The Default Endpoint On First Launch

Pros:

- simple startup logic
- stored configuration always exists after first launch

Cons:

- conflates product default with user intent
- makes future default changes harder to reason about
- pollutes history and persistence with values the user did not choose

Conclusion: reject as the primary design.

## Option C: Runtime Fallback Default Plus Explicit MRU History

Pros:

- best first-run UX
- preserves the distinction between product fallback and user choice
- supports common environment switching with low implementation complexity
- aligns with the existing "settings semantics, not main path" direction

Cons:

- adds some persistence and test complexity
- requires updating startup tests, settings UI, and documentation assumptions

Conclusion: recommended.

---

## Risks

## 1. `http://localhost` May Not Reach The Intended Host In Real Android Use

On Android, `localhost` refers to the device itself, not the developer workstation or a remote lab server.

That means the default will only work in environments where:

- the server actually runs on-device
- an adb reverse or similar forwarding mechanism is established
- some future architecture makes `localhost` meaningful

Mitigation:

- treat the default as a product default, not as a guarantee of reachability
- keep switching/editing easy
- ensure task-time failures are clear and actionable
- document this explicitly in proposal and plan review notes

This is the largest product risk in the proposal. It is accepted intentionally because the requested product direction values first-run continuity and future default flexibility more than guaranteed immediate connectivity in today's Android deployment shape.

## 2. History Can Drift Into Hidden Global Scope

If future changes let tunnel or flash silently rewrite the active endpoint without explicit user action, the app will recreate ambiguous global behavior.

Mitigation:

- keep endpoint changes explicit in settings or deliberate save actions
- preserve debug override as non-persisted
- do not introduce silent task-local persistence side effects

## 3. Store Migration Could Break Existing Users

The current implementation stores only `base_url`.

Mitigation:

- keep reading the existing key as the active endpoint during migration
- add history storage in a backward-compatible way
- ensure no migration step deletes the existing saved endpoint

## 4. Settings UI Could Become Overbuilt

A history feature can easily grow into profile management, pinning, labels, or validation workflows that exceed the current need.

Mitigation:

- keep the scope to ordered URL history only
- defer labels, favorites, connectivity badges, and profile metadata unless a new proposal justifies them

---

## Architect Review Focus

The most important architecture checks for this proposal are:

1. confirm the startup fallback does not violate the debug override contract
2. confirm the new store seam stays small and does not grow into generic profile management
3. confirm task pages continue to treat endpoint reachability as runtime state, not onboarding state
4. confirm `http://localhost` is accepted intentionally as a product default even though it may not be reachable in many current Android deployments

---

## Architect Review Result

The proposal direction is accepted with these constraints:

1. Startup fallback must not silently persist `http://localhost` as if the user had explicitly chosen it.
2. Debug deep-link or intent overrides must continue to take precedence over persisted config for the current launch only and must not enter MRU history.
3. Endpoint history must remain a small ordered URL list, not expand into named profiles, tags, or task-local endpoint scopes.
4. Save-time validation must stay syntactic only; endpoint reachability belongs to runtime task behavior.
5. Existing persisted `base_url` users must continue to work without destructive migration.
6. The plan must explicitly acknowledge that `http://localhost` is a product default with known current-environment reachability limitations on Android.

---

## Conclusion

`AndroidMotty` should stop forcing first-run endpoint input, adopt `http://localhost` as the built-in default effective endpoint, and add a small MRU endpoint history so users can switch environments quickly. This preserves the current task-oriented product direction, removes an unfriendly onboarding gate, and keeps endpoint editing in settings where it belongs.
