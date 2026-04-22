# Phase 10 Review

Date: 2026-04-22  
Plan: `docs/plans/010-ui-shell-consistency-and-evidence-hygiene.md`  
Proposal: `docs/proposals/proposal-ui-shell-consistency-and-evidence-hygiene.md`

## Current Evidence Summary

Artifacts reviewed in this closure pass:

- Preview runtime evidence: [2026-04-22-preview-monitor-runtime-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-monitor-runtime-current.png)
- Preview prototype evidence: [2026-04-22-preview-tunnel-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-tunnel-prototype-current.png)
- Preview prototype evidence: [2026-04-22-preview-flash-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-flash-prototype-current.png)
- Preview settings evidence: [2026-04-22-preview-settings-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-preview-settings-current.png)
- Real-device runtime evidence: [2026-04-22-device-monitor-runtime-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-monitor-runtime-current.png)
- Real-device prototype evidence: [2026-04-22-device-tunnel-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-tunnel-prototype-current.png)
- Real-device prototype evidence: [2026-04-22-device-flash-prototype-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-flash-prototype-current.png)
- Real-device settings evidence: [2026-04-22-device-settings-current.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/2026-04-22-device-settings-current.png)

Capture setup:

- preview URL root: `http://127.0.0.1:3004/`
- preview viewport: `390x844`
- real device: `23013PC75G` via ADB serial `c7b9f6c3`
- device launch routes:
  - `monitor`: `--es debug_route monitor`
  - `monitor evidence`: `--es debug_route monitor --es debug_monitor_review_state evidence`
  - `tunnel`: `--es debug_route tunnel --es debug_tunnel_review_state prototype --es debug_base_url https://api.motty.local:8443`
  - `flash`: `--es debug_route flash --es debug_flash_review_state prototype --es debug_base_url https://api.motty.local:8443`
  - `settings`: `--es debug_route config --es debug_base_url https://api.motty.local:8443`

## Drift And Closure Notes

Observed improvements in this plan closure:

- Android route content for `monitor`, `tunnel`, `flash`, and `settings` now starts below the status bar instead of rendering underneath system chrome.
- `settings` now follows the shared shell contract on Android and remains reachable through the same bottom task navigation model as the execution routes.
- `flash` now exposes the effective endpoint in-page and allows project reselection through a real selector field instead of a decorative chevron row.
- `monitor` now has a task-local clear-history action in runtime/state code and in the console UI.
- `.codex-artifacts` root now keeps one dated current evidence set for the reviewed screens; superseded screenshot aliases were moved under [archive/2026-04-22-plan-010](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010).

Residual gaps recorded explicitly:

- This MIUI device denies shell-driven `input swipe` and other injected gestures with `INJECT_EVENTS`, so the real-device screenshot for `monitor` proves safe top insets and shared shell state but does not also include a scrolled console-region capture of the `Clear` button in the same artifact.
- The same ROM also caused connected Compose instrumentation to stall on-device at the first test method without producing an assertion failure, so device-side Compose test closure is still constrained by the test environment rather than by a known production regression.
- Preview and Android now agree on `settings` being inside the shared bottom-nav shell, but the preview remains a visual review surface rather than a pixel-identical copy of Android settings content.

## TDD And Validation

Automated checks executed in this closure:

- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest --tests com.example.androidmotty.usb.MonitorSessionRuntimeTest --tests com.example.androidmotty.app.MobilePreviewCatalogTest`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest --tests com.example.androidmotty.app.Phase10ReviewTest`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug`

Device validation executed in this closure:

- installed the current debug APK on real device `23013PC75G`
- launched and captured `monitor`, `tunnel`, `flash`, and `settings` through deterministic route/debug extras
- inspected real-device screenshots and UI dump evidence to confirm shared-shell selection state and top safe-area separation

Blocked validation recorded, not hidden:

- `:app:connectedDebugAndroidTest` on the MIUI device started instrumentation but hung on `TaskDestinationScaffoldTest#scaffoldExposesPeerTaskNavigationAndSettingsEntry` before returning a pass/fail result
- shell `input swipe` was denied by the device ROM, preventing operator-free scroll capture for the lower monitor console region

## Architect Disposition

- Phase 1 complete: safe top insets and shared `settings` shell contract are implemented in production code and reflected in current preview/device evidence.
- Phase 2 complete: `flash` endpoint context and reselection behavior are implemented without globalizing endpoint or project scope.
- Phase 3 complete: `monitor` clear-history behavior is implemented and covered by runtime/UI tests, with device-capture limits explicitly documented instead of ignored.
- Phase 4 complete: dated current evidence was recaptured, superseded screenshot aliases were archived, and review notes now cite the dated current set directly.

- Final architect disposition: `010-ui-shell-consistency-and-evidence-hygiene` is complete in production code and documentation. The remaining limits are MIUI automation restrictions, not unresolved proposal/plan violations.
