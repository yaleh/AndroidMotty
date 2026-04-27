# Codex Android Development Workflow

This document describes a practical workflow for using Codex to develop Android apps in a local repository. It is intended to be reusable across other Android projects, not only this one.

## Goals

- keep Codex work reproducible from the command line
- make build, test, install, and device validation explicit
- avoid IDE-only assumptions
- preserve evidence for real-device checks when runtime behavior matters

## Core Working Principles

- Prefer Gradle Wrapper over IDE build buttons.
- Prefer explicit shell commands over undocumented manual steps.
- Treat unit tests and connected tests as separate validation layers.
- Use real-device validation as the final gate for runtime-facing Android changes.
- Record environment assumptions once so future Codex sessions do not need to rediscover them.

## Recommended Repository Setup

Each Android project that will be developed with Codex should ideally include:

- a `README.md` with the main build, test, install, and launch commands
- a `docs/development-environment.md` file that records verified local tool paths and pitfalls
- a `docs/` area for proposals, plans, and validation notes when changes are large enough to need staged delivery
- an artifacts directory such as `.codex-artifacts/` for screenshots, UI dumps, and other device-validation evidence

## Environment Baseline

Before asking Codex to make Android changes, make the command-line environment explicit:

- project root path
- Android SDK path
- `adb` path
- Java/JDK path used by Gradle
- main app module name
- package name / application ID

For Windows + Android Studio installations, a reliable pattern is:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
```

This avoids a common failure mode where `java` on `PATH` points to a JRE instead of a full JDK-capable runtime for Gradle.

For ADB, use the Android SDK copy consistently within a session:

```powershell
$adb='C:\Users\<user>\AppData\Local\Android\Sdk\platform-tools\adb.exe'
```

Do not mix this with other `adb.exe` copies from download folders or backups. When wireless debugging behaves inconsistently, restart the server with that same SDK `adb.exe`.

## Repository-Local Environment Notes

Keep repository-specific environment notes close to the project, but avoid baking one developer's absolute paths into the shared workflow. The useful reusable rule is:

- if Gradle resolves `java` to a JRE instead of a full JDK, Java compile task creation can fail with a message saying the toolchain does not provide `JAVA_COMPILER`
- on Windows machines with Android Studio installed, `C:\Program Files\Android\Android Studio\jbr` is often the correct JDK to export as `JAVA_HOME`
- the checked-out SDK location should be verified from `local.properties` before invoking command-line `adb` or Gradle helpers

A practical recovery sequence is:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat --no-daemon :app:testDebugUnitTest
```

## Standard Codex Development Loop

### 1. Inspect local context first

Codex should inspect:

- repository layout
- existing docs and scripts
- Gradle files
- current test structure
- git status and recent history

The point is to avoid guessing how the project is built or validated.

### 2. Define the validation path before editing

For each change, Codex should identify which of these are required:

- host-side unit tests
- instrumentation / connected Android tests
- APK build
- install on device
- manual real-device validation

For Android work, validation is often staged in this order:

1. pure unit tests
2. ViewModel / state tests
3. UI or instrumentation tests
4. debug build
5. install to a connected device
6. real-device workflow validation

### 3. Implement in small, reviewable increments

For larger Android changes, Codex should prefer:

- proposal or design notes first
- phased implementation
- TDD where practical
- explicit acceptance criteria for each phase

This is especially useful for changes involving:

- permissions
- networking
- device onboarding
- background execution
- OEM-specific Android behavior

### 4. Run the required command-line validation

Codex should validate with explicit commands, not by assuming Android Studio state.

Typical commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest
```

If the project uses a different module or variant, replace `app` and `debug` accordingly.

### 5. Install and launch from ADB when device validation is needed

Typical commands:

```powershell
& 'C:\Users\<user>\AppData\Local\Android\Sdk\platform-tools\adb.exe' devices -l
& 'C:\Users\<user>\AppData\Local\Android\Sdk\platform-tools\adb.exe' install -r .\app\build\outputs\apk\debug\app-debug.apk
& 'C:\Users\<user>\AppData\Local\Android\Sdk\platform-tools\adb.exe' shell am start -n com.example.app/.MainActivity
```

Codex should confirm the device appears in `adb devices -l` before running connected tests or installation.

### 6. Preserve evidence for runtime validation

When the change affects real runtime behavior, especially UI, permissions, Wi-Fi, Bluetooth, camera, sensors, notifications, or onboarding, Codex should leave evidence such as:

- screenshots
- UI hierarchy dumps
- relevant logs
- short written validation notes

Storing these under `.codex-artifacts/` keeps the workflow auditable.

## Build Guidance

Codex should prefer these rules:

- use the Gradle Wrapper checked into the repository
- set `JAVA_HOME` explicitly if the machine has multiple Java installations
- build the smallest useful target first
- use `assembleDebug` for fast installable builds
- use release builds only when the task specifically requires them

Common build commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

## Test Guidance

### Unit tests

Use unit tests for:

- pure Kotlin logic
- state derivation
- reducers and mappers
- ViewModel behavior that does not require device runtime
- network or repository seams with fakes

Recommended command:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:testDebugUnitTest
```

