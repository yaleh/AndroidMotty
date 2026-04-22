# Mobile UI Spec

Date: 2026-04-19  
Plan: `docs/plans/005-mobile-frontend-alignment.md`  
Proposal: `docs/proposals/proposal-mobile-frontend-alignment.md`

## Purpose

This spec defines the repository-owned mobile baseline used for browser review and Android Compose alignment.

It is a visual-system contract, not a production-runtime contract.

## Canonical Screens

The browser preview must expose deterministic states for:

- `monitor`
- `tunnel`
- `flash`
- `settings`

The preview entrypoint is `preview/mobile/index.html` and each screen is addressable through `?screen=<name>`.

## Review Viewport

- viewport: `390x844`
- device mode: mobile
- review targets:
  - repository preview at `preview/mobile/index.html`
  - localhost prototype at `http://localhost:3003/`

## Visual Rules

### Shell

- fixed dark operational palette
- blue primary emphasis, not default Material purple
- rounded elevated cards on a dark layered background
- one compact header with:
  - product title
  - configured service label
  - active base URL

### Tokens

- background: `#0A1220`
- primary surface: `#111C2E`
- raised surface: `#16243B`
- outline: `#294260`
- accent: `#4FB3FF`
- primary text: `#F4F7FB`
- secondary text: `#9EB4CC`

### Task Pages

- execution pages keep two stable regions:
  - compact serial/environment card
  - task content card
- task CTAs stay inside their own task context
- `monitor` keeps session status and log surfaces stable while owner/state changes
- `tunnel` keeps transport diagnostics and primary action in one compact card
- `flash` keeps project readiness, artifact summary, and progress in one compact card

### Settings

- `settings` uses the same shell tokens and card language
- `settings` does not imitate the execution-page CTA hierarchy when it would be misleading
- settings-specific labels must not reuse execution-only labels such as `Serial target`

## Runtime Boundary Rules

- browser preview remains visual-only
- browser preview must not duplicate Android production business logic
- Android Compose remains the production UI
- prototype interactions from `localhost:3003` are visual references unless Android runtime evidence exists

## Android Theme Rules

- task surfaces use a fixed dark palette
- dynamic colors are disabled for prototype-critical task surfaces
- bottom task navigation includes `monitor`, `tunnel`, `flash`, and `settings`
- settings remains reachable without introducing a cross-task selected-device scope
- shared route content must render below the status bar on Android devices while preserving edge-to-edge styling where intentional

## Browser Review Procedure

For each frontend phase:

1. open the repository preview in mobile viewport `390x844`
2. review `monitor`, `tunnel`, `flash`, and `settings`
3. open the localhost prototype in the same viewport
4. compare shell density, top-card structure, CTA placement, and task-card hierarchy
5. record:
   - reviewed screens
   - matching traits
   - intentional deviations
   - unresolved drift

## Intentional Deviations Allowed

- preview states may compress copy to stable review phrases instead of shipping labels
- Android runtime-only controls may be absent from the browser preview when they would imply fake behavior
