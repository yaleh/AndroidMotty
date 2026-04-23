# Proposal: Flash Package Public Download Save

**Status:** Reviewed Draft  
**Date:** 2026-04-23  
**Scope:** make FLASH remote package download land in a user-visible public document destination instead of app-private storage  
**Repository Context:** FLASH route wiring lives in [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) and [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt). Remote package download transport is implemented in [ProjectPackageDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/ProjectPackageDownloader.kt). Local package import uses Android document-selection semantics in [LocalFlashPackageImporter.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/LocalFlashPackageImporter.kt). The package endpoint contract is documented in [server-api.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/references/server-api.md).

---

## Background

The current FLASH page already exposes a secondary `Download package` action for remote projects. The server contract is correct: `GET /api/projects/{project_id}/package` returns one standard zip package that is suitable for export or offline reuse.

The current Android save path is not correct for the user workflow. `ProjectPackageDownloader` writes package bytes into:

- `context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)/motty-packages`
- or `context.filesDir/motty-packages` as a fallback

That location is app-private storage. On modern Android devices, the system document picker used by local package import (`ActivityResultContracts.OpenDocument`) does not reliably expose app-private `Android/data/...` directories back to the user. The result is a broken round-trip:

1. user taps `Download package`
2. app says the package was saved
3. user taps `Local package...`
4. the file picker cannot see the saved package

This is not a parsing or flashing bug. It is a storage-contract bug between two adjacent features:

- remote package export should produce a user-visible document
- local package import expects a user-visible document provider source

The user requirement for this proposal is explicit:

- change download to save into real public `Downloads` or equivalent SAF `CreateDocument` destination
- keep the rest of FLASH behavior intact

---

## Goals

Primary goals:

1. make remote package download save into a user-visible document destination
2. use Android's Storage Access Framework `CreateDocument` flow as the authoritative save path
3. preserve the server-provided filename where practical
4. keep package download a secondary FLASH-page action, separate from flashing runtime ownership
5. make downloaded packages immediately discoverable by the same document-provider ecosystem used by `Local package...`

Secondary goals:

1. tighten UI copy so success messages describe the actual user-selected destination instead of an internal app directory
2. keep package-download progress and error state task-local to FLASH
3. keep remote package export behavior compatible with the existing local package import feature

Non-goals:

- changing the `/api/projects/{project_id}/package` endpoint
- changing local package parsing rules
- changing remote flashing transport endpoints
- making package download a background service or system notification workflow
- adding a package manager or recent-download catalog in-app

---

## Proposed Design

## 1. Replace App-Private File Storage With User-Chosen Document Save

The package downloader should stop owning a filesystem root directory. Instead, the route owner should orchestrate:

1. ask the user where to save via `ActivityResultContracts.CreateDocument("application/zip")`
2. receive a destination `Uri`
3. download package bytes from `/api/projects/{project_id}/package`
4. write bytes to the chosen document via `ContentResolver.openOutputStream(uri)`

This aligns Android save behavior with user expectations and with the later import flow.

The design should prefer SAF over direct writes into shared filesystem paths because:

- SAF works across modern Android storage restrictions
- the user chooses the destination explicitly
- the resulting file is visible in normal document providers
- no additional storage permissions are required for the core flow

## 2. Keep Network Download Separate From Document Write

The current `ProjectPackageDownloader` combines:

- package endpoint fetch
- filename resolution
- local file write

That shape was acceptable for app-private export, but it is now too rigid. The design should split responsibilities:

- network/API layer: fetch package bytes from `/api/projects/{project_id}/package`
- route/save layer: obtain the destination `Uri` and stream bytes into it

This preserves the architectural boundary accepted in [proposal-flash-package-download-and-firmware-contract.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/proposals/proposal-flash-package-download-and-firmware-contract.md):

- package export remains a pure HTTP export capability
- flashing still uses per-file firmware endpoints

## 3. Route-Owned Save Lifecycle

The FLASH route in `AppShell.kt` should own the `CreateDocument` launcher because it already owns:

- selected remote/local flash source
- package download UI state
- route-local side effects for package import and flash start

Recommended lifecycle:

1. user taps `Download package`
2. route resolves the selected remote project and proposed filename
3. route launches `CreateDocument`
4. if the user cancels, keep existing state and show no false success
5. if the user confirms, route downloads bytes and writes to the returned `Uri`
6. route updates `PackageDownloadUiState` with truthful success or failure messaging

The selected project must not be lost if the save dialog is cancelled.

## 4. User-Facing Success And Failure Semantics

Current success text reports an internal app path such as `Saved to motty-package/...`, which is both inaccurate and not actionable.

The new UX should report one of:

- `Saved package to Downloads`
- `Saved package as webesp-firmware.zip`
- or a document-display-name-based message derived from the selected `Uri`

The exact copy can be simple, but it must not imply a directory that the user cannot browse.

Failure states should stay endpoint- and save-stage-specific:

- `CreateDocument` cancelled: no error toast-equivalent state, no success state
- HTTP `404`: package not found
- HTTP `409`: package unavailable
- output-stream open/write failure: save failed

Package download failure still must not involve `MonitorSessionRuntime`, `FlashProgress`, or USB ownership changes.

## 5. Compatibility With Local Package Import

This work should explicitly improve the round-trip between:

- remote `Download package`
- local `Local package...`

The proposal does not require automatic re-import after saving. But it does require that the saved package now lands in a location exposed by document providers, so users can select it again through `OpenDocument`.

This is the critical product closure:

- export produces a visible user document
- import consumes visible user documents

## 6. Fallback Strategy

The primary path should be SAF `CreateDocument`.

If the route cannot obtain a writable destination `Uri`, the operation should fail or be cancelled explicitly. It should not silently fall back to app-private storage, because that would recreate the same invisible-download bug while pretending the problem is solved.

---

## Tradeoffs

## Option A: Keep App-Private Save And Only Adjust Copy

Pros:

- very small implementation change

Cons:

- does not solve discoverability
- still breaks the round-trip into local import
- keeps the user-facing bug intact

Conclusion: reject.

## Option B: Save Through SAF `CreateDocument`

Pros:

- user-visible destination
- aligned with modern Android storage rules
- no hidden private-directory behavior
- naturally compatible with later `OpenDocument` import

Cons:

- adds one more user interaction before save completes
- requires route-owned launcher coordination

Conclusion: recommended.

## Option C: Write Directly To Shared Downloads Filesystem Path

Pros:

- can look simpler conceptually

Cons:

- more fragile under scoped storage
- may require storage-policy handling that SAF avoids
- still less deterministic than user-chosen document creation

Conclusion: reject for the default path.

---

## Risks

## 1. The Route Could Confuse Save-Dialog Cancellation With Download Failure

Mitigation:

- model cancellation explicitly and preserve existing UI state

## 2. The Refactor Could Blur Network Fetch And Document Write Responsibilities

Mitigation:

- keep HTTP fetcher and URI writer separate in code structure

## 3. Success Copy Could Still Be Misleading

Mitigation:

- only report destination data that actually comes from the chosen document or the selected filename

## 4. Existing Local Package Flow Could Regress Indirectly

Mitigation:

- add validation that a package saved through the new path is selectable again through `OpenDocument`

## 5. Hidden Fallbacks Could Reintroduce The Bug

Mitigation:

- forbid silent fallback to app-private storage once SAF save is introduced

---

## Architect Review Result

This proposal is accepted with stricter storage-boundary constraints.

The current behavior is architecturally inconsistent: export writes to an app-private path while import expects a user-browsable document source. That violates the feature boundary even though each feature works in isolation.

Implementation must satisfy these constraints:

1. package bytes must be saved through a user-visible document destination selected via SAF
2. the route must not silently fall back to app-private storage on cancellation or failure
3. package export state must remain outside `MonitorSessionRuntime` and outside `FlashProgress`
4. the package endpoint contract must remain unchanged and distinct from flash execution transport
5. success messaging must describe the actual saved document, not an internal path
6. tests and manual validation must prove that a downloaded package can be selected again through the local-package import flow on supported devices

With those constraints, the change is coherent and necessary.

---

## Conclusion

FLASH remote package download should stop writing into app-private storage and instead save through Android's public document flow using `CreateDocument`.

That is the only approach in this scope that closes the actual user-facing gap:

- export becomes visible and user-controlled
- import can see the exported file again
- flashing transport boundaries remain intact
