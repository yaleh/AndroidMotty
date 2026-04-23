# Proposal: Local Package Flash

**Status:** Reviewed Draft  
**Date:** 2026-04-23  
**Scope:** FLASH page local standard package selection, validation, and flashing through the existing Android USB flash runtime  
**Repository Context:** FLASH UI and route state are wired in [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt) and [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt). Remote project metadata is modeled in [ProjectListScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectListScreen.kt), server firmware assets are downloaded in [FirmwareArtifactDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/FirmwareArtifactDownloader.kt), standard package download is handled by [ProjectPackageDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/ProjectPackageDownloader.kt), and flashing executes through [MonitorSessionRuntime.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt) plus [Bl61xFlashProgrammer.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/Bl61xFlashProgrammer.kt). The package contract is documented in [server-api.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/references/server-api.md).

---

## Background

The current FLASH page supports service-discovered projects only:

- project choices come from `/api/projects`
- the selected project is represented as `ProjectSummary`
- `Start flash` calls `MonitorSessionRuntime.startFlash(device, baseUrl, project, baudRate)`
- the runtime obtains execution assets through `FirmwareArtifactSource.download(baseUrl, project)`
- the production source, `CachedFirmwareArtifactSource`, downloads each segment from `/firmware/{project_id}/{filename}` and flash parameters from `/sdk/flash_para/{chip}`

Earlier package work intentionally separated package export from flash execution:

- [proposal-flash-package-download-and-firmware-contract.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-flash-package-download-and-firmware-contract.md)
- [009-flash-package-download-and-firmware-contract.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/plans/009-flash-package-download-and-firmware-contract.md)

That boundary is still correct for server-selected projects. A local package feature is different: the package is the user's chosen flash input, so the client must parse the zip and produce the same execution model that the flash runtime already consumes.

The live service at `http://transformer.jx.lrfz.com:8765` currently returns a `webesp` project with package `webesp-firmware.zip`. Downloading `/api/projects/webesp/package` confirms the standard package shape:

- `firmware.json`
- `flash_para.bin`
- `boot2_bl616_isp_release_v8.1.8.bin`
- `partition.bin`
- `webesp_bl616.bin`

The included `firmware.json` contains `chip`, `name`, `erase`, `baud_rate`, and `firmware[]` entries with `name`, `file`, and `addr`.

The requested product behavior is:

- add a local project option at the bottom of the FLASH project dropdown
- selecting it opens local package upload/selection
- the local package file has the same format as the server-downloaded package
- the client validates the package format
- after upload and validation, the local package can be flashed
- once a local package is selected, it fully replaces the current project selection

---

## Goals

Primary goals:

1. add a fixed `Local package...` option at the bottom of the FLASH project dropdown
2. use Android's document picker to select a local package zip
3. validate that the zip matches the server standard package contract
4. convert a valid local package into the existing `DownloadedFirmwareAssets` runtime model
5. allow `Start flash` to program the selected local package without contacting firmware or package server endpoints
6. make local package selection fully replace the current remote project selection until the user selects another remote project or another local package

Secondary goals:

1. keep the existing server project list and remote project flash path intact
2. preserve FLASH task ownership, progress, cancel, and error semantics
3. surface validation errors before any USB flashing attempt
4. keep package export/download behavior separate from local package import

Non-goals:

- changing the standard server package format
- uploading a local package to the MOTTY server
- adding a new backend API
- adding a new top-level route
- replacing `Bl61xFlashProgrammer`
- making local package selection persist across app restarts in the initial implementation
- supporting arbitrary firmware archive layouts outside the documented package format

---

## Proposed Design

### 1. Model Flash Selection As Remote Or Local

The FLASH route should stop treating the selected value as only a project id. Instead, it should model the current choice as a sealed selection:

```kotlin
sealed interface FlashProjectSelection {
    data class Remote(val projectId: String) : FlashProjectSelection
    data class Local(val packageState: LocalFlashPackageState) : FlashProjectSelection
}
```

The exact names may change during implementation, but the boundary should remain:

- `Remote` refers to one service project from `ProjectListUiState.projects`
- `Local` refers to one validated local package or a failed local package validation state

