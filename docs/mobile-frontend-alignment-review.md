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
