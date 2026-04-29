# Proposal: Android Native ESP32 / ESP8266 Flash Support

**Status:** Reviewed Draft  
**Date:** 2026-04-29  
**Scope:** Android FLASH runtime, project contract consumption, local package parsing, and chip-family-aware flash execution in the Android client  
**Repository Context:** Current Android flash execution is wired through [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt), [MonitorSessionRuntime.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt), [Bl61xFlashProgrammer.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/Bl61xFlashProgrammer.kt), [FlashModels.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/FlashModels.kt), [FirmwareArtifactDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/FirmwareArtifactDownloader.kt), [ProjectDto.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/ProjectDto.kt), [MottyApiParser.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/MottyApiParser.kt), [ProjectRepository.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectRepository.kt), and [LocalFlashPackageParser.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/LocalFlashPackageParser.kt). The upstream server-side contract change is documented in [proposal-esp32-esp8266-flash-support.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/references/proposal-esp32-esp8266-flash-support.md).

---

## Background

The Android client currently supports only one native USB flashing protocol: Bouffalo BL61x.

That assumption is embedded in multiple layers:

- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) instantiates `Bl61xFlashProgrammer` directly for all flash operations.
- [MonitorSessionRuntime.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt) has a single flash execution path and does not select a programmer by chip or protocol family.
- [Bl61xFlashProgrammer.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/Bl61xFlashProgrammer.kt) implements Bouffalo-specific ROM and eFlash Loader behavior, including BL61x boot signaling, BL61x sync, BL61x command ids, and BL61x flash parameter setup.
- [FirmwareArtifactDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/FirmwareArtifactDownloader.kt) always downloads `/sdk/flash_para/{chip}` and models `flashPara` as required execution input.
- [LocalFlashPackageParser.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/LocalFlashPackageParser.kt) rejects any package without `flash_para.bin` and rejects any chip other than `bl616` or `bl618`.

The service-side ESP32 / ESP8266 proposal already defines the required upstream contract evolution and is assumed to be implemented strictly:

- `/api/projects` will expose `esp32` / `esp8266` projects with addressed firmware segments
- `family` will be returned as the protocol-family selector
- ESP projects will expose flash configuration needed for native programming
- `flash_para.bin` will become chip-dependent instead of universally required
- `/sdk/flash_para/{chip}` will no longer be the universal prerequisite for every flashable chip
- package export and local-package shape will allow ESP projects without `flash_para.bin`

That means the remaining gap is now entirely in the Android client: it must consume the richer contract and choose the correct native programmer at runtime.

The product goal for this proposal is specific:

- Android App 内原生直刷 ESP32 / ESP8266

This is not the same as tunnel support. Tunnel already bridges bytes and can remain protocol-agnostic. Native Android flashing requires a true Android-side Espressif implementation and removal of BL61x-only assumptions from the current flash pipeline.

---

## Goals

Primary goals:

1. add native Android flash support for `esp32` and `esp8266` without regressing existing BL61x flashing
2. make flash execution protocol-selectable by chip family instead of hard-wired to `Bl61xFlashProgrammer`
3. update Android project and asset models so ESP projects no longer require `flash_para.bin`
4. consume the upstream server contract additions needed for ESP native flashing, including chip family and ESP flash configuration
5. make local package import and remote project flashing both work for ESP32 / ESP8266 under the same Android FLASH route

Secondary goals:

1. preserve current FLASH route ownership, progress, cancel, and task-lock semantics
2. keep remote flashing on the existing per-artifact HTTP path rather than forcing all execution through package zip import
3. keep tunnel behavior unchanged
4. keep Flash-page readiness rules derived from runtime-valid execution inputs rather than from a BL61x whitelist

Non-goals:

- changing the upstream server proposal or redesigning its server-side behavior
- adding ESP flashing through the tunnel path
- changing monitor or tunnel session behavior
- supporting every Espressif derivative in the first stage; the minimum scope is `esp32` and `esp8266`
- replacing the FLASH task information architecture beyond the state and metadata needed to support ESP
- redesigning package export/download behavior outside the changes required by the ESP package contract

---

## Proposed Design

## 1. Replace The Single-Programmer Assumption With Family-Aware Flash Execution

The Android client should stop treating `Bl61xFlashProgrammer` as the only production implementation.

The desired architecture is:

```kotlin
interface FlashProgrammerFactory {
    fun create(family: String, chip: String): FlashProgrammer
}
```

Exact naming may differ, but the runtime boundary should be explicit:

- `bouffalo` family resolves to the existing BL61x implementation
- `espressif` family resolves to a new Android-native ESP implementation
- unsupported family fails early with a clear runtime error before the USB flash session starts

[MonitorSessionRuntime.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt) should keep one shared flash-session lifecycle for:

- taking FLASH ownership
- opening the USB connection
- publishing progress and logs
- handling cancel
- reporting success and failure

But it should no longer own the protocol choice implicitly. Protocol selection should happen before entering the actual programmer execution path.

This prevents the current failure mode where an ESP project can become UI-selectable yet still gets sent through BL61x-only commands.

## 2. Extend The Android Project Contract To Consume Upstream ESP Metadata

The upstream server proposal already requires richer project metadata than the current Android DTO model consumes.

Today [ProjectDto.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/ProjectDto.kt) includes:

- `chip`
- `erase`
- `baudRate`
- `firmware[]`
- package metadata

That is insufficient for protocol selection and ESP-native write configuration.

The Android project model should be extended to include at least:

- `family`
- `flash_size` or equivalent typed field
- `flash_mode` or equivalent typed field
- `flash_freq` or equivalent typed field

The server proposal leaves room for the exact wire shape. On Android, the important rule is that protocol-family selection must come from server truth rather than a duplicate local chip whitelist.

Recommended model direction:

```kotlin
data class ProjectDto(
    val id: String,
    val name: String,
    val chip: String,
    val family: String,
    val erase: String,
    val baudRate: Int,
    val flashConfig: FlashConfigDto?,
    ...
)
```

Where `flashConfig` can carry:

- `flashSize`
- `flashMode`
- `flashFreq`

The repository layer should then derive `isFlashReady` from:

- known supported `family`
- non-empty firmware list
- all required firmware addresses present
- no other contract violation

This is stricter and more future-proof than the current [ProjectRepository.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectRepository.kt) condition `dto.chip != "unknown"`.

The same semantic fields must also be preserved when the flash input comes from a local package instead of `/api/projects`. Otherwise the Android client would correctly route remote ESP projects while still treating local ESP packages as BL61x-shaped assets. The proposal therefore requires one shared contract vocabulary across:

- remote project DTO parsing
- repository and FLASH UI state
- local `firmware.json` package parsing
- runtime execution assets

For remote projects, `family` should come from server truth. For local packages, the parser may derive `family` from `chip` if the package manifest does not carry an explicit `family` field, because the upstream package contract is chip-based today. That derivation should live in one shared mapping used only for package-manifest normalization, not as a competing source of truth for remote `/api/projects` responses.

## 3. Make Flash Assets Chip-Aware Instead Of Universally Requiring `flash_para.bin`

The current execution asset model hard-codes BL61x assumptions:

- [FirmwareArtifactDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/FirmwareArtifactDownloader.kt) requires `flashPara`
- [LocalFlashPackageParser.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/LocalFlashPackageParser.kt) rejects packages without `flash_para.bin`

That must be relaxed.

The execution asset model should become:

```kotlin
data class DownloadedFirmwareAssets(
    val projectId: String,
    val chip: String,
    val family: String,
    val segments: List<FirmwareSegmentAsset>,
    val flashPara: ByteArray?,
    val flashConfig: FlashExecutionConfig?
)
```

Where:

- `flashPara` is required only for `bouffalo`
- `flashConfig` carries ESP-only write parameters when present

This keeps one shared execution model while acknowledging that the required execution inputs differ by protocol family.

The downloader behavior should then split cleanly:

- `bouffalo`: download all firmware segments plus `/sdk/flash_para/{chip}`
- `espressif`: download firmware segments only; do not request `/sdk/flash_para/{chip}`

This split must also propagate to cache keying and error semantics so the client does not treat “ESP has no flash_para” as a transport failure.

## 4. Add A Native Android Espressif Programmer

Android-native ESP flashing needs a new programmer implementation parallel to `Bl61xFlashProgrammer`.

Expected responsibilities:

- enter bootloader mode using control-line toggling when available
- perform Espressif ROM sync and capability detection
- identify `esp32` vs `esp8266`
- apply family-appropriate baud behavior
- write each firmware segment to its explicit address
- honor erase mode semantics as far as they are representable against Espressif ROM/stub behavior
- report progress through the same `FlashEvent` model already used by the route

The exact implementation may use a ROM-only flow or a stub-assisted flow, but the architectural boundary should be:

- `EspFlashProgrammer` owns Espressif protocol details
- `MonitorSessionRuntime` owns shared session lifecycle only

