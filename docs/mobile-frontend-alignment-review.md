# Mobile Frontend Alignment Review

Date: 2026-04-19  
Plan: `docs/plans/005-mobile-frontend-alignment.md`  
Viewport: `390x844` mobile device mode

## Validation

- `.\gradlew.bat --no-daemon :app:testDebugUnitTest` passed.
- `.\gradlew.bat --no-daemon :app:assembleDebug` passed.
- `.\gradlew.bat --no-daemon :app:assembleDebugAndroidTest` passed.
- targeted connected instrumentation passed on emulator `Medium_Phone_API_36.0` for:
  - `DebugEntryPointsInstrumentedTest`
  - `TaskDestinationScaffoldTest`
  - `TaskPageStateIsolationTest`
  - `TunnelTaskPageTest`
  - `FlashTaskPageTest`
  - `UsbMonitorScreenTest`
  - `TunnelFlowInstrumentedTest`
- `TunnelFlowInstrumentedTest#openTunnelReachesTunneling_afterManualUsbPermissionIfNeeded` was skipped intentionally because it still requires a discoverable USB serial device and operator-approved USB permission.
- browser review was performed against:
  - repository preview `preview/mobile/index.html`
  - localhost prototype `http://localhost:3003/`
- screenshots captured under `.codex-artifacts/`:
  - `.codex-artifacts/mobile-preview-monitor.png`
  - `.codex-artifacts/prototype-monitor.png`
  - `.codex-artifacts/prototype-settings.png`

## Browser Comparison Notes

Screens reviewed:

- preview `monitor`
- preview `tunnel`
- preview `flash`
- preview `settings`
- prototype `monitor`
- prototype `flash`
- prototype `settings`

## Emulator Versus Prototype Visual Comparison

Artifacts reviewed:

- `.codex-artifacts/emulator-monitor.png`
- `.codex-artifacts/emulator-tunnel.png`
- `.codex-artifacts/emulator-flash.png`
- `.codex-artifacts/emulator-settings.png`
- `.codex-artifacts/prototype-monitor.png`
- `.codex-artifacts/prototype-settings.png`

Initial differences observed before the final TDD iteration:

- Android task pages had an oversized shell header with `Field Console`, `Configured service`, full URL, and `Settings`, creating much more dead space than the prototype.
- `monitor` did not expose a prototype-like primary `Connect` CTA in the main visual hierarchy.
- `tunnel` and `flash` still included explanatory prose that increased card height beyond the prototype density.
- `settings` rendered on a light background and did not read as the same dark operational shell.

Changes made to close those gaps:

- compacted the task shell header to a single service chip plus settings entry
- removed large descriptive hero copy from `monitor`, `tunnel`, and `flash`
- added explicit `Connect` / `Disconnect` primary CTA treatment to `monitor`
- forced `settings` onto the same dark shell background
- added monitor `Baud 2000000` context and collapsed `Session status` plus `Live log` into one `Console` card
- shortened permission chip copy to avoid awkward chip wrapping pressure in the top card
- replaced the monitor input stack with a compact single-row console footer: one input field, one line-ending toggle, and one send CTA

Differences that remain after the final iteration:

- Android still keeps a small settings affordance in the execution-page shell, while the prototype places settings only in bottom navigation.
- Android `monitor` still exposes a separate session-status card because runtime monitor input state is real and cannot be flattened into a static mock terminal safely.
- Android `settings` remains a dedicated route rather than a bottom-nav peer because the production information architecture keeps execution tasks separate from configuration.
- Android `monitor` console footer is now structurally aligned, but it still uses standard Compose field/button affordances rather than a fully custom terminal chrome.

Key matches:

- dark operational shell and blue emphasis are now repository-owned rather than implied by the external prototype
- compact top card plus compact task card is now the baseline across `monitor`, `tunnel`, and `flash`
- task CTAs remain task-local
- settings now uses the same visual language without pretending to be an execution page

Intentional deviations:

- Android keeps `settings` reachable from the shell action rather than making it a peer task route in bottom navigation
- browser preview uses deterministic review copy instead of pretending to implement production runtime behavior
- Android `monitor` keeps runtime-driven USB/device state while preview stays visual-only

Known environment limits:

- live API instrumentation against `http://192.168.3.246:8765` is environment-dependent and was not used as the frontend completion gate
- USB tunnel completion still needs manual hardware permission validation on a real device

