# Android MOTTY Debug And Test Strategy

Date: 2026-04-18
Scope: repository-local debugging and testing strategy for `AndroidMotty`

## Goal

This project should prefer semantic, scriptable, repeatable validation over fragile coordinate tapping.

Priority order:

1. unit tests for runtime and state logic
2. instrumentation tests driven by test semantics
3. UI Automator driven by control semantics, not coordinates
4. component-semantic debug entrypoints such as debug intents or debug broadcasts
5. `dumpsys` and `logcat` for state observation
6. raw `adb shell input tap/swipe` only as a temporary fallback

## Current State

The repository already has a usable testing base:

- unit tests around runtime and state logic such as [`MonitorSessionRuntimeTest.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/test/java/com/example/androidmotty/usb/MonitorSessionRuntimeTest.kt)
- Compose instrumentation tests such as [`UsbMonitorScreenTest.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/androidTest/java/com/example/androidmotty/usb/UsbMonitorScreenTest.kt)
- instrumentation plus UI Automator usage in [`TunnelFlowInstrumentedTest.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/androidTest/java/com/example/androidmotty/feature/monitor/TunnelFlowInstrumentedTest.kt)
- device-state observation via `dumpsys usb` in [`AndroidUsbSerialManagerInstrumentedTest.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/androidTest/java/com/example/androidmotty/usb/AndroidUsbSerialManagerInstrumentedTest.kt)

The repository does not yet have semantic debug entrypoints for direct business actions:

- no deep link to jump into `monitor`
- no debug-only activity
- no debug broadcast receiver
- no debug service entrypoint
- no explicit intent contract in [`MainActivity.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/MainActivity.kt) or [`AppShell.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt)

That means current automated flows still depend on navigating through the UI route stack even when the real target is only `UsbMonitorScreen`.

## Recommended Method By Need

### 1. Runtime Behavior

Use unit tests first.

Best fit:

- session ownership
- send eligibility
- line-ending policy
- reconnect behavior
- flash and tunnel state transitions

Primary target:

- [`MonitorSessionRuntime.kt`](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt)

Primary command:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon :app:testDebugUnitTest
```

Rule:

- if a behavior can be proven at the runtime seam, do not spend device time proving it again through taps

### 2. App-Internal Screen Logic

Use instrumentation or Compose UI tests.

Best fit:

- screen rendering
- enabled versus disabled controls
- visible error states
- route-level assertions once the activity is already open

Primary commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest
```

Preferred structure:

- keep assertions semantic, for example `onNodeWithText("Send").assertIsNotEnabled()`
- do not encode screen coordinates in instrumentation

### 3. Cross-App And System UI Flows

Use UI Automator by control semantics.

Best fit:

- USB permission dialogs
- Settings pages
- cross-app transitions
- OEM-specific system UI

Preferred pattern:

```kotlin
device.findObject(By.text("Open monitor")).click()
device.wait(Until.hasObject(By.text("Interactive Monitor")), 3_000)
```

Use this instead of:

```powershell
adb shell input tap 540 1700
```

Rule:

- use coordinate injection only when semantic selectors are temporarily unavailable

### 4. Direct Business Triggering

This is the missing capability that should be added next.

For this project, the most useful new debug entrypoints would be:

1. debug deep link into `config`, `projects`, or `monitor`
2. debug intent extras to preselect route and base URL
3. debug broadcast receiver for actions such as:
   - open monitor route
   - set service URL
   - request monitor ownership
   - dump current runtime state
4. optional debug-only activity that hosts `UsbMonitorScreen` directly

Why this matters:

- current UI automation spends time reopening the app and navigating through `Projects`
- many test scenarios only need `UsbMonitorScreen` with known prerequisites
- semantic entrypoints would let tests and manual debug scripts express business intent directly

Recommended examples for future implementation:

```powershell
adb shell am start -n com.example.androidmotty/.MainActivity --es debug_route monitor
adb shell am start -a android.intent.action.VIEW -d "androidmotty://monitor?baseUrl=http://192.168.3.246:8765"
adb shell am broadcast -a com.example.androidmotty.DEBUG_SET_BASE_URL --es base_url http://192.168.3.246:8765
adb shell am broadcast -a com.example.androidmotty.DEBUG_DUMP_MONITOR_STATE
```

These commands are not available yet in the current app. They are recommended additions.

### 5. Observation And Diagnosis

Use `dumpsys` and `logcat` as the default observation tools.