Important constraints from the current Android abstractions:

- [UsbSerialModels.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/UsbSerialModels.kt) already exposes `setControlLines(...)`, which is necessary for reset / bootloader entry attempts
- `SerialConnection.setParameters(baudRate)` exists and can support chip-family-specific baud transitions
- the runtime already centralizes cancel and disconnect semantics, so the new programmer should integrate into that model rather than creating a parallel session owner

The first implementation should target:

- ESP32
- ESP8266

And explicitly avoid claiming support for additional Espressif families until tested.

## 5. Update Local Package Parsing To Accept The ESP Package Contract

The current local package parser was intentionally written for the BL61x package contract and now conflicts with the known upstream ESP package shape.

Required changes:

1. `chip` validation must accept `esp32` and `esp8266`
2. `flash_para.bin` must only be required for `bouffalo`
3. local package metadata must preserve enough information to select the correct programmer and supply ESP write config
4. the parsed package model must still reject malformed or ambiguous archives before any USB operation begins

Recommended package parsing rule:

- `firmware.json` remains the required manifest
- `firmware[]` entries still need explicit `addr`
- package root-path safety rules remain unchanged
- `flash_para.bin` becomes conditional on family
- ESP package manifests may contain additional flash configuration fields and the parser should preserve them

This keeps local and remote flashing aligned on the same execution asset model.

The critical invariant is:

- remote ESP project metadata and local ESP package metadata must converge to the same `DownloadedFirmwareAssets` family-aware shape before programmer execution begins

If the Android client introduces separate remote-only and local-only execution models here, readiness, logging, and programmer routing will drift immediately.

## 6. Preserve A Single FLASH Route While Separating Family-Specific Details Internally

The user-facing FLASH route should remain a single task surface.

The route should not fork into “BL61x flash page” and “ESP flash page.” Instead:

- project readiness should be driven by execution validity
- project detail rendering should show chip/family-appropriate metadata
- `Start flash` should remain a single action
- runtime logs and progress should remain unified

What should change is the internal derivation of the selected flash input:

- remote BL61x project -> Bouffalo assets -> BL61x programmer
- remote ESP project -> Espressif assets/config -> ESP programmer
- local BL61x package -> Bouffalo assets -> BL61x programmer
- local ESP package -> Espressif assets/config -> ESP programmer

That is the correct level of abstraction. The route owns one flashing workflow; the implementation chooses the protocol path from the selected input.

## 7. Tighten Readiness And Error Semantics Around Supported Families

Current readiness is too permissive for future multi-family support because it mostly checks:

- known chip string not equal to `"unknown"`
- non-empty firmware list
- non-null addresses

That was acceptable while one programmer existed. It becomes unsafe once some known chips may still be unsupported by the Android client.

The Android layer should define a supported-family contract explicitly, for example:

- `bouffalo`: supported for `bl616` / `bl618`
- `espressif`: supported for `esp32` / `esp8266`

Readiness should require:

- supported family
- supported chip within that family
- all required assets and config present

This also gives the UI a truthful blocked state for server projects that may be valid on the server but not yet supported by the current Android build.

---

## Tradeoffs

## Option A: Keep `Bl61xFlashProgrammer` And Add Special Cases Around It

Pros:

- small initial code churn
- avoids introducing a factory or family-aware runtime model

Cons:

- mixes incompatible protocol logic into one programmer abstraction
- makes protocol boundaries harder to test
- increases regression risk for the stable BL61x path
- still leaves `flash_para` and project-contract assumptions scattered

Conclusion: reject.

## Option B: Introduce A Family-Aware Programmer Split With Shared Runtime Lifecycle

Pros:

- matches the real protocol split cleanly
- lets BL61x and ESP evolve independently behind one runtime lifecycle
- keeps FLASH route behavior unified for the user
- aligns naturally with the upstream `family` contract

Cons:

- requires DTO, repository, asset-model, and runtime plumbing changes
- requires a new Android-native ESP implementation and tests

Conclusion: recommended.

## Option C: Force ESP Flashing Through Local Package Import Only

Pros:

- could reduce dependency on richer `/api/projects` metadata
- might avoid some remote flashing changes

Cons:

- contradicts the existing remote-project flash workflow
- creates inconsistent UX between BL61x and ESP projects
- still does not solve native programmer selection
- duplicates logic between remote and local execution paths

Conclusion: reject.

## Option D: Defer Native ESP Support And Use Tunnel For ESP Boards

Pros:

