# Proposal: Shell Boundary And Endpoint Contract

**Status:** Draft  
**Date:** 2026-04-22  
**Scope:** remove app rendering from the Android status-bar region, unify endpoint presentation across `tunnel` and `flash`, and tighten preview/device visual parity for shell-level review

## Background

Plan `010-ui-shell-consistency-and-evidence-hygiene` fixed content overlap, navigation consistency, monitor evidence state, and artifact hygiene. Real-device review after that closure still shows two shell-level defects:

1. route content starts below the status bar, but the app background still paints underneath it because Android still runs edge-to-edge
2. `tunnel` and `flash` both expose server context, but they do so with different hierarchy, wording, and affordance signals

The current evidence set that demonstrates these issues is:

- [2026-04-22-device-tunnel-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-tunnel-prototype-current.png)
- [2026-04-22-device-flash-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-flash-prototype-current.png)
- [2026-04-22-device-settings-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-settings-current.png)
- [2026-04-22-preview-tunnel-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-tunnel-prototype-current.png)
- [2026-04-22-preview-flash-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-flash-prototype-current.png)
- [2026-04-22-preview-settings-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-settings-current.png)

## Goals

Primary goals:

1. stop the app surface itself from extending into the Android status-bar region
2. define one shared endpoint context contract for `tunnel` and `flash`
3. make endpoint presentation easier to scan on mobile by preferring compact host-first labeling
4. keep browser preview predictive of Android shell spacing and endpoint hierarchy

Secondary goals:

1. reduce the heavy empty band above first content on device
2. remove misleading affordance differences between `tunnel` and `flash`
3. keep follow-on visual review deterministic with fresh dated evidence

Non-goals:

- redesigning route ownership or bottom navigation
- changing monitor runtime or flash transport behavior
- replacing the dark theme
- turning settings into a full environment dashboard

## Problem Statement

### 1. The App Still Visually Occupies The Status-Bar Region

`MainActivity` still calls `enableEdgeToEdge()`. Shared scaffolds moved content below system chrome, but the app background still paints beneath status icons.

Result:

- the status bar appears fused to the app instead of clearly separated
- dark surfaces make system icons feel visually embedded in app chrome
- `settings` looks especially top-heavy because the empty strip has no task card to visually justify it

The intended product rule is now stricter than Plan 010: the app should not touch the status-bar region at all.

### 2. Tunnel And Flash Do Not Share One Endpoint Contract

`tunnel` and `flash` both depend on the same configured backend, but their endpoint surfaces do not communicate that consistently.

Result:

- one page suggests an actionable environment control while the other suggests passive informational text
- the two routes do not look like peers in the same shell system
- full raw URLs are harder to scan than a compact host-first label on mobile

### 3. Preview Still Uses A Simpler Shell Than Android

Preview currently shows the right screens and routes, but it does not yet encode the intended shell boundary and shared endpoint-card contract precisely enough for strict visual review.

Result:

- browser review can miss shell-level drift
- tunnel/flash comparison remains partially narrative instead of contract-driven

## Proposed Design

### 1. Remove Edge-To-Edge For The App Window

Adopt a hard shell boundary:

- stop enabling edge-to-edge in `MainActivity`
- let the window begin below the system status bar
- keep route content spacing intentional inside that bounded window instead of compensating with extra safe-area padding

This is simpler and more robust than keeping edge-to-edge and trying to visually fake separation.

### 2. Introduce One Shared Endpoint Context Panel

Create one reusable endpoint panel used by both `tunnel` and `flash`.

Rules:

- same iconography
- same title and supporting copy pattern
- same compact-first endpoint value formatting
- same trailing affordance semantics
- same empty-state text when no endpoint is configured

The affordance should communicate configuration editing, not external launch.

### 3. Prefer Compact Endpoint Presentation

Display endpoint context in two levels:

- primary line: compact host-first label such as `api.motty.local:8443`
- secondary line: full normalized URL only when needed by the surface design

This keeps environment context legible without turning the card into an unreadable monospace string block.

### 4. Tighten Top Rhythm In Android And Preview Together

Once the status-bar boundary is removed, reduce excess top spacing so first content lands earlier on screen, especially for `settings`.

## Tradeoffs

### Option A: Keep Edge-To-Edge And Tint The Status-Bar Background

Pros:

- preserves full-screen styling

Cons:

- still violates the new requirement that the app not touch the status bar
- keeps shell behavior dependent on OEM status-bar treatment
- invites more inset patching later

Recommended decision: reject.

### Option B: Disable Edge-To-Edge And Use A Shared Endpoint Contract

Pros:

- matches the requested shell boundary exactly
- simplifies Android layout reasoning
- makes tunnel/flash comparisons more coherent

Cons:

- requires updating both Android and preview shell assumptions
- gives up intentional full-screen styling from the previous plan

Recommended decision: adopt.

## Risks

1. removing edge-to-edge could leave redundant top inset logic in shared scaffolds
2. endpoint-panel unification could accidentally collapse route-specific copy into generic filler
3. compact endpoint formatting could hide important information if truncation rules are sloppy

## Mitigations

- add tests for shell boundary helpers and endpoint formatting before implementation
- keep route-specific status and project panels separate while sharing only the endpoint contract
- verify preview and Android with fresh screenshots after each phase

## Acceptance Direction

This proposal is successful only when:

- Android no longer paints the app behind the status bar
- first visible content starts without a large synthetic dark band
- `tunnel` and `flash` show endpoint context through one shared contract
- endpoint cards read consistently and compactly on mobile
- preview and Android evidence both reflect the new shell boundary and endpoint hierarchy