## Architect Check

- Phase 1 satisfied: the repository now owns a browser-renderable mobile preview surface and shared UI spec.
- Phase 2 satisfied: the fixed task-shell palette removes the starter purple theme and disables dynamic colors for prototype-critical surfaces.
- Phase 3 satisfied: serial/environment information is presented as compact task-local cards without introducing a global selected-device scope.
- Phase 4 satisfied: `monitor`, `tunnel`, and `flash` now render as focused task pages with page-local CTA hierarchy.
- Phase 5 satisfied: `settings` shares the same visual system, workflow docs now require mobile browser review, and review evidence is captured in-repo.

Result:

- the implementation is aligned with the proposal and plan, with only hardware-dependent runtime checks remaining manual by design.

## 2026-04-25 Preview Realignment Closure

Plan and governing docs:

- `docs/plans/005-mobile-frontend-alignment.md`
- `docs/proposals/proposal-mobile-frontend-alignment.md`

Current evidence summary:

- preview runtime evidence:
  - `.codex-artifacts/2026-04-25-preview-monitor-runtime-current.png`
  - `.codex-artifacts/2026-04-25-preview-tunnel-runtime-current.png`
  - `.codex-artifacts/2026-04-25-preview-flash-runtime-current.png`
  - `.codex-artifacts/2026-04-25-preview-settings-current.png`
- Android runtime evidence reused for comparison:
  - `.codex-artifacts/2026-04-25-emulator-monitor-runtime-current.png`
  - `.codex-artifacts/2026-04-25-emulator-tunnel-runtime-current.png`
  - `.codex-artifacts/2026-04-25-emulator-flash-runtime-current.png`
  - `.codex-artifacts/2026-04-25-emulator-settings-current.png`

Viewport and launch setup:

- browser preview: `http://127.0.0.1:3004/`
- viewport: `390x844`
- emulator route launches used for Android evidence:
  - `androidmotty://debug/launch?route=monitor`
  - `androidmotty://debug/launch?route=tunnel`
  - `androidmotty://debug/launch?route=flash`
  - `androidmotty://debug/launch?route=config`

Concrete drift found before implementation:

- preview `tunnel`, `flash`, and `settings` were still rendered through an older generic card template that no longer matched Android route structure.
- preview `flash` still showed a legacy `Project readiness` mock instead of the current Android project selector and runtime error state.
- preview `settings` still showed an abstract environment card rather than the current Android `Service endpoint` form route.
- preview `monitor` runtime omitted the Android empty-state helper line, clear-history affordance, and disabled primary-action treatment.
- preview idle execution pages still rendered bright enabled CTAs while Android correctly showed disabled actions in the current runtime state.

TDD and validation executed:

- `.\gradlew.bat --no-daemon :app:testDebugUnitTest --tests com.example.androidmotty.app.MobilePreviewCatalogTest --tests com.example.androidmotty.app.PreviewEndpointRenderingTest`
- `.\gradlew.bat --no-daemon :app:testDebugUnitTest`

Implementation result:

- replaced the non-monitor generic preview renderer with screen-specific `tunnel`, `flash`, and `settings` renderers in `preview/mobile/app.js`.
- updated `preview/mobile/index.html` runtime catalogs so `tunnel`, `flash`, and `settings` reflect the current Android information architecture and copy direction.
- added preview-state coverage for runtime-disabled primary actions and richer screen-specific state payloads.
- tightened `monitor` runtime preview so it now shows the empty-state helper line, `Clear` affordance, and disabled `CONNECT` CTA consistent with Android idle state.
- extended `preview/mobile/styles.css` with route-specific layout, status-card, form-card, and disabled-action styling that matches the current Android shell more closely.

Fresh evidence review:

- `monitor` now aligns structurally with Android runtime: top device card, empty-state helper line, terminal card with clear action, terminal footer, disabled bottom CTA, and four-item bottom nav.
- `tunnel` now aligns structurally with Android runtime: serial target card, endpoint card, metric row plus two status lines, disabled `CONNECT`, and bottom nav.
- `flash` now aligns structurally with Android runtime: serial target card, endpoint card, project selector row with refresh, runtime error text, disabled `START FLASH`, and bottom nav.
- `settings` now aligns structurally with Android runtime: top route title, endpoint form card, labeled input shell, fallback and reachability copy, in-card primary action, and shared bottom nav.