Best fit:

- checking resumed activity
- checking whether the app is foregrounded
- checking USB host state
- checking whether a background task or process died
- correlating session-state transitions with runtime logs

Recommended commands:

```powershell
adb shell dumpsys activity activities
adb shell dumpsys window
adb shell dumpsys usb
adb shell dumpsys input
adb shell dumpsys meminfo com.example.androidmotty
adb logcat -s AndroidMotty MonitorSessionRuntime UsbSerialManager
```

Rule:

- on a failing device flow, collect state first and only then add more clicks

## Project-Specific Guidance

### USB Monitor

For `UsbMonitorScreen`, the preferred validation stack should be:

1. unit-test `MonitorSessionRuntime`
2. Compose-test `UsbMonitorScreen` rendering and enablement
3. instrumentation-test cross-screen navigation only when necessary
4. UI Automator for USB permission and Settings interactions
5. real-device `uiautomator dump`, `dumpsys`, and logs for evidence

Avoid:

- repeatedly driving `Open USB monitor` and `Open monitor` through raw taps when a route-level or debug entrypoint would suffice

### Tunnel And Flash

For tunnel and flash flows, prioritize runtime and seam tests over fully manual device walks.

Focus on:

- owner transitions
- reconnect policy
- artifact selection state
- flash progress state

Use device validation only for:

- actual USB handoff
- actual board response
- actual system permission behavior

## Temporary Versus Strategic Tools

### Strategic

- unit tests
- Compose instrumentation
- UI Automator selectors
- `am instrument`
- future debug intents or broadcasts
- `dumpsys`
- `logcat`

### Temporary

- `adb shell input tap`
- `adb shell input swipe`
- one-off shell command sequences with manually guessed coordinates

Temporary tools are acceptable only for:

- fast triage
- recovering from an unexpected UI state
- unblocking a semantic test path while proper selectors or debug entrypoints are still missing

## Suggested Standard Command Set

### Build And Unit Test

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon :app:testDebugUnitTest
.\gradlew.bat --no-daemon :app:assembleDebug
.\gradlew.bat --no-daemon :app:assembleDebugAndroidTest
```

### Launch And Install

```powershell
& 'C:\Users\calvi\SynologyDrive\pc_backup\Downloads\platform-tools\adb.exe' devices -l
& 'C:\Users\calvi\SynologyDrive\pc_backup\Downloads\platform-tools\adb.exe' -s <device> install -r .\app\build\outputs\apk\debug\app-debug.apk
& 'C:\Users\calvi\SynologyDrive\pc_backup\Downloads\platform-tools\adb.exe' -s <device> shell am start -W -n com.example.androidmotty/.MainActivity
```

### Run A Single Instrumentation Test

```powershell
& 'C:\Users\calvi\SynologyDrive\pc_backup\Downloads\platform-tools\adb.exe' -s <device> shell am instrument -w `
  -e class com.example.androidmotty.feature.monitor.TunnelFlowInstrumentedTest#monitorScreenShowsTunnelAndFlashControls `
  com.example.androidmotty.test/androidx.test.runner.AndroidJUnitRunner
```

### Observe Current Device State

```powershell
& 'C:\Users\calvi\SynologyDrive\pc_backup\Downloads\platform-tools\adb.exe' -s <device> shell dumpsys activity activities
& 'C:\Users\calvi\SynologyDrive\pc_backup\Downloads\platform-tools\adb.exe' -s <device> shell dumpsys usb
& 'C:\Users\calvi\SynologyDrive\pc_backup\Downloads\platform-tools\adb.exe' -s <device> shell uiautomator dump /sdcard/window_dump.xml
```

## Next Improvements To Implement

These are the highest-value follow-up changes for the repository:

1. add a debug-only route intent contract in `MainActivity` or `AppShell`
2. add a debug-only broadcast receiver for service URL and route setup
3. add structured log tags around monitor owner transitions and input send attempts
4. add a small test utility layer for reusable UI Automator selectors
5. stop writing new coordinate-based scripts once semantic selectors or debug entrypoints exist

## Decision Rule

Before adding any new device-debug step, ask:

1. can this be proven by a unit test?
2. can this be proven by a Compose or instrumentation assertion?
3. can this action be triggered by a semantic component entrypoint?
4. can this be observed by `dumpsys` or `logcat`?
5. only if all answers are no, use raw taps or swipes

That should be the default debugging and testing discipline for this project.
