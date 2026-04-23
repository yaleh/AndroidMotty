# Plan: Shell Boundary And Endpoint Contract

**Plan ID:** 011  
**Date:** 2026-04-22  
**Proposal:** `docs/proposals/proposal-shell-boundary-and-endpoint-contract.md`

---

## Phase Overview

### Phase 1. Shell Boundary Reset

Dependency: `010-ui-shell-consistency-and-evidence-hygiene`

Goal:

- stop Android from rendering app chrome into the status-bar region and realign shared shell spacing with that bounded window

Stages:

1. `P1-S1` Add failing tests for the new shell-boundary contract and identify stale edge-to-edge assumptions in Android shell code.
   - Scope limit: <=150 lines changed
   - Dependency: none
2. `P1-S2` Remove edge-to-edge from the activity and simplify shared scaffold inset handling so the bounded app window still preserves bottom-nav behavior.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Tighten shared top spacing for task and settings routes so the first major card lands earlier without reintroducing status-bar contact.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- Android no longer paints app background behind the status bar
- `monitor`, `tunnel`, `flash`, and `settings` all start inside the bounded app window
- top spacing is visibly tighter than the post-010 screenshots
- touched shell logic reaches >=80% automated coverage where executable

### Phase 2. Endpoint Contract Unification

Dependency: Phase 1

Goal:

- make `tunnel` and `flash` expose backend context through one shared visual and interaction contract

Stages:

1. `P2-S1` Add failing tests for compact endpoint formatting and shared endpoint-panel expectations in Android and preview seams where executable.
   - Scope limit: <=180 lines changed
   - Dependency: Phase 1
2. `P2-S2` Refactor task-page primitives to replace route-specific endpoint strips with one shared endpoint context panel.
   - Scope limit: <=220 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Update preview shell content so tunnel and flash reflect the same endpoint hierarchy, wording, and affordance semantics as Android.
   - Scope limit: <=180 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- `tunnel` and `flash` use one shared endpoint component contract
- compact endpoint text is used consistently and remains understandable
- endpoint affordance semantics match across both routes
- preview and Android agree on endpoint hierarchy and copy direction
- touched endpoint formatting and preview catalog logic reaches >=80% automated coverage where executable

### Phase 3. Browser Validation, Evidence Refresh, And Closure

Dependency: Phases 1 and 2

Goal:

- verify the new shell boundary and endpoint contract against the browser preview and refresh evidence for strict review

Stages:

1. `P3-S1` Re-run targeted unit tests and produce a fresh debug build for validation.
   - Scope limit: <=100 lines changed
   - Dependency: Phases 1 and 2
2. `P3-S2` Visit `tunnel`, `flash`, and `settings` in browser mobile mode, capture fresh preview screenshots, and compare them against the updated contract.
   - Scope limit: <=120 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Update review notes with dated evidence and a strict architect disposition covering residual drift, if any.
   - Scope limit: <=150 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- fresh preview evidence exists for the touched routes
- review notes cite the dated evidence set directly
- architect closure explicitly states whether any residual drift remains

---

## Cross-Phase Rules

- Use TDD in every phase before production edits land.
- Treat “app must not touch the status bar” as a hard requirement, not a visual preference.
- Do not reintroduce one-off route-specific endpoint surfaces.
- Keep route-specific operational panels separate from the shared endpoint contract.
- Use browser mobile-mode review before closing every phase.

---

## Test Strategy

TDD expectation:

- write failing tests first for shell-boundary helpers, spacing assumptions where executable, compact endpoint formatting, and preview state expectations
- prefer deterministic unit assertions over screenshot-only reasoning

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest --tests com.example.androidmotty.app.AppShellTest --tests com.example.androidmotty.app.MobilePreviewCatalogTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug
```

Manual validation expectations:

1. open preview in mobile mode for `tunnel`, `flash`, and `settings`
2. confirm the shell begins below the browser safe-top framing used by the preview
3. confirm tunnel and flash endpoint cards look like peers in one component family
4. compare fresh preview evidence against the proposal acceptance direction before closure

---

## Review Notes

- This plan intentionally supersedes the specific Plan 010 rule that preserved edge-to-edge styling.
- The new contract is narrower and stricter: bounded shell first, then consistent endpoint context.
- Closure is not complete until browser evidence and architect review notes are refreshed for the touched routes.