Residual drift after closure:

- preview remains intentionally schematic for fine Material details such as icon weight, exact spacing, and some typography metrics.
- no remaining structural mismatch was found between preview runtime and the current Android runtime implementation.

Architect disposition:

- Stage 1 complete: preview `tunnel`, `flash`, and `settings` no longer rely on the obsolete generic runtime card model.
- Stage 2 complete: preview `monitor` and idle execution CTA states now reflect current Android runtime structure and affordance state.
- Final disposition for this closure: complete for preview-realignment scope. The repository-owned preview once again reflects the current Android UI implementation at the level required for browser review and architecture decisions.

## 2026-04-20 Monitor Iteration

Artifacts reviewed in this iteration:

- `.codex-artifacts/prototype-monitor-current.png`
- `.codex-artifacts/emulator-monitor-current.png`

Browser verification:

- mobile emulation was rerun against `http://localhost:3003/` at `390x844`
- the `MONITOR` tab was explicitly selected before capturing the fresh prototype screenshot

TDD coverage executed in this iteration:

- `.\gradlew.bat --no-daemon -Dkotlin.incremental=false :app:testDebugUnitTest`
- `.\gradlew.bat --no-daemon -Dkotlin.incremental=false :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.usb.UsbMonitorScreenTest'`
- `.\gradlew.bat --no-daemon -Dkotlin.incremental=false :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.DebugEntryPointsInstrumentedTest,com.example.androidmotty.app.TaskDestinationScaffoldTest,com.example.androidmotty.app.TaskPageStateIsolationTest,com.example.androidmotty.app.TunnelTaskPageTest,com.example.androidmotty.app.FlashTaskPageTest,com.example.androidmotty.usb.UsbMonitorScreenTest,com.example.androidmotty.feature.monitor.TunnelFlowInstrumentedTest'`

Differences observed before this iteration:

- Android `monitor` still rendered the console controls as a stacked form instead of a terminal footer.
- The first console refactor pushed the footer below the fold on the emulator, so the prototype's one-screen terminal composition was still not matched.
- The disabled input placeholder wrapped into multiple lines, which broke the single-line terminal footer read.

Changes made in this iteration:

- rewrote the `Console` content into one terminal surface with output and footer chrome in the same container
- removed standalone `State:` and `Owner:` body rows from the console card and converted the empty state into terminal-style output lines
- reduced empty-state vertical pressure in `Serial target` so the console footer remains on the first screen
- tightened footer control widths and forced the placeholder into a single-line terminal-style read

Remaining differences after this iteration:

- Android still shows the execution shell header with base URL plus `Settings`, while the prototype monitor page starts directly with operational content
- Android still uses a text `Send` button and a labeled `LF` chip, while the prototype uses a smaller icon-forward terminal action row
- Android empty monitor state is real runtime status text rather than the prototype's optimistic boot log sample

Architect check for this iteration:

- the monitor-stage requirement is satisfied for structure: the console is now a single terminal surface rather than a stack of unrelated widgets
- the monitor-stage requirement is partially satisfied for visual parity: footer density and first-screen composition are materially closer, but the shell header and action styling still keep Android recognizably more app-like than the prototype

## 2026-04-20 Chrome Compression Follow-Up

Artifacts reviewed in this follow-up:

- `.codex-artifacts/prototype-monitor-current.png`
- `.codex-artifacts/emulator-monitor-current.png`

TDD coverage executed in this follow-up:

- `.\gradlew.bat --no-daemon -Dkotlin.incremental=false :app:testDebugUnitTest`
- `.\gradlew.bat --no-daemon -Dkotlin.incremental=false :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.TaskDestinationScaffoldTest,com.example.androidmotty.usb.UsbMonitorScreenTest'`

Differences observed before this follow-up:

- the full `http://...` base URL and `Settings` label still read heavier than the prototype top edge
- the console footer still looked like conventional form controls because `Send` occupied too much width

Changes made in this follow-up:

- compacted the shell label to host-and-port only
- shortened the settings affordance from `Settings` to `Config`
- reduced terminal footer control widths and renamed the send action to compact `TX`
- shortened the disabled footer placeholder so it no longer dominates the row

