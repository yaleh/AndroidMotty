# Proposal: Semantic Debug Entry Points for Android MOTTY

**Status:** Reviewed Draft  
**Date:** 2026-04-18  
**Scope:** debug-only semantic entry points, instrumentation routing, and observability for `AndroidMotty`  
**Repository Context:** Current runtime and UI validation already exist in `app/src/main/java/com/example/androidmotty/MainActivity.kt`, `app/src/main/java/com/example/androidmotty/app/AppShell.kt`, `app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt`, `app/src/androidTest/java/com/example/androidmotty/feature/monitor/TunnelFlowInstrumentedTest.kt`, and `docs/debug-and-test-strategy.md`.

---

## Background

The repository now has a clear debug-and-test strategy in `docs/debug-and-test-strategy.md`: prefer semantic, scriptable validation over fragile coordinate tapping. That document correctly identifies a current structural gap: the app can be launched, but cannot yet be driven directly to meaningful debug states through component-semantic entry points such as deep links, explicit debug intents, or debug broadcasts.

Today, the app exposes only a launcher `MainActivity` in `app/src/main/AndroidManifest.xml`. `MainActivity` simply creates `AppShell`, and `AppShell` builds a Compose `NavHost` with internal routes for `config`, `monitor`, `tunnel`, and `flash`. None of those routes are externally addressable through an intent contract. As a result:

- instrumentation must still navigate through the visible UI even when the actual target is only the monitor route
- real-device validation wastes time on repeated path setup instead of validating the actual behavior under test
- host-driven debug scripts fall back to `adb shell input tap/swipe` more often than they should
- OEM-specific restrictions become more painful because a test that only wants to reach `UsbMonitorScreen` must still reproduce the whole UI path first

This repository already demonstrates the right lower-level architecture for semantic testing:

- `MonitorSessionRuntime` is the single runtime authority for serial ownership and mode transitions
- Compose and instrumentation tests already exist and can consume structured entry points once they are available
- `docs/debug-and-test-strategy.md` already defines the desired direction and priority order

The missing piece is an explicit, debug-safe semantic control plane at the app boundary.

---

## Goals

This proposal aims to add a debug-only semantic entry-point layer that:

1. lets host tools and instrumentation jump directly to `config`, `monitor`, `tunnel`, or `flash`
2. allows tests to set core debug preconditions, especially service base URL and initial route, without replaying the full UI path
3. adds a small, auditable set of debug-only triggers that align with existing runtime boundaries instead of bypassing them
4. improves observability of route and session state during automated and manual validation
5. reduces dependence on raw coordinate-based ADB input for regular debug and regression work

Non-goals:

- exposing production-only exported components for arbitrary external control
- bypassing `MonitorSessionRuntime` to write directly to serial transport
- replacing instrumentation, UI Automator, or unit tests with shell commands
- introducing a second navigation stack separate from `AppShell`
- creating a general-purpose in-app developer console in this iteration

---

## Design

## 1. Add a Debug Intent Contract at the App Boundary

The app should accept a limited debug contract through `MainActivity` and `AppShell` rather than by inventing ad hoc test-only code inside screens.

That contract should be debug-only in practice and support at least:

- initial route selection: `config`, `monitor`, `tunnel`, `flash`
- optional base URL override
- optional request to land on the monitor screen in a known testable configuration

The contract can be expressed either through:

- explicit extras on the existing `MainActivity`, or
- a debug-only deep link that still resolves back into `MainActivity`

The critical architectural constraint is that intent parsing should stop at app-shell state and navigation. It must not mutate serial runtime state directly inside the activity.

## 2. Keep Route Control in `AppShell`

`AppShell` already owns route construction and initial navigation. That is the correct place to consume parsed debug routing state.

Expected responsibilities:

- compute the start destination using persisted config plus optional debug overrides
- inject a debug-selected base URL through the same configuration seam already used by normal startup, without confusing temporary debug override with persisted user config
- keep the route graph unchanged from the screen perspective so existing UI tests remain meaningful

This preserves one navigation authority instead of introducing a parallel debug router.

One implementation constraint is already visible in the current code: `ServiceConfigStore` remains centered on persisted default-endpoint storage, even after later history support was added. The first iteration should therefore distinguish clearly between:

- persisted base URL chosen by the user, and
- temporary debug override applied for the current launch or test

The proposal does not require a specific type shape yet, but it explicitly rejects silently persisting every debug override as if it were normal user intent.

## 3. Add Debug Broadcasts Only for Narrow, High-Value Actions

Broadcast-based triggers are useful for host-driven scripts, but they are also the easiest place to overreach architecturally. The allowed broadcast scope should therefore remain narrow.

Recommended actions:

- set or clear the configured base URL
- request route navigation to `config`, `monitor`, `tunnel`, or `flash`
- request a diagnostic dump of current route and high-level session state into logs

Rejected actions for this proposal:

- direct monitor-send writes
- tunnel bridging control that bypasses the existing UI/runtime path
- flash execution from broadcast without going through the existing runtime-owned flow

If a broadcast wants to influence monitor behavior, it should do so by moving the app into a screen and state from which the existing runtime can be exercised, not by bypassing the runtime.