When the user selects a remote project after selecting a local package, the local selection is replaced. When the user selects `Local package...`, the document picker flow replaces the remote selection only after the user chooses a file. If validation succeeds, `Start flash` uses the local package. If validation fails, the FLASH page shows the local-package error and does not keep pretending the previous remote project is selected. If the picker is cancelled before a file is chosen, the current selection remains unchanged.

This satisfies the confirmed behavior: local package selection fully replaces current project selection.

### 2. Add A Dropdown Footer Action

`FlashProjectPanel` currently renders `projectState.projects.forEach` as selectable cards when the selector expands. The UI should append a footer row after remote projects:

- title: `Local package...`
- supporting text: `Use a standard MOTTY firmware package zip`
- selected state: true only when the current selection is a local package
- action label: `Choose file` or `Selected`

This row is not a `ProjectSummary`. It is a command row. Keeping it distinct prevents fake project ids from leaking into repository and runtime code.

The selector field should display:

- remote selected: remote project name
- valid local selected: `Local: <package display name>`
- invalid local selected: `Local package invalid`
- no project and no local selection: `No project available` or `Select project`

### 3. Use Android Document Picker For Package Selection

The route owner in `AppShell.kt` should own the document picker launcher because it coordinates route state and runtime calls.

Recommended behavior:

- use `ActivityResultContracts.OpenDocument` or equivalent Compose launcher
- request MIME types that include zip where supported, with a fallback to `application/octet-stream` or `*/*` if needed
- copy selected `Uri` content into an app-private cache/import location before parsing
- do not rely on direct filesystem paths from the picker

Copying into app-private storage makes validation and flashing deterministic and avoids long-lived URI permission complexity for the initial implementation.

### 4. Parse And Validate Local Packages Into Runtime Assets

Add a local package parser separate from `ProjectPackageDownloader` and `FirmwareArtifactDownloader`.

Suggested responsibility:

- input: selected package filename plus bytes or copied file
- output: a validated local package model containing:
  - display name
  - chip
  - erase mode
  - baud rate
  - firmware metadata
  - `DownloadedFirmwareAssets`

Validation rules:

1. package must be a readable zip
2. zip entries must be in the root namespace; reject path traversal and unexpected directory paths for referenced files
3. `firmware.json` must exist in zip root
4. `flash_para.bin` must exist in zip root and be non-empty
5. `firmware.json` must parse as JSON
6. `chip` must be one of the chips supported by the current programmer, initially `bl616` or `bl618`
7. `erase` defaults to `segment` when absent and otherwise must be a supported erase mode such as `segment` or `full`
8. `baud_rate` defaults to `2000000` when absent and must be positive
9. `firmware[]` must be non-empty
10. every firmware entry must include non-blank `name`, non-blank `file`, and non-null `addr`
11. every `addr` must be a valid hexadecimal address
12. every referenced firmware `file` must exist in zip root and be non-empty
13. referenced firmware files must be unique after basename normalization
14. enforce practical safety limits for entry count, individual entry size, and total extracted bytes

The parser should not extract arbitrary files to disk. It can read required entries directly from the zip and construct in-memory `FirmwareSegmentAsset` values.

### 5. Reuse The Existing Flash Runtime And Programmer

Local package flashing should converge at `DownloadedFirmwareAssets`, not at a separate programmer.

Two implementation shapes are acceptable:

Option A:

- add `MonitorSessionRuntime.startFlash(device, localPackage, baudRate)`
- internally call the same open-connection and `runFlashSession(...)` path as remote flashing

Option B:

- add a `FirmwareArtifactSource` implementation for the selected local package
- call the existing runtime method with a selection-aware source

Option A is preferred because local packages do not need `baseUrl` or `ProjectSummary`, and adding a direct assets-based runtime entry makes the domain boundary explicit. The shared internal runtime path must remain single-sourced so progress, cancel, connection ownership, and errors behave the same for local and remote flashing.

Remote flashing must continue to use:

- `/firmware/{project_id}/{filename}`
- `/sdk/flash_para/{chip}`

Local package flashing must use:

- only bytes from the selected package
- no `/api/projects/{project_id}/package`
- no `/firmware/...`
- no `/sdk/flash_para/...`

### 6. UI State And Error Handling

The FLASH page should distinguish:

- remote project loading error
- local package validation error
- local package ready state
- runtime flashing error
- remote package download state, only when the active selection is remote

Recommended local states:

- `Idle`
- `Picking`
- `Validating`
- `Ready`
- `Invalid(message)`

`Start flash` enablement:

- remote selection: current rules, selected device exists, selected project is flash-ready, owner is not tunnel
- local selection: selected device exists, local package state is `Ready`, owner is not tunnel

The existing `FlashProgressPanel` remains runtime progress only. Local validation should not use `FlashProgress`; it should be local UI state before flashing starts.

When the active selection is local:

- remote `Download package` affordances and remote package download status should not be shown
- the project detail surface should instead show local package metadata and validation results
- remote project list refreshes must not silently override the local selection

---

## Tradeoffs

### Option A: Convert Local Package Into A Fake `ProjectSummary`

Pros:

- minimal UI call-site changes
- existing project selector can keep a single list-like model

Cons:

- leaks a local-only concept into remote project repository semantics
- encourages accidental HTTP calls with a fake id
- makes validation and selected-file state hard to represent
- blurs package import with service project discovery

Conclusion: reject as the primary architecture.

### Option B: Add `FlashProjectSelection.Remote` / `Local`

Pros:

- explicitly models the confirmed replacement behavior
- prevents local package state from being mistaken for server project data
- keeps remote and local acquisition paths testable
- makes no-network local flashing a clear invariant

Cons:

- requires route-state and UI plumbing changes
- requires more tests around selection transitions

Conclusion: recommended.

### Option C: Upload The Local Package To The Server, Then Flash As A Server Project

Pros:

- would keep Android execution path remote-only

Cons:

- requires new server API and server-side persistence
- contradicts the local offline package use case
- adds network dependency to local package flashing
- expands the trust boundary unnecessarily

Conclusion: reject.

### Option D: Unzip Package To Firmware Cache And Reuse Remote Downloader

Pros:

- might reuse existing cache file structure

Cons:

- pollutes remote firmware cache with local package data
- makes stale local and remote assets difficult to distinguish
- increases cleanup and correctness risk

Conclusion: reject.

---

## Risks

### 1. Local Package Validation Could Be Too Permissive

If validation accepts paths outside zip root, missing addresses, unsupported chips, or oversized archives, the app may fail during flashing or expose unsafe archive handling.

Mitigation:

- implement parser tests before production code
- reject path traversal and directory-based references
- enforce supported chip and address rules
- add size and count limits

### 2. UI Could Confuse Local Package Import With Package Download

The FLASH page already has package download/export behavior. A local package import action can be confused with downloading the selected server package.

Mitigation:

- name the dropdown row `Local package...`
- keep `Download package` as a secondary action only for remote selections
- hide or replace remote package download controls when local selection is active

### 3. Runtime Could Accidentally Hit Network For Local Flashing

If the local selection is represented as a fake remote project, the existing `FirmwareArtifactDownloader` may try to fetch files from server endpoints.

Mitigation:

- model local selection separately
- add regression tests asserting local flashing makes no HTTP asset requests
- add a runtime entry that accepts already materialized `DownloadedFirmwareAssets`

### 4. Uri Lifecycle Could Break Flashing After Picker Return

Android document picker Uris are not normal file paths. If the app stores only a Uri and later loses permission, flashing can fail unexpectedly.

Mitigation:

- copy the selected package into app-private storage immediately after selection
- validate from the copied file or copied bytes
- keep local package state scoped to the current route/session for the initial implementation

### 5. Large Packages Could Cause Memory Pressure

The current programmer consumes in-memory segment bytes. Large package files could increase memory pressure on lower-end Android devices.

Mitigation:

- enforce a maximum total firmware byte limit initially
- report a clear validation error if the package exceeds limits
- defer streaming support until real package sizes require it

### 6. Replacement Semantics Could Surprise Users

Because local package selection fully replaces current project selection, a failed local validation might leave the page in an invalid local state instead of silently falling back to the previous remote project.

Mitigation:

- show clear recovery actions: select a remote project or choose another local package
- preserve remote project list visibility in the expanded selector
- avoid automatic fallback, because it would make the selected flash input ambiguous

---

## Architect Review Notes

Initial design position:

- local package import is an execution input, unlike server package download, which is an export capability
- the correct convergence point is `DownloadedFirmwareAssets`
- local package selection must be first-class route state, not a synthetic service project
- replacement semantics are intentional: local selection supersedes remote selection until the user chooses another input
