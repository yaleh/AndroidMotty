# Proposal: Instrumented Test Fixes

## Problem Statement

Two instrumented tests are failing on the `test/e7bac4f-esp32-wrover-b` branch:

### Test 1 — `explicitDebugLaunchCanRetargetRunningAppToMonitor`

File: `app/src/androidTest/java/com/example/androidmotty/app/DebugEntryPointsInstrumentedTest.kt`

The test asserts `device.wait(Until.hasObject(By.text("Tunnel status")), 10_000)` after launching the app with `debug_route=tunnel`. The string `"Tunnel status"` does not appear anywhere in the production source. The Tunnel screen is composed by `TunnelTaskPage` inside `TaskDestinationScaffold`; its `TaskPageFrame(title = "Tunnel", ...)` call accepts a title parameter but **does not render it**. The only reliable static text on the Tunnel screen at startup is in `TunnelStatusPanel` (`testTag = "tunnel_status_panel"`):

```
StatusLine(text = tunnelDiagnostics.lastEvent ?: "No tunnel activity yet")
StatusLine(text = tunnelDiagnostics.lastError ?: "No tunnel error")
```

Both strings are deterministic on a fresh Activity start with no tunnel connection.

### Test 2 — `sourcePickerScrollsToEspProjectsWhenRemoteListIsLong`

File: `app/src/androidTest/java/com/example/androidmotty/app/FlashSourcePickerSheetTest.kt`

The test calls `performScrollToNode(hasText("webesp-esp32-generic"))` on the node tagged `"flash_source_picker_project_list"`. In a recent commit (`e7bac4f`), `FlashSourcePickerContent` was refactored from an eager `Column` (all items always composed) to a `LazyColumn` (items composed on demand). The `performScrollToNode` implementation uses gesture-based scrolling; on a `LazyColumn` this loop never terminates because the gesture does not reliably trigger item composition in the test executor — the test hangs until the device disconnects (~447 s observed).

`LazyColumn` exposes a `ScrollToIndex` semantics action that `performScrollToIndex(index: Int)` uses directly. This is the correct API for index-based scrolling in Compose UI tests.

## Goals

1. Fix `explicitDebugLaunchCanRetargetRunningAppToMonitor` by replacing the non-existent `"Tunnel status"` assertion with text that is actually rendered on the Tunnel screen.
2. Fix `sourcePickerScrollsToEspProjectsWhenRemoteListIsLong` by replacing `performScrollToNode` (gesture-based) with `performScrollToIndex` (semantic action) so the test terminates reliably.
3. Both fixes are test-only; no production code changes.
4. Both fixed tests must pass when run on a real device via `connectedAndroidTest`.

## Non-Goals

- Fixing other failing tests in the suite.
- Changing the Tunnel or FlashSourcePicker production UI.
- Adding test coverage beyond what currently exists for these two tests.

## Design

### Fix 1 — Replace non-existent tunnel text

**Current assertion (broken):**
```kotlin
assertTrue(device.wait(Until.hasObject(By.text("Tunnel status")), 10_000))
```

**Replacement:**

Use `"No tunnel activity yet"`, which is rendered by `StatusLine` inside `TunnelStatusPanel` when `tunnelDiagnostics.lastEvent == null`. This is always true on a fresh Activity start. The node is part of the view with `testTag("tunnel_status_panel")` in `TaskPages.kt:171`.

```kotlin
assertTrue(device.wait(Until.hasObject(By.text("No tunnel activity yet")), 10_000))
```

The second assertion `Until.gone(By.text("Tunnel status"))` also checks a non-existent string; it should be replaced with confirming that `"No tunnel activity yet"` is gone (i.e., the Tunnel screen is no longer visible):

```kotlin
assertTrue(device.wait(Until.gone(By.text("No tunnel activity yet")), 10_000))
```

### Fix 2 — Replace gesture scroll with index scroll

**Current call (broken):**
```kotlin
composeRule.onNodeWithTag("flash_source_picker_project_list")
    .performScrollToNode(hasText("webesp-esp32-generic"))
```

**Replacement:**

Use `performScrollToIndex(index)` where `index` is the position of the `"webesp-esp32-generic"` item in the `LazyColumn`. The `LazyColumn` in `FlashSourcePickerContent` (`AppShell.kt:1107`) is structured as:

| LazyList index | Content |
|---|---|
| 0 | `item("title")` — "Select package source" |
| 1–8 | `items(projects)` — 8 × bl616 projects |
| 9 | esp8266 project |
| 10 | esp32 project (`"webesp-esp32-generic"`) |
| 11 | `item("divider")` |
| 12 | `item("local-package")` |
| 13 | `item("bottom-spacer")` |

`buildProjects()` in the test constructs exactly 8 leading + 2 esp projects = 10 items. The esp32 project is always at LazyList index 10 given this fixture.

```kotlin
composeRule.onNodeWithTag("flash_source_picker_project_list")
    .performScrollToIndex(10)
```

No import changes are required; `performScrollToIndex` is in `androidx.compose.ui.test` which is already on the test classpath.

## Alternatives

### Alternative for Fix 1
- Use `By.res("tunnel_status_panel")` (resource-based UiAutomator lookup by testTag). Rejected: UiAutomator accesses Compose test tags through content description in some versions, which is unreliable. Using the rendered text `"No tunnel activity yet"` is simpler and matches exactly how the existing passing assertions in the same test class work.
- Use `Until.hasObject(By.text("No tunnel error"))`. Viable but `"No tunnel activity yet"` is more semantically descriptive of the Tunnel screen's idle state.

### Alternative for Fix 2
- Expose `LazyListState` from `FlashSourcePickerContent` and drive scroll programmatically. Rejected: requires production code change.
- Keep `performScrollToNode` but add a Compose test timeout override. Rejected: `performScrollToNode` on a `LazyColumn` is not a timing issue but a fundamental semantic mismatch.

## Open Questions

None. All text strings and index positions are deterministic given the test fixtures and production source.