There is another repository-specific constraint here: `AndroidUsbSerialManager` already uses an internal package-scoped USB permission broadcast action. Debug broadcasts must use their own clearly namespaced actions and must not overload or interfere with the existing USB permission receiver path.

## 4. Treat Deep Links as Route Entry Points, Not Behavior Shortcuts

Deep links are appropriate when the desired operation is effectively navigation. They are not appropriate as a hidden transport command path.

For this repository, deep links should map only to:

- entering `config`
- entering `monitor`
- entering `tunnel`
- entering `flash`
- optionally preloading a base URL or a small debug route argument

That makes deep links useful for:

- instrumentation setup
- manual device validation
- external command-line launch scripts

It also keeps the external contract small enough to reason about.

## 5. Expand Observability Alongside Entry Points

Semantic entry points are only useful if failures become easier to diagnose. The same phase should therefore add structured diagnostics around:

- activity launch route
- whether a debug base URL override was applied
- which screen the app navigated to
- current monitor owner and connection state when a debug dump is requested

This does not require a large logging system. A few stable log tags and consistent messages are sufficient.

Observability should remain additive. It must not become a second state source that diverges from `AppShell` or `MonitorSessionRuntime`.

## 6. Keep Production Risk Low by Containing Scope to Debug Builds

The feature is primarily for testing and debugging. The safest implementation should therefore prefer one of these containment approaches:

- debug-only manifest declarations under `src/debug`
- runtime guards that ignore debug intents or broadcasts in non-debug builds
- both, where reasonable

This matters because exported receivers or deep links can accidentally enlarge the production surface area if not constrained.

---

## Tradeoffs

## Option A: Add debug intent extras plus debug broadcast receiver

Pros:

- covers both host-driven launch and in-process state setup
- aligns well with `adb shell am start` and `adb shell am broadcast`
- avoids building a second UI solely for debugging

Cons:

- requires careful containment so production surface does not expand unintentionally
- adds some routing and observability code to app startup

Conclusion: recommended.

## Option B: Add only a debug deep link

Pros:

- simplest externally visible contract
- easy to trigger from shell

Cons:

- weaker for post-launch debug control
- less convenient for setting config or emitting structured diagnostics

Conclusion: acceptable but incomplete.

## Option C: Add a dedicated debug-only activity for every screen

Pros:

- explicit and easy to script

Cons:

- duplicates app-shell routing concerns
- higher maintenance cost
- risks diverging from the real production navigation path

Conclusion: reject as the default approach. A single debug host activity is acceptable only if route/intents prove insufficient.

## Option D: Continue relying primarily on UI taps and swipes

Pros:

- no app changes required

Cons:

- fragile across layout and OEM changes
- slow to run
- poor failure diagnostics
- contradicts the repository strategy document

Conclusion: reject.

---

## Risks

## 1. Production Surface Expansion

Exported debug receivers or deep links can accidentally remain active in release builds.

Mitigation:

- prefer `src/debug` manifest additions
- verify release build behavior remains unchanged
- keep the action set narrow and explicit

## 2. State Drift Between Debug Entry Points and Real Navigation

If debug entry points set internal state in a way normal UI flows never do, tests may stop representing real behavior.

Mitigation:

- route through `AppShell`
- keep persisted config and navigation using the same seams as normal startup
- do not bypass `MonitorSessionRuntime`

## 3. Debug Commands Becoming a Parallel Control Plane

Broadcasts or deep links can become a shadow API if they accumulate too many powers.

Mitigation:

- limit scope to route selection, base URL setup, and diagnostics
- reject direct transport-control shortcuts in this proposal

## 4. OEM Variability Still Affecting Some Flows

Semantic entry points reduce but do not eliminate OEM restrictions, especially around USB permission dialogs and cross-app transitions.

Mitigation:

- continue using UI Automator for system UI
- continue using `dumpsys` and `logcat` for failure diagnosis
- treat semantic entry points as setup accelerators, not universal automation replacements

---

## Architect Review Result

The proposal direction is accepted with these constraints:

1. All semantic debug entry points must remain debug-only in behavior and preferably in manifest exposure.
2. Navigation control must continue to flow through `MainActivity` and `AppShell`; no screen may become a standalone debug router.
3. Broadcast actions must not bypass `MonitorSessionRuntime` or write directly to serial transport.
4. Temporary debug base URL override must remain distinguishable from persisted user configuration; the feature must not silently rewrite normal config as a side effect of every debug launch.
5. The first iteration should focus on route selection, base URL override, and structured diagnostics. It must not expand into a full remote-control protocol for the app.
6. Observability must be tied to real app state, not a parallel debug cache.

With those constraints, semantic debug entry points are architecturally consistent with the current repository and directly implement the direction already documented in `docs/debug-and-test-strategy.md`.

---

## Conclusion

Android MOTTY should add a small, debug-only semantic entry-point layer centered on `MainActivity` and `AppShell`, supplemented by narrow debug broadcasts and structured diagnostics. This is the correct next step for turning the repository's testing strategy from documentation into executable practice.

The feature should improve route setup, configuration injection, and failure diagnosis without weakening runtime boundaries or turning the app into a loosely controlled shell target. That balance is what will make future instrumentation and real-device validation both faster and more trustworthy.