Remaining differences after this follow-up:

- Android still retains a visible top execution chrome row, while the prototype monitor surface begins immediately with the operational card stack
- Android still exposes text labels `LF` and `TX`; the prototype remains more icon-led and less Material-shaped
- Android still keeps the bottom task bar visible because task switching is part of the production flow, while the prototype monitor screenshot is focused entirely on the execution surface

## 2026-04-20 Immersive Monitor Follow-Up

Artifacts reviewed in this follow-up:

- `.codex-artifacts/prototype-monitor-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-monitor-stage2.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/emulator-monitor-stage2.png`

Browser verification:

- repository preview was served from `preview/mobile/` on `http://localhost:3004/?screen=monitor`
- Chrome DevTools mobile emulation was used again at `390x844`
- the preview screenshot was recaptured after the nav/CTA layout fix

TDD coverage executed in this follow-up:

- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.usb.UsbMonitorScreenTest,com.example.androidmotty.app.TaskDestinationScaffoldTest'`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug`

Differences observed before this follow-up:

- the repository preview still let the fixed bottom nav overlap the large `CONNECT` CTA, so browser evidence was not yet credible
- Android `monitor` still exposed page-title chrome (`Monitor`, `Console`) that the prototype does not show
- Android task pages still carried a distinct top shell row for `baseUrl + Config`, which kept the app visibly more Material/app-like than the prototype

Changes made in this follow-up:

- removed the `monitor` page hero/title-card treatment and rendered the terminal as one direct content surface
- replaced the top execution chrome row with a bottom task pill bar that includes `Settings`, making task pages start closer to the prototype's operational content
- restyled monitor permission status into a compact inline status marker plus uppercase label
- fixed preview shell bottom spacing, expanded preview nav to four items, and prevented the nav from covering the primary CTA
- aligned the disabled terminal placeholder copy in preview and Android to `Connect to send commands`

Visual comparison after this follow-up:

- preview is now materially aligned with the prototype layout: top panel, terminal, bottom CTA, and four-item bottom navigation all read in the same order and no longer overlap
- Android is meaningfully closer than the previous stage: it now starts with the operational card stack instead of a visible app-header strip, and the bottom nav is more shell-like than default `NavigationBar`
- Android still diverges from the prototype in three visible ways:
  - it is currently validated in a real empty-device runtime state (`No device selected`, disabled `Connect`) rather than the prototype's optimistic connected sample state
  - device/refresh affordances remain text-led and do not yet match the prototype's icon-led selector row
  - the bottom navigation is pill-based text navigation, not the prototype's icon-first monitor/tunnel/flash/settings bar

Architect check for this follow-up:

- proposal alignment improved: browser validation now has a trustworthy repository preview artifact for `monitor`
- Phase 4 monitor parity is still only partially complete from a strict prototype-fidelity perspective
- this follow-up closes the shell-header mismatch called out in the prior review, but it does not yet fully close the task-bar iconography gap or the runtime-state-vs-prototype-state visual gap

## 2026-04-20 Monitor Prototype Fidelity Phase 1

Plan:

- `docs/plans/006-monitor-prototype-fidelity.md`

Artifacts reviewed in this phase:

- `.codex-artifacts/prototype-monitor-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-monitor-runtime-phase1.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-monitor-prototype-phase1.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/emulator-monitor-runtime-phase1.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/emulator-monitor-prototype-phase1.png`

Browser verification:

- repository preview was opened in Chrome mobile emulation at `390x844`
- runtime review URL: `http://localhost:3004/?screen=monitor&state=runtime`
- prototype review URL: `http://localhost:3004/?screen=monitor&state=prototype`

TDD coverage executed in this phase:

- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.DebugEntryPointsInstrumentedTest'`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug`

Changes made in this phase:

- added explicit `debug_monitor_review_state` parsing to `DebugLaunchRequest`
- constrained review-state activation to `monitor` only and kept it out of the default production path
- added prototype review-state plumbing for Android `monitor` through debug launch handling
- split preview `monitor` catalog into deterministic `runtime` and `prototype` states selectable by query parameter
- extended debug receiver and test helpers so review-state launch extras flow through the same debug entry path

Observed comparison outcome:

- Phase 1 successfully removed state ambiguity from monitor review; the project now has deterministic runtime-state and prototype-parity evidence in both preview and Android
- preview/runtime and emulator/runtime are structurally aligned enough to serve as real-state evidence
- preview/prototype and emulator/prototype still diverge materially from the prototype on fidelity items that belong to later phases:
  - no iconography system yet for device, refresh, tabs, or send
  - `Connect`/`Disconnect` is still a page-flow button rather than a true fixed bottom action zone
  - line-ending and send affordances still look like Compose buttons instead of terminal chrome
  - Android prototype review state still uses current production labels such as `BL616 1A86:7523`, `Baud 2000000`, and `Disconnect`, so it is only a state-aligned fixture, not yet a visual-parity fixture

Architect check for this phase:

- `P1-S1` satisfied: tests now require explicit review-state parsing and preview state-pair presence
- `P1-S2` satisfied: preview and Android both expose deterministic `monitor` runtime/prototype review paths without changing production default behavior
- `P1-S3` satisfied: dual-state artifacts are captured and the unresolved drift is explicitly recorded
- Phase 1 is complete, but only as enablement work; no remaining Phase 2+ fidelity gap should be counted as an intentional deviation yet

## 2026-04-20 Monitor Prototype Fidelity Phase 2

Plan:

- `docs/plans/006-monitor-prototype-fidelity.md`

Artifacts reviewed in this phase:

- `.codex-artifacts/prototype-monitor-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-monitor-runtime-phase2.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-monitor-prototype-phase2.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/emulator-monitor-runtime-phase2.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/emulator-monitor-prototype-phase2.png`

Browser verification:

- repository preview was opened in Chrome mobile emulation at `390x844`
- prototype review URL: `http://localhost:3004/?screen=monitor&state=prototype`
- runtime review URL: `http://localhost:3004/?screen=monitor&state=runtime`

TDD coverage executed in this phase:

- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.TaskDestinationScaffoldTest,com.example.androidmotty.usb.UsbMonitorScreenTest,com.example.androidmotty.app.DebugEntryPointsInstrumentedTest'`

Changes made in this phase:

- added an optional `bottomAction` slot to `TaskDestinationScaffold`
- moved the `monitor` primary action into that fixed scaffold action zone above tabs
- hoisted selected-device state enough for the fixed action to share the same selected target as the page content
- converted Android bottom navigation to icon-first pills while preserving text labels
- converted preview bottom navigation to inline SVG icon-first tabs
- fixed preview `monitor` primary action to stay anchored above the tab bar

Observed comparison outcome:

- the `Connect`/`Disconnect` action now behaves as a fixed bottom action zone in Android and preview instead of a scroll-flow button
- the bottom tabs now carry icons in both Android and preview, materially closer to the prototype's icon-first task bar
- the action-zone placement is still not final in preview because it partially overlaps the terminal footer when terminal content is tall; Phase 4 may need final spacing polish after footer reconstruction
- Android still shows a text `Disconnect` in prototype review state because the fixture represents `Monitoring`; that remains a state choice to revisit during final visual closure

Architect check for this phase:

- `P2-S1` satisfied: tests now cover bottom action-slot presence and existing route navigation behavior
- `P2-S2` satisfied: the scaffold exposes one optional action slot rather than a route-specific shell fork
- `P2-S3` satisfied: tabs are icon-first while text labels remain accessible and testable
- Phase 2 is complete for architecture and hierarchy, with spacing polish intentionally deferred until Phase 3 footer geometry is rebuilt

## 2026-04-20 Monitor Prototype Fidelity Phase 3

Plan:

- `docs/plans/006-monitor-prototype-fidelity.md`

Artifacts reviewed in this phase:

- `.codex-artifacts/prototype-monitor-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-monitor-runtime-phase3.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-monitor-prototype-phase3.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/emulator-monitor-runtime-phase3.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/emulator-monitor-prototype-phase3.png`

Browser verification:

- repository preview was opened in Chrome mobile emulation at `390x844`
- runtime review URL: `http://localhost:3004/?screen=monitor&state=runtime`
- prototype review URL: `http://localhost:3004/?screen=monitor&state=prototype`

TDD coverage executed in this phase:

- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.usb.UsbMonitorScreenTest'`
- `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebug`

Changes made in this phase:

