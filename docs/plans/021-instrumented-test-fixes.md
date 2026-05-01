# Plan 021: Instrumented Test Fixes

## Overview

Fix two failing instrumented tests by correcting text assertions and scroll API usage. All changes are test-only; no production code is modified.

Reference proposal: `docs/proposals/proposal-instrumented-test-fixes.md`

---

## Phase 1: Fix `explicitDebugLaunchCanRetargetRunningAppToMonitor`

**File:** `app/src/androidTest/java/com/example/androidmotty/app/DebugEntryPointsInstrumentedTest.kt`

### Objectives

Replace two assertions that reference the non-existent string `"Tunnel status"` with text that is actually rendered on the Tunnel screen.

### Stages

#### Stage 1.1 — Identify replacement text

The Tunnel screen renders `TunnelStatusPanel` (`TaskPages.kt:702-703`) which produces:
- `StatusLine(text = tunnelDiagnostics.lastEvent ?: "No tunnel activity yet")`
- `StatusLine(text = tunnelDiagnostics.lastError ?: "No tunnel error")`

`TunnelDiagnostics()` defaults `lastEvent = null`, so `"No tunnel activity yet"` is always shown on a fresh Activity start.

Replacement map:
| Old | New |
|---|---|
| `Until.hasObject(By.text("Tunnel status"))` | `Until.hasObject(By.text("No tunnel activity yet"))` |
| `Until.gone(By.text("Tunnel status"))` | `Until.gone(By.text("No tunnel activity yet"))` |

#### Stage 1.2 — Apply edit

Edit `DebugEntryPointsInstrumentedTest.kt`, function `explicitDebugLaunchCanRetargetRunningAppToMonitor`:

```kotlin
// Before:
assertTrue(device.wait(Until.hasObject(By.text("Tunnel status")), 10_000))
// ...
assertTrue(device.wait(Until.gone(By.text("Tunnel status")), 10_000))

// After:
assertTrue(device.wait(Until.hasObject(By.text("No tunnel activity yet")), 10_000))
// ...
assertTrue(device.wait(Until.gone(By.text("No tunnel activity yet")), 10_000))
```

No import changes needed. `By` and `Until` are already imported.

#### Stage 1.3 — Run and verify

Run:
```
./gradlew connectedAndroidTest --no-daemon \
  -Pandroid.testInstrumentationRunnerArguments.class="com.example.androidmotty.app.DebugEntryPointsInstrumentedTest#explicitDebugLaunchCanRetargetRunningAppToMonitor"
```

**Acceptance criteria:**
- Test completes with `BUILD SUCCESSFUL`
- No `AssertionError` or timeout
- Test runtime < 30 seconds

---

## Phase 2: Fix `sourcePickerScrollsToEspProjectsWhenRemoteListIsLong`

**File:** `app/src/androidTest/java/com/example/androidmotty/app/FlashSourcePickerSheetTest.kt`

### Objectives

Fix the test which used `performScrollToNode` (hangs on `LazyColumn`) and was also blocked by
MIUI/Android 10+ background-activity-start restrictions when run on the Xiaomi device.

### Root causes (discovered during implementation)

**Root cause 1 — Activity launch blocked by OEM:**
`createAndroidComposeRule<ComponentActivity>()` calls `ActivityScenario.launch(ComponentActivity::class.java)`
which constructs an `Intent.makeMainActivity(...)` — i.e. an intent with `ACTION_MAIN` + `CATEGORY_LAUNCHER`.
On MIUI, this is treated as a "launcher-style background start" from a test instrumentation process and is
rejected with `Abort background activity starts` (Android 10+ restriction) or `KeyguardLocked`.
Standard AOSP exempts instrumentation from background start checks, but MIUI overrides this exemption.

**Root cause 2 — ComposeIdlingResource always busy with LazyColumn:**
`LazyLayoutPrefetchState` continuously posts frame callbacks via `BroadcastFrameClock`, keeping
`Recomposer.hasPendingWork = true` and therefore `ComposeIdlingResource.isIdleNow() = false` indefinitely.
Any API that calls `waitForIdle()` (including all Compose test actions and `UiDevice.wait()`) hangs.

### Stages

#### Stage 2.1 — Add `ComposeTestHostActivity` to `src/debug`