### Connected instrumentation tests

Use connected tests for:

- Compose screen behavior that benefits from runtime verification
- Android framework integration
- permissions and activity behavior
- instrumentation-only assertions

Recommended command:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest
```

Prefer `--no-daemon` on longer or less stable CLI test runs.

### Manual real-device tests

Manual device validation is still required when Android behavior depends on:

- OEM customization
- system settings flows
- Wi-Fi or Bluetooth switching
- hardware permissions
- notifications
- camera or location services
- timing-sensitive onboarding paths

Codex should treat this as a first-class validation layer, not an optional afterthought.

## Install and Launch Guidance

Once the debug APK is built, Codex should use `adb install -r` for iterative development:

```powershell
& 'C:\Users\<user>\AppData\Local\Android\Sdk\platform-tools\adb.exe' install -r .\app\build\outputs\apk\debug\app-debug.apk
```

If launch verification matters, start the main activity explicitly:

```powershell
& 'C:\Users\<user>\AppData\Local\Android\Sdk\platform-tools\adb.exe' shell am start -n com.example.app/.MainActivity
```

## Documentation Expected From Codex

When Codex works on an Android project, it should leave behind enough documentation for the next session to continue safely.

Recommended minimum:

- verified build command
- verified test commands
- verified install command
- known environment pitfalls
- device-validation prerequisites

For larger changes, Codex should also document:

- the problem being solved
- why the phase order matters
- what acceptance criteria must be true before the change is considered complete

## Suggested Validation Checklist

Use this checklist for Android changes that affect behavior:

1. `git status` reviewed so unrelated local edits are not overwritten.
2. `JAVA_HOME` verified for Gradle.
3. `:app:testDebugUnitTest` run for touched logic.
4. `:app:assembleDebug` run for installable output.
5. `adb devices -l` confirms at least one target device when connected tests or install are needed.
6. `:app:connectedDebugAndroidTest` run when instrumentation coverage is relevant.
7. APK installed with `adb install -r` when manual validation is required.
8. Key user flow exercised on a real device for runtime-facing changes.
9. Evidence stored under `.codex-artifacts/` or documented in `docs/`.
10. Final notes mention what was verified and what was not verified.

## Frontend Review Gate

For frontend-heavy Android changes, the repository must define an explicit browser-review surface in addition to Compose code.

Required rule:

- every frontend phase must include a mobile browser review before closure

Minimum browser-review procedure:

1. open the repository-owned preview in a mobile viewport such as `390x844`
2. open the relevant localhost prototype or reference frontend in the same viewport
3. compare shell framing, card density, CTA placement, and route-level hierarchy
4. record the visited screens, matches, deviations, and unresolved drift in `docs/` or `.codex-artifacts/`

This review does not replace Android validation. It exists to catch design drift earlier than APK-only inspection.

## Anti-Patterns To Avoid

- relying on Android Studio state that cannot be reproduced from the shell
- assuming `java` on `PATH` is the right runtime for Gradle
- treating unit tests as sufficient for device-specific Android behavior
- skipping `adb devices -l` before connected tests
- making runtime-facing Android changes without manual device validation
- leaving no record of the commands or evidence used for verification

## Adaptation Notes For Other Projects

When applying this workflow to another Android app:

- replace `app` with the correct module name
- replace `debug` with the correct build variant if needed
- replace package and activity names in `adb shell am start`
- update `JAVA_HOME` to the verified JDK for that machine
- tailor real-device validation to the platform features your app depends on

The workflow stays the same even when the product domain changes. What changes are the concrete Gradle tasks, activity names, device prerequisites, and validation evidence.