- lowest implementation risk
- no Android native protocol work

Cons:

- does not satisfy the explicit product goal
- preserves network dependency and tunnel latency
- leaves FLASH task behavior inconsistent across chip families

Conclusion: reject.

---

## Risks

## 1. ESP Protocol Integration Could Destabilize The Existing BL61x Flash Path

Mitigation:

- keep BL61x and ESP programmers separate
- keep shared runtime lifecycle thin and well-tested
- add explicit regression tests proving BL61x routing still lands in the existing programmer

## 2. The Server Contract Could Be Implemented Strictly Yet Still Be Incompletely Consumed By Android

Example failures:

- Android ignores `family`
- Android discards ESP flash config
- Android still requires `flash_para.bin`

Mitigation:

- add parser and repository tests for all new server fields
- make execution assets family-aware rather than BL61x-shaped
- validate both remote and local ESP paths against the same execution model

## 3. ESP8266 And ESP32 May Need Different Runtime Constraints

Examples:

- baud-rate changes may differ
- erase behavior may differ
- bootloader entry reliability may differ

Mitigation:

- keep per-chip branching inside the Espressif programmer
- document the first supported chip list explicitly
- do not over-generalize `espressif` support beyond tested chips

## 4. Local Package Compatibility Could Drift From The Server Package Contract

If Android accepts a package shape different from what the upstream server exports, remote download and local import will diverge.

Mitigation:

- base local-package rules explicitly on the upstream server proposal
- add parser tests for BL61x and ESP package shapes
- keep one manifest-derived execution asset model for both remote and local inputs

## 5. Readiness Logic Could Become Inconsistent Across Route, Repository, And Runtime

Mitigation:

- define one supported-family and supported-chip policy
- make repository readiness and runtime validation follow the same rules
- add UI-state tests for supported versus unsupported family behavior

## 6. The Android Serial Abstraction May Be Missing ESP-Specific Requirements

Examples:

- reset / boot mode timing
- baud change timing
- disconnect handling during long writes

Mitigation:

- validate the new programmer against the existing `SerialConnection` contract before broad refactors
- add targeted tests around control-line usage and session cancellation
- record any abstraction gap explicitly instead of silently working around it in UI code

---

## Conclusion

With the service-side ESP proposal treated as an already-accepted upstream contract, the Android client now needs its own architectural upgrade from “one BL61x programmer with universal flash inputs” to “family-aware flash execution with protocol-specific asset requirements.”

The core changes are:

1. consume `family` and ESP flash configuration from the server contract
2. make flash assets conditional by protocol family instead of universally requiring `flash_para.bin`
3. add a native Android Espressif programmer
4. route FLASH execution to the correct programmer while preserving one shared route and one shared runtime lifecycle

That is the minimum coherent path to achieve Android-native ESP32 / ESP8266 flashing without regressing the current BL61x workflow.

---

## Architect Review Result

The proposal is accepted after review with the following stricter constraints:

1. the Android implementation must not infer protocol family from a duplicated client-side chip whitelist when the upstream server now provides `family`
2. remote-project execution inputs and local-package execution inputs must converge on one shared family-aware asset model before runtime execution
3. `flash_para.bin` must become conditional by family everywhere, not only in one parser or downloader branch
4. `MonitorSessionRuntime` must remain the owner of shared flash-session lifecycle, but it must not remain the hidden owner of protocol selection
5. the first implementation may limit the supported Espressif chip set to `esp32` and `esp8266`, but it must fail truthfully for any broader `espressif` family values until support exists
6. tests must prove both directions of compatibility:
   - existing BL61x flashing still routes to the BL61x programmer with `flash_para.bin`
   - ESP flashing routes to the Espressif programmer without requiring `flash_para.bin`

The main architectural failure to avoid is a half-migration where `/api/projects` and local package parsing accept ESP metadata, but the runtime still carries BL61x-shaped execution assumptions. If that happens, the UI will overstate support and the first real ESP flash attempt will fail deep in the session rather than at readiness validation time.

**Consistency review (2026-04-29):** This proposal was checked against [020-android-native-esp32-esp8266-flash-support.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/020-android-native-esp32-esp8266-flash-support.md). The goal-to-implementation path is aligned:

- contract consumption and family-aware asset modeling land before runtime routing
- runtime routing lands before the native Espressif programmer
- local-package compatibility is implemented only after the shared family-aware execution model exists
- final FLASH readiness and regression review explicitly cover both BL61x non-regression and ESP no-`flash_para.bin` behavior