- added explicit Android icon affordances for device, permission, refresh, selector chevrons, and send action
- rebuilt the Android line-ending control as a chip-like surface instead of an outline button
- converted the Android send action into an icon-only button with stable semantics
- mirrored those icon affordances in preview for the device card, permission row, refresh action, selector chevrons, and terminal send control

Observed comparison outcome:

- Android is materially closer to the prototype than Phase 2:
  - device card now reads as icon-led instead of text-only
  - permission state now uses a real status icon
  - line-ending and send controls now read as terminal chrome rather than generic buttons
- preview is also materially closer, but still has one clear layout defect:
  - the fixed bottom `CONNECT` CTA overlaps the terminal footer area in prototype mode and needs final geometry tuning
- remaining Android drift before final closure is now concentrated in fidelity details rather than missing component classes:
  - prototype review state still uses production-derived labels such as `BL616 1A86:7523`, `Baud 2000000`, and `Disconnect`
  - text truncation in the top fields is heavier than the prototype
  - the send button and line-ending chip are structurally correct but still slightly larger and more centered than the prototype

Architect check for this phase:

- `P3-S1` satisfied: Compose tests now require icon affordances and semantic controls for chip/send behavior
- `P3-S2` satisfied: top device panel iconography exists in preview and Android
- `P3-S3` satisfied: terminal footer controls are icon-led and chip-led instead of text-button led
- Phase 3 is complete, but final parity still requires Phase 4 cleanup of copy fidelity, top-field truncation, CTA/footer spacing, and final artifact review

## 2026-04-21 Monitor Prototype Fidelity Phase 4

Plan:

- `docs/plans/006-monitor-prototype-fidelity.md`

Artifacts reviewed in this phase:

- `.codex-artifacts/prototype-monitor-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-monitor-runtime-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-monitor-prototype-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/emulator-monitor-runtime-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/emulator-monitor-prototype-current.png`

Browser verification:

- repository preview was reopened in mobile viewport `390x844`
- runtime review URL: `http://localhost:3004/?screen=monitor&state=runtime`
- prototype review URL: `http://localhost:3004/?screen=monitor&state=prototype`

TDD coverage executed in this phase:

- first, failing instrumentation expectations were added for:
  - uppercase `CONNECT` CTA rendering
  - uppercase task-bar labels
  - baud field copy without the `Baud` prefix
- then the following validation commands were rerun clean after cache reset:
  - `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest`
  - `.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.usb.UsbMonitorScreenTest,com.example.androidmotty.app.TaskDestinationScaffoldTest'`

Changes made in this phase:

- tightened the Android monitor CTA to prototype-style uppercase treatment
- tightened Android task-bar labeling to uppercase and reduced task-bar spacing
- removed the Android baud-field `Baud ` prefix so the field reads like the prototype
- reduced Android monitor field and console typography/padding to be less Material-heavy
- tightened preview CTA/task-bar typography to match the prototype's uppercase language
- tightened preview monitor field spacing and added single-line field-text handling infrastructure

Observed comparison outcome:

- Android moved materially closer to the prototype in this phase:
  - `CONNECT` now reads like the prototype instead of sentence case
  - prototype review state now shows `1A86:7523 bl616` and `115200`
  - runtime review state now uses `2000000` without the extra `Baud` prefix
  - console and top-field typography are less oversized than before
  - bottom task labels now read as `MONITOR`, `TUNNEL`, `FLASH`, `SETTINGS`
- preview also moved closer:
  - CTA copy now matches the prototype's uppercase treatment
  - task-bar copy uses the prototype's uppercase language
  - runtime and prototype evidence remain deterministic and usable for side-by-side review

Residual drift still visible after this phase:

- preview prototype still wraps the device identity onto two lines at `390x844`, while the prototype reference keeps it on one line
- Android bottom navigation is still more segmented and card-like than the flatter prototype task bar
- Android top panel and console spacing remain slightly larger than the prototype's tighter composition

Architect check for this phase:

- `P4-S1` satisfied: final validation hooks now include explicit assertions for uppercase CTA, uppercase task labels, and final field copy
- `P4-S2` partially satisfied: final parity refinements materially reduced remaining drift in preview and Android
- `P4-S3` satisfied for evidence capture and documentation: fresh browser and emulator runtime/prototype artifacts were captured and reviewed against the prototype
- strict architect disposition: `006-monitor-prototype-fidelity` is not yet eligible for a "fully closed" sign-off because the preview device-field wrap and Android task-bar segmentation are still visible prototype deviations rather than proven platform constraints

