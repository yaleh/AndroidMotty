# Proposal: Flash Package Download And Firmware Contract Clarification

**Status:** Reviewed Draft  
**Date:** 2026-04-21  
**Scope:** Flash task download UX, MOTTY server artifact contract usage, and Android flash pipeline boundaries  
**Repository Context:** Current Flash UI and runtime wiring live in [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt), [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt), [FirmwareArtifactDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/FirmwareArtifactDownloader.kt), [ProjectDto.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/ProjectDto.kt), and [ProjectRepository.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectRepository.kt). The server contract reference is [server-api.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/references/server-api.md).

---

## Background

The Android client already treats flashing as a task-local workflow:

- [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt) renders project selection, artifact summary, progress, and the `Start flash` action inside the `flash` route.
- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) wires `flash` to `MonitorSessionRuntime.startFlash(...)`.
- [FirmwareArtifactDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/FirmwareArtifactDownloader.kt) downloads per-file firmware assets from `/firmware/{project_id}/{filename}` and flash parameters from `/sdk/flash_para/{chip}`.

The current client, however, only models part of the documented service contract:

- [server-api.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/references/server-api.md) defines `GET /api/projects/{project_id}/package`, which returns a standard zip package containing `firmware.json`, `flash_para.bin`, and all referenced firmware files.
- The same document also states that `/api/projects` returns `package.available`, `package.filename`, and `package.reason`.
- The current DTO and repository layer do not expose that package metadata, so the Flash page cannot show whether a package is exportable or offer a package download action.

There are two separate product needs here, and they should not be collapsed into one mechanism:

1. operators may want to download a project's standard zip package for export, sharing, or offline inspection
2. the Android flashing pipeline must fetch the exact per-artifact files it programs through the documented firmware and flash-parameter endpoints

The second point is critical. The flash runtime currently consumes structured segments with explicit addresses, chip identity, and a dedicated `flash_para.bin` payload. Replacing that runtime input with a zip download would blur two distinct contracts:

- package export contract: one downloadable bundle for humans or external tools
- flash execution contract: per-artifact retrieval and explicit addressing used by the Android flashing runtime

The user requirement for this proposal is therefore precise:

- add zip package download capability on the Flash page
- do not switch the Android flashing path to the zip endpoint

---

## Goals

This proposal aims to:

1. expose project package metadata from `/api/projects` to the Android client
2. add a secondary Flash-page action that downloads `/api/projects/{project_id}/package` when the selected project supports it
3. keep Android flashing on `/firmware/{project_id}/{filename}` plus `/sdk/flash_para/{chip}`
4. make the UI explain when package download is unavailable through `package.reason`
5. tighten the contract model so package export behavior and flash execution behavior are explicitly separate

Non-goals:

- changing `Bl61xFlashProgrammer` to read zip files directly
- replacing the current per-artifact flashing transport with archive extraction logic
- redesigning the Flash task information architecture beyond the download/export capability needed here
- making package download a serial-session operation or a new `SessionOwner`
- changing server behavior

---

## Design

## 1. Extend The Project Contract Model

The Android client should add package metadata to its project contract model:

- `package.available`
- `package.filename`
- `package.reason`

That metadata should flow through:

- DTO parsing from `/api/projects`
- repository mapping into Flash-facing UI state
- Flash task rendering

This keeps package exportability visible at the same level where artifact count, chip, erase mode, and baud rate are already visible.

The design should also correct the documented contract gap around firmware addresses:

- `server-api.md` allows `firmware[*].addr` to be `null`
- package metadata and fallback project handling should not assume all projects are flashable

This matters because package availability and flashability are related but not identical:

- a project may appear in `/api/projects` but be unsuitable for standard package export
- a fallback project may have `package.available == false`, `chip == "unknown"`, or `addr == null`

The client model must represent those states explicitly instead of treating every listed project as equally flash-ready.

## 2. Add A Dedicated Package Download Capability

The Flash page should add a task-local secondary action for package export:

