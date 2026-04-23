# Phase 11 Review

Date: 2026-04-23  
Plan: `docs/plans/011-shell-boundary-and-endpoint-contract.md`  
Proposal: `docs/proposals/proposal-shell-boundary-and-endpoint-contract.md`

## Current Evidence Summary

Artifacts reviewed in this closure pass:

- Preview prototype evidence: [2026-04-23-preview-tunnel-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-23-preview-tunnel-prototype-current.png)
- Preview prototype evidence: [2026-04-23-preview-flash-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-23-preview-flash-prototype-current.png)
- Preview settings evidence: [2026-04-23-preview-settings-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-23-preview-settings-current.png)
- Emulator prototype evidence: [2026-04-23-emulator-tunnel-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-23-emulator-tunnel-prototype-current.png)
- Emulator prototype evidence: [2026-04-23-emulator-flash-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-23-emulator-flash-prototype-current.png)
- Emulator settings evidence: [2026-04-23-emulator-settings-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-23-emulator-settings-current.png)

Browser validation setup:

- preview URL root: `http://127.0.0.1:3004/`
- preview viewport: `390x844`
- routes reviewed:
  - `?screen=tunnel&state=prototype`
  - `?screen=flash&state=prototype`
  - `?screen=settings`

Android validation setup:

- device: `emulator-5554`
- launch contract:
  - `androidmotty://debug/launch?route=tunnel&tunnelReviewState=prototype&baseUrl=https%3A%2F%2Fapi.motty.local%3A8443`
  - `androidmotty://debug/launch?route=flash&flashReviewState=prototype&baseUrl=https%3A%2F%2Fapi.motty.local%3A8443`
  - `androidmotty://debug/launch?route=config&baseUrl=https%3A%2F%2Fapi.motty.local%3A8443`

## Drift And Closure Notes

Observed improvements verified in this closure:

- Android no longer paints app chrome into the status-bar region. The emulator evidence shows the system status bar separated above the bounded app window for `tunnel`, `flash`, and `settings`.
- Shared route spacing is tighter than the post-010 layout. `settings` now starts with the editable endpoint card near the top of the bounded window instead of below an oversized synthetic band.
- `tunnel` and `flash` expose endpoint context through one shared Android contract: same `Service endpoint` title, same compact host-first line, same full URL secondary line, and same edit affordance.
- Preview now reflects the same endpoint hierarchy and copy direction for `tunnel` and `flash`: compact endpoint first, full URL second, then edit semantics.
- Targeted connected tests are now stable across the emulator viewport after updating scroll-sensitive Compose assertions in `FlashTaskPageTest`; phase validation no longer depends on oversized-screen assumptions.

Residual drift reviewed strictly:

- Preview remains a simplified review surface rather than a pixel-identical Android clone, but the remaining differences are in presentation density, not in the shell-boundary or endpoint-contract rules governed by Plan 011.
- No residual implementation gap was found against the proposal or plan acceptance direction.

## TDD And Validation

Automated checks executed in this closure:

- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest --tests com.example.androidmotty.app.AppShellTest --tests com.example.androidmotty.app.MobilePreviewCatalogTest`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug`
- `$env:ANDROID_SERIAL='emulator-5554'; .\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.TunnelTaskPageTest,com.example.androidmotty.app.FlashTaskPageTest"`

Manual validation executed in this closure:

- visited `tunnel`, `flash`, and `settings` in browser mobile mode at `390x844`
- installed the fresh debug APK to `emulator-5554`
- deep-linked the emulator into `tunnel`, `flash`, and `settings` review states
- captured fresh emulator screenshots after launch-state verification
- compared preview and emulator evidence against the shell-boundary and shared endpoint-contract rules

Validation constraint recorded explicitly:

- a real device was available during the session, but Gradle-managed instrumentation installation to that device timed out. Phase closure therefore relies on explicit emulator evidence plus browser validation, not on silently partial device coverage.

## Architect Disposition

- Phase 1 complete: the bounded-window shell contract is implemented in production code, covered by focused tests, and verified in fresh preview and emulator evidence.
- Phase 2 complete: `tunnel` and `flash` use one shared endpoint context contract with compact-first formatting and aligned affordance semantics across Android and preview.
- Phase 3 complete: targeted unit tests, targeted connected tests, fresh browser evidence, fresh emulator evidence, and dated review notes are all current.

- Final architect disposition: Plan 011 is fully implemented for its stated scope. Residual differences between preview and Android are schematic only and do not violate the shell-boundary or endpoint-contract acceptance criteria.