## 2026-04-21 Tunnel And Flash Prototype Fidelity Iteration

Plan:

- `docs/plans/005-mobile-frontend-alignment.md`
- phase focus: `P4-S2` and `P4-S3` for `tunnel` and `flash`

Artifacts reviewed in this iteration:

- `mobile-home.png`
- `mobile-flash.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-tunnel-prototype-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/preview-flash-prototype-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/android-tunnel-prototype-current.png`
- `.codex-artifacts/archive/2026-04-22-plan-010/android-flash-prototype-current.png`

Runtime and review-state setup:

- added deterministic Android debug review-state parsing for `tunnel` and `flash`
- added deterministic preview catalog states for `tunnel` and `flash`
- emulator review used debug launches with:
  - `--es debug_route tunnel --es debug_tunnel_review_state prototype`
  - `--es debug_route flash --es debug_flash_review_state prototype`
- preview review used:
  - `http://127.0.0.1:3004/?screen=tunnel&state=prototype`
  - `http://127.0.0.1:3004/?screen=flash&state=prototype`

TDD coverage executed in this iteration:

- `.\gradlew.bat app:testDebugUnitTest --tests com.example.androidmotty.app.DebugLaunchRequestTest --tests com.example.androidmotty.app.MobilePreviewCatalogTest --tests com.example.androidmotty.app.AppShellTest`
- `.\gradlew.bat app:testDebugUnitTest --tests com.example.androidmotty.app.TaskNavigationLockTest`
- `.\gradlew.bat app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.app.TunnelTaskPageTest,com.example.androidmotty.app.FlashTaskPageTest,com.example.androidmotty.app.TaskPageStateIsolationTest,com.example.androidmotty.app.TaskDestinationScaffoldTest'`

Changes made in this iteration:

- extended `DebugLaunchRequest` so `tunnel` and `flash` can enter deterministic prototype review states without affecting production defaults
- rebuilt Android `TunnelTaskPage` around a compact device panel, dedicated endpoint panel, tunnel-status surface, and fixed bottom primary CTA
- rebuilt Android `FlashTaskPage` around a compact device panel, project/artifact surface, progress surface, and fixed bottom primary CTA
- removed the always-visible top lock warning from the active task surface; task ownership is now expressed through disabled peer tabs and local task controls instead of a redundant red banner
- aligned preview `tunnel` and `flash` prototype screens to the new review-state structure so browser and Android evidence can be compared against the same source screenshots

Observed visual improvements:

- Android `tunnel` now starts with a monitor-like compact serial panel and a dedicated endpoint card instead of stacked `Serial target` / `Tunnel link` form cards
- Android `flash` now keeps project selection, artifact visibility, and progress in task-local surfaces instead of the previous generic `Project readiness` card
- both Android task pages now use fixed bottom primary CTAs, materially closer to the prototype hierarchy
- preview and Android now both expose deterministic prototype paths for `tunnel` and `flash`, which was missing before this iteration

Residual drift still visible after this iteration:

- Android bottom navigation remains more segmented and card-like than the flatter prototype navigation
- Android `tunnel` still shows a full tunnel-status card above the fold, while the current prototype screenshot emphasizes only the top serial panel plus endpoint card in the first-screen composition
- Android prototype review copy is still not fully closed: emulator evidence continued to show runtime-derived labels such as `USB Serial`, `2000000`, and `demo-board` in places where the review fixtures were intended to move closer to the prototype
- preview still renders section titles such as `Serial target`, `Project`, and `Artifacts`, so it remains structurally useful for review but not yet visually as terse as the prototype screenshots
- real-device validation is currently blocked at install time on `10.64.240.120:33099`; `adb install` and `pm install` both stalled behind the OEM install path, so fresh in-app screenshots from that device were not obtainable in this iteration

Architect disposition:

- phase partially complete
- `P4-S2` is materially advanced for `tunnel` and `flash`: the old long-form task cards are gone, the CTA hierarchy is corrected, and the surfaces now respect the task-oriented proposal much more closely
- `P4-S3` is not ready for full close because visible prototype-copy drift remains in Android review state, preview terseness still lags the prototype, and real-device evidence for the new UI could not be captured end-to-end