- action name should read as download/export, not as start/program
- it should target the currently selected project
- it should call `GET /api/projects/{project_id}/package`
- it should be disabled or replaced with explanatory copy when `package.available == false`
- it should remain available only as an HTTP export action, not as part of `MonitorSessionRuntime.startFlash(...)`

This action belongs on the Flash page because:

- package contents are project-specific firmware deliverables
- users selecting firmware artifacts are already in Flash context
- adding the action elsewhere would separate export from the project/artifact review surface

The downloaded file should retain the server-provided filename semantics where practical. The Android side may use explicit save/share flow semantics, but that is an implementation detail for the later plan. The contract boundary remains the package endpoint.

The package downloader should be a separate API/repository capability from `FirmwareArtifactDownloader`. Reusing the same low-level HTTP fetcher is acceptable, but the public responsibilities must remain separate:

- package export: returns or writes one zip payload using `/api/projects/{project_id}/package`
- flash artifact acquisition: returns `DownloadedFirmwareAssets` using `/firmware/...` and `/sdk/flash_para/...`

## 3. Keep Flash Execution On Firmware And Flash-Parameter Endpoints

Android flashing should continue to use:

- `/firmware/{project_id}/{filename}`
- `/sdk/flash_para/{chip}`

That path should remain the only source for `FirmwareArtifactDownloader`.

Reasons:

1. the current flashing runtime already consumes discrete segments with addresses and dedicated `flash_para.bin`
2. downloading a zip only to unpack and reconstruct the same segment set would add I/O, cache complexity, and failure modes without adding execution value
3. the `/firmware/...` endpoint is the documented artifact-serving contract for individual files; using it keeps the runtime aligned with the explicit execution model
4. package export remains useful even when the Android runtime does not need the archive itself

This proposal therefore draws a hard architectural boundary:

- package zip is a user-facing download/export artifact
- per-file endpoints remain the machine-facing flash input path

## 4. Separate Exportability From Flash Readiness In The UI

The Flash task should distinguish at least three states:

1. flash-ready and package-downloadable
2. flash-ready but package not downloadable
3. listed project but not flash-ready under the Android client contract

Examples of non-ready states from [server-api.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/references/server-api.md):

- `package.available == false`
- `chip == "unknown"`
- `firmware[*].addr == null`

The UI should not imply that package download failure means flash failure, or vice versa. Those are different outcomes.

Recommended UX treatment:

- package download button uses package availability only
- start-flash enablement depends on flashability rules such as known chip and complete addressed firmware segments
- explanatory copy should cite the server-provided package reason when package export is unavailable

## 5. Error Semantics Must Stay Endpoint-Specific

The client should preserve the meaning of each endpoint:

- `/api/projects/{project_id}/package`
  - `404` means the project does not exist
  - `409` means package export is unavailable
- `/firmware/{project_id}/{filename}`
  - `404` means the project or file does not exist
  - `403` means file access escaped the allowed namespace
- `/sdk/flash_para/{chip}`
  - `400` means unsupported chip
  - `503` means SDK data is unavailable

This is another reason not to route flashing through the zip endpoint. Package export errors should not become flash transport errors.

## 6. Storage And Lifecycle Boundaries

Package download should not require opening a USB device, taking serial ownership, or blocking task navigation through runtime ownership state.

The implementation plan may choose an Android storage strategy such as an app cache file followed by a share/save handoff, or a document-creation flow if the UX requires explicit destination selection. The proposal does not mandate that detail, but it does mandate these constraints:

- package bytes must not be written into the firmware-artifact execution cache as if they were flash inputs
- package download progress and errors should be UI state for the Flash page, not `FlashProgress`
- cancelling or failing package export must not call `flashProgrammer.abort()`
- a package export in progress must not imply that the device is being programmed

---

## Tradeoffs

## Option A: Use The Zip Package For Both Download And Flashing

Pros:

- one artifact acquisition path to explain conceptually

Cons:

- couples export semantics to flashing execution
- introduces unzip, manifest-read, and archive-cache complexity into the flash runtime
- weakens endpoint-specific error handling
- makes the Android runtime depend on package availability even though the server already exposes per-file flash inputs

Conclusion: reject.

## Option B: Add Package Download As A Separate Flash-Page Capability While Keeping Current Flash Retrieval

Pros:

- matches the user requirement directly
- preserves the existing runtime-oriented flashing path
- exposes more of the documented server contract without overloading the flash runtime
- keeps package export useful for operators without making it mandatory for device programming

Cons:

- requires richer project models and UI states
- adds one more Flash-page action that must be visually secondary to `Start flash`

Conclusion: recommended.

## Option C: Ignore Package Metadata Entirely

Pros:

- least immediate implementation work

Cons:

- leaves documented server capability unused
- prevents users from downloading a standard project package from Android
- keeps `/api/projects` modeling incomplete

Conclusion: reject.

---

## Risks

## 1. The Flash Page Could Blur Download And Execution Actions

If the new zip action is styled or placed like the primary flash CTA, users may confuse "download package" with "program device".

Mitigation:

- keep `Start flash` as the only primary destructive/execution action
- make package download visibly secondary and project-scoped

## 2. Contract Modeling Could Still Assume Every Project Is Flashable

If package metadata lands but `chip == "unknown"` or `addr == null` remain unmodeled, the client will still misrepresent fallback projects.

Mitigation:

- update the project contract comprehensively
- represent flash readiness separately from package availability

## 3. Package Download Could Leak Into Runtime Ownership Logic

If download handling is wired through `MonitorSessionRuntime`, a pure HTTP export action could become entangled with serial-port ownership.

Mitigation:

- keep package download in repository/API/UI layers
- do not make package export a session owner or runtime mode

## 4. Flashing Could Accidentally Regress To Archive-Based Inputs Later

Once zip download exists, later work may be tempted to reuse it for flashing "for convenience".

Mitigation:

- record the explicit architectural boundary in both proposal and plan
- keep `FirmwareArtifactDownloader` responsibility limited to per-file retrieval for flash execution

## 5. Android Storage Semantics Could Become Larger Than The Feature

If package export tries to solve full file management, history, and archive browsing immediately, the stage will grow beyond the actual API-alignment goal.

Mitigation:

- start with one deterministic package export path
- avoid building a package manager or archive viewer
- treat share/save polish as secondary to correct endpoint usage and user-visible status

---

## Architect Review Result

The proposal is accepted after review with stricter boundaries.

The important correction is that the zip endpoint must not be described as a replacement or optimization for flashing. It is a separate user-facing export capability. The existing flashing runtime is already built around per-segment bytes and explicit addresses; making it depend on zip extraction would add complexity and would contradict the user's explicit requirement.

Implementation must therefore satisfy these constraints:

1. `ProjectDto` and `ProjectSummary` must carry package metadata without losing the existing firmware metadata.
2. `firmware[*].addr` nullability and `chip == "unknown"` must be modeled so the Flash page can distinguish flash readiness from package availability.
3. package download must be implemented as a separate API/repository capability, not by modifying `FirmwareArtifactDownloader` into an archive-first execution source.
4. `Start flash` must continue to call the per-file artifact path.
5. package export state must stay out of `MonitorSessionRuntime` and must not introduce a new session owner.
6. the Flash UI must keep package download visually secondary to the programming action.
7. tests must prove that package download uses `/api/projects/{project_id}/package` and flash still uses `/firmware/{project_id}/{filename}` plus `/sdk/flash_para/{chip}`.

---

## Conclusion

The Android client should model the MOTTY package contract fully enough to let users download a project's standard zip package from the Flash page, but it should not repurpose that archive as the flashing input path.

The clean boundary is:

- package endpoint for operator-facing download/export
- firmware and flash-parameter endpoints for Android flash execution

That separation keeps the Flash task honest, aligns with the documented server API, and avoids conflating archive convenience with programming-time transport requirements.