Create `app/src/debug/java/com/example/androidmotty/app/ComposeTestHostActivity.kt`:
```kotlin
class ComposeTestHostActivity : ComponentActivity()
```

Register in `app/src/debug/AndroidManifest.xml` **without** `MAIN`/`LAUNCHER` intent-filter:
```xml
<activity
    android:name=".app.ComposeTestHostActivity"
    android:exported="false"
    android:showWhenLocked="true"
    android:turnScreenOn="true" />
```

This is a debug-only host activity. The `showWhenLocked` / `turnScreenOn` attributes allow it to appear
over the lock screen on real devices.

#### Stage 2.2 — Rewrite test to use explicit Intent + bypass idle checks

In `FlashSourcePickerSheetTest.kt`:

1. Build `ActivityScenarioRule` with explicit Intent (no `MAIN`/`LAUNCHER` category):
   ```kotlin
   private val activityRule = ActivityScenarioRule<ComposeTestHostActivity>(
       Intent(InstrumentationRegistry.getInstrumentation().targetContext,
              ComposeTestHostActivity::class.java)
   )
   ```

2. Wrap as `AndroidComposeTestRule` using the activity-provider lambda:
   ```kotlin
   private val composeRule = AndroidComposeTestRule(activityRule) { rule ->
       var activity: ComposeTestHostActivity? = null
       rule.scenario.onActivity { a -> activity = a }
       requireNotNull(activity)
   }
   ```

3. Order rules: `WakeLockRule` (screen unlock) outer, `composeRule` inner via `RuleChain`.

4. In test body:
   - `composeRule.mainClock.autoAdvance = false` — stops the test clock from advancing, so LazyColumn's
     frame callbacks are queued but never fired, making `isIdleNow()` return `true`
   - `runOnMainSync { activity.setContent { ... } }` — synchronously set content
   - `repeat(10) { mainClock.advanceTimeByFrame() }` — drive initial composition
   - `SystemClock.sleep(500)` — let the real Choreographer draw one frame
   - `uiAutomation.getRootInActiveWindow()` — bypasses `waitForIdle()` entirely; uses a direct
     Binder call to the accessibility service

5. `WakeLockRule` uses `UiDevice.wakeUp()` + swipe + `KeyguardManager.isKeyguardLocked()` polling
   to dismiss the lock screen before the activity is launched (real devices only).

#### Stage 2.3 — Run and verify

```
./gradlew connectedAndroidTest --no-daemon \
  -Pandroid.testInstrumentationRunnerArguments.class="com.example.androidmotty.app.FlashSourcePickerSheetTest#sourcePickerScrollsToEspProjectsWhenRemoteListIsLong"
```

**Acceptance criteria:**
- Test completes with `BUILD SUCCESSFUL`
- No hang (runtime < 60 seconds)
- Both `assertTrue("webesp-esp32-generic not found", ...)` and `assertTrue("Chip esp32  Artifacts 4 not found", ...)` pass

#### Stage 2.3 — Run and verify

Run:
```
./gradlew connectedAndroidTest --no-daemon \
  -Pandroid.testInstrumentationRunnerArguments.class="com.example.androidmotty.app.FlashSourcePickerSheetTest#sourcePickerScrollsToEspProjectsWhenRemoteListIsLong"
```

**Acceptance criteria:**
- Test completes with `BUILD SUCCESSFUL`
- No hang (runtime < 60 seconds)
- `assertIsDisplayed()` on `"webesp-esp32-generic"` and `"Chip esp32  Artifacts 4"` both pass

---

## Phase 3: Final joint run

Run both tests together:
```
./gradlew connectedAndroidTest --no-daemon \
  -Pandroid.testInstrumentationRunnerArguments.class="com.example.androidmotty.app.DebugEntryPointsInstrumentedTest#explicitDebugLaunchCanRetargetRunningAppToMonitor,com.example.androidmotty.app.FlashSourcePickerSheetTest#sourcePickerScrollsToEspProjectsWhenRemoteListIsLong"
```

**Acceptance criteria:**
- `Finished 2 tests` in output
- 0 failures
- `BUILD SUCCESSFUL`

---

## Dependencies

- ADB device connected at `100.79.162.101:43219`
- App installed on device (use `adb install -r` if signature mismatch)
- Gradle wrapper executable (`chmod +x gradlew`)
