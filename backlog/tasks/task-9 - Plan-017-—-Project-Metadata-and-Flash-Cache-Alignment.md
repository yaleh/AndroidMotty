---
id: TASK-9
title: Plan 017 — Project Metadata and Flash Cache Alignment
status: To Do
assignee: []
created_date: '2026-05-07 06:33'
updated_date: '2026-05-07 06:45'
labels:
  - plan-017
dependencies: []
documentation:
  - docs/plans/017-project-metadata-and-flash-cache-alignment.md
  - docs/proposals/proposal-project-metadata-and-flash-cache-alignment.md
ordinal: 9000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
# Proposal: Project Metadata And Flash Cache Alignment

**Status:** Reviewed Draft  
**Date:** 2026-04-26  
**Scope:** align Android project modeling, Flash-page metadata presentation, and flash-asset cache invalidation with the current MOTTY server contract  
**Repository Context:** current service parsing and project mapping live in [ProjectDto.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/ProjectDto.kt), [MottyApiParser.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/MottyApiParser.kt), [ProjectRepository.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectRepository.kt), and [ProjectListScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectListScreen.kt). Flash-page rendering and route wiring live in [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt) and [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt). Flash artifact download and cache behavior live in [FirmwareArtifactDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/FirmwareArtifactDownloader.kt) and [MonitorSessionRuntime.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt). The server contract reference is [server-api.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/references/server-api.md).

---

## Background

The current Android client still models the older minimum `/api/projects` contract:

- [ProjectDto.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/ProjectDto.kt) only carries `id`, `name`, `chip`, `erase`, `baud_rate`, `package`, and per-firmware `name/file/addr`.
- [MottyApiParser.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/MottyApiParser.kt) parses only those fields.
- [ProjectRepository.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectRepository.kt) therefore cannot expose richer server metadata to the Flash page.

The current server reference now documents additional public metadata:

- project-level `revision`
- per-firmware `size_bytes`
- per-firmware `modified_at`
- per-firmware `sha256`

That contract is explicit in [server-api.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/references/server-api.md), and the same document also states that `GET /api/projects`, `GET /api/projects/{project_id}/package`, and `GET /firmware/{project_id}/{filename}` refresh project discovery and file metadata on each request rather than serving only a startup snapshot.

This creates a concrete client-side mismatch:

1. the Android UI cannot show metadata that the server now treats as public and behavior-relevant
2. the flash asset cache still keys firmware bytes only by `project.id` and `firmware.file`
3. switching `baseUrl`, or changing server-side firmware contents without renaming the file, can cause the app to reuse stale cached bytes during flashing

The current flash execution path confirms the risk:

- [AppShell.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/AppShell.kt) constructs a disk-backed `FileBinaryAssetCache` under `context.cacheDir/firmware-artifacts`
- [FirmwareArtifactDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/FirmwareArtifactDownloader.kt) reads that cache before hitting the network
- [MonitorSessionRuntime.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt) uses that downloader for remote flash runs

By contrast, the user-facing package export flow intentionally remains separate:

- [ProjectPackageDownloader.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/ProjectPackageDownloader.kt) fetches `/api/projects/{project_id}/package`
- the package save flow does not populate the firmware execution cache

The required change is therefore not "add more labels". It is a contract-alignment change across:

- service parsing
- UI state modeling
- Flash-page presentation
- flash execution cache invalidation

---

## Goals

Primary goals:

1. model the current public `/api/projects` metadata contract in the Android client
2. display project-level and per-artifact metadata on the Flash page for remote projects
3. prevent stale firmware-byte reuse when server-visible project contents change
4. preserve the existing separation between package download and flash execution
5. keep flash readiness rules distinct from metadata visibility

Secondary goals:

1. expose enough metadata to support future diagnostics and operator review without another contract refactor
2. make cache invalidation deterministic rather than timing-based
3. keep local package flashing supported without forcing local packages to mimic server-only metadata

Non-goals:

- changing server behavior or the documented response format
- routing flash execution through the package zip endpoint
- requiring HTTP conditional requests such as ETag or If-None-Match
- redesigning the Flash page beyond the metadata and cache-correctness work needed here
- introducing a global cache manager for unrelated app assets

---

## Proposed Design

## 1. Extend The Android Project Contract To Match Current Public Metadata

The Android client should add these fields to its project contract model:

- project-level `revision: String?`
- per-firmware `sizeBytes: Long?`
- per-firmware `modifiedAt: String?`
- per-firmware `sha256: String?`

These should flow through:

- DTOs in [ProjectDto.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/ProjectDto.kt)
- JSON parsing in [MottyApiParser.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/data/api/MottyApiParser.kt)
- repository mapping in [ProjectRepository.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectRepository.kt)
- Flash-page-facing summaries in [ProjectListScreen.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectListScreen.kt) and [TaskPages.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/app/TaskPages.kt)

The parser should treat these metadata fields as optional because the server contract already allows degradation to `null` for file-derived values such as `size_bytes`, `modified_at`, and `sha256`.

## 2. Show Metadata On The Flash Page Without Changing Flashability Rules

The Flash page should surface the new metadata for the selected remote project:

- selected project `revision`
- each firmware item's `size_bytes` when present
- each firmware item's `modified_at` when present
- each firmware item's `sha256` when present

Recommended presentation:

- keep project summary information near the existing package, erase, and artifact count copy
- keep per-artifact metadata with the existing artifact list rather than creating a separate diagnostics route
- render absent metadata as omitted or as a neutral placeholder, not as an error state

The important boundary is that metadata visibility must not alter flash readiness semantics. The current readiness rule in [ProjectRepository.kt](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/app/src/main/java/com/example/androidmotty/feature/projects/ProjectRepository.kt) is based on known chip and complete firmware addresses. That should remain true.

This prevents the UI from conflating:

- "metadata missing because server degraded the field to null"
- "project is not flashable"

Those are different outcomes and should remain modeled separately.

## 3. Re-Key The Flash Artifact Cache By Server Identity And Content Identity

The current cache key is too weak:

- `firmware/{project.id}/{firmware.file}`
- `sdk/flash_para/{project.chip}`

This key design is unsafe because it ignores:

- which server the asset came from
- which project revision the asset belongs to
- whether the file content hash changed while the filename stayed stable

The firmware cache key should therefore include both server identity and stable content identity. Recommended priority:

1. include normalized `baseUrl`
2. include `project.id`
3. include `firmware.file`
4. include `firmware.sha256` when available
5. otherwise include `project.revision` when available

This yields a practical rule:

- prefer `sha256` as the strongest per-file cache discriminator
- fall back to `revision` when `sha256` is missing
- still segregate by `baseUrl` even when both are missing

The implementation should not write raw `baseUrl` text directly into filesystem paths. The server identity component should be encoded into a path-safe stable token, such as a normalized-string hash, so cache layout remains valid on disk and does not depend on URL punctuation.

This change directly aligns with [server-api.md](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/docs/references/server-api.md), which defines `sha256` as suitable for client-side reuse of single-file caches and `revision` as the project-level public snapshot version.

## 4. Keep `flash_para.bin` Cached Separately, But Scope It By Server

The server contract does not expose `sha256` or `revision` for `GET /sdk/flash_para/{chip}`. The client therefore should not invent stronger identity than it actually has.

Recommended cache key for flash parameters:

- normalized `baseUrl`
- `chip`

This is already safer than the current key because it prevents two different servers from sharing one `sdk/flash_para/{chip}` cache entry accidentally.

As with firmware assets, the server-identity component should be path-safe and deterministic rather than a raw URL string.

The client should not block this proposal on new server metadata for `flash_para.bin`. If stronger server-side identity for flash parameters is needed later, that can be a follow-up contract proposal.

## 5. Do Not Route Metadata Display Through Package Download

The Flash page should continue to obtain metadata from `/api/projects`, not by downloading and inspecting the package zip.

Reasons:

1. `/api/projects` is the authoritative metadata listing contract
2. package download is optional and user-initiated
3. making metadata display depend on zip download would blur export and execution concerns
4. metadata should be visible before the user decides to download a package or start a flash run

This preserves the existing boundary:

- project listing and metadata come from `/api/projects`
- per-file flash execution assets come from `/firmware/...` and `/sdk/flash_para/...`
- package export remains a separate user-facing action

## 6. Remote And Local Flash Sources Must Remain Comparable But Not Artificially Symmetric

The Flash page already supports both remote projects and local package import. The new server metadata should be displayed for remote projects because the server contract now publishes it.

The client should not force local packages to expose fake `revision`, `modified_at`, or `sha256` values just to mirror the remote UI exactly. For local package selection:

- continue to display the existing package-derived fields
- show remote-only metadata only when the selected source is a remote project

This keeps the data model honest and avoids inventing semantics the local package format does not currently guarantee.

---

## Tradeoffs

## Option A: Parse The New Metadata But Leave Cache Keys Unchanged

Pros:

- smaller immediate code change
- enables UI improvements quickly

Cons:

- leaves the stale-flash risk unresolved
- still allows cross-server cache collisions for identical `project.id` and filename
- contradicts the server documentation that now provides content identity specifically for cache reuse

Conclusion: reject.

## Option B: Align Both Metadata Modeling And Cache Identity

Pros:

- resolves the real correctness issue rather than only the UI gap
- uses documented `sha256` and `revision` fields for the purpose they were added to support
- preserves the existing flash transport boundary
- keeps metadata visible to operators before they start a flash run

Cons:

- touches DTOs, repository mapping, UI state, and cache logic together
- requires more test updates than a UI-only change

Conclusion: recommended.

## Option C: Disable On-Disk Firmware Caching Entirely

Pros:

- removes stale-cache risk by brute force
- simplest conceptual invalidation story

Cons:

- regresses repeat flash performance
- wastes the server-provided metadata meant to support safe client reuse
- does not solve the missing metadata display work

Conclusion: reject.

---

## Risks

## 1. Metadata Could Be Rendered As If It Were Guaranteed

If the UI treats `size_bytes`, `modified_at`, or `sha256` as always present, fallback or degraded server states will look broken.

Mitigation:

- keep these fields nullable end-to-end
- render missing values as absent metadata, not as parse failures

## 2. Cache-Key Migration Could Strand Old Files On Disk

Changing key format will leave old cache entries under the previous directory layout.

Mitigation:

- accept orphaned old entries in app cache as temporary and non-fatal
- optionally add a narrowly scoped cleanup step if the implementation remains small and low-risk

## 3. UI Density Could Regress On The Flash Page

Adding revision, size, timestamp, and hashes could make the artifact list noisy.

Mitigation:

- keep revision in the project summary, not repeated per row
- keep per-artifact metadata visually secondary and monospace where appropriate
- avoid turning the panel into a raw JSON dump

## 4. The Client Could Over-Rely On `revision` When `sha256` Exists

If cache invalidation is keyed only by `revision`, a server could theoretically change one artifact without reflecting that in a bugged project revision implementation.

Mitigation:

- prefer `sha256` when present
- use `revision` only as the fallback discriminator

## 5. Flash-Parameter Cache Identity Remains Weaker Than Firmware Identity

Because the server does not publish `flash_para.bin` content metadata, the client cannot guarantee content-addressed cache reuse for that file yet.

Mitigation:

- scope `flash_para.bin` by `baseUrl` and `chip`
- document this residual limitation explicitly rather than pretending it is solved

---

## Architect Review Result

This proposal is accepted with stricter cache-correctness constraints.

The earlier client implementation was adequate only while the app ignored the richer server contract and treated the firmware cache as a best-effort optimization. That is no longer defensible. Once the server publishes `revision` and `sha256` as public fields, the Android client must use them deliberately.

Implementation must satisfy these constraints:

1. `/api/projects` parsing must retain nullable metadata without degrading existing fallback-project behavior
2. Flash-page metadata display must not change the current flash-readiness gate
3. remote firmware cache keys must include normalized `baseUrl` and must prefer `sha256` over `revision`
4. cache-key server identity must be converted into a path-safe stable token before writing to disk
5. `flash_para.bin` cache keys must at least include normalized `baseUrl` and `chip`
6. package download flow must remain outside the flash execution cache and outside runtime ownership logic
7. tests must prove both metadata parsing and stale-cache prevention behavior against changed cache keys

The main architectural correction here is not visual polish. It is making the Android flash pipeline consume the server's current identity model instead of continuing to trust filename-only cache reuse.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
# Plan: Project Metadata And Flash Cache Alignment

**Plan ID:** 017  
**Date:** 2026-04-26  
**Proposal:** `docs/proposals/proposal-project-metadata-and-flash-cache-alignment.md`

---

## Phase Overview

### Phase 1. Service Contract Model Extension

Dependency: `009-flash-package-download-and-firmware-contract`, `014-flash-package-public-download-save`

Goal:

- extend Android project parsing and mapping so the app retains `revision`, `size_bytes`, `modified_at`, and `sha256` from `/api/projects` without changing existing fallback-project readiness rules

Stages:

1. `P1-S1` Add failing parser and repository tests for project-level `revision`, per-artifact metadata nullability, and preservation of current fallback-project behavior.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Extend DTOs, parser, and repository/UI summary models to carry nullable metadata end-to-end for remote projects.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Update fixtures and any contract-facing test helpers so the richer `/api/projects` shape becomes the default tested payload.
   - Scope limit: <=160 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- `ProjectDto`, parser output, and `ProjectSummary` retain `revision`, `sizeBytes`, `modifiedAt`, and `sha256`
- nullable metadata does not break parsing for fallback projects with `addr == null` or degraded file metadata
- `isFlashReady` remains driven by chip/address readiness rather than metadata presence
- touched parsing and mapping logic has >=80% automated coverage

### Phase 2. Flash Asset Cache Re-Keying

Dependency: Phase 1

Goal:

- eliminate stale remote flashing caused by filename-only disk cache reuse, while preserving the current per-file flash execution path

Stages:

1. `P2-S1` Add failing downloader tests that prove remote firmware cache keys are segregated by server identity and refreshed when `sha256` or `revision` changes.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Refactor `FirmwareArtifactDownloader` cache-key generation so firmware assets use a path-safe server token plus file/content identity, preferring `sha256` over `revision`.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Scope `flash_para.bin` cache entries by server token and chip, and add explicit tests for the residual weaker identity model.
   - Scope limit: <=160 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- remote firmware cache reuse no longer depends only on `project.id` and filename
- the same `project.id/file` from two different `baseUrl` values cannot share one cache entry
- changed `sha256` causes a cache miss even when the filename is unchanged
- when `sha256` is absent, `revision` is used as the fallback discriminator
- `flash_para.bin` cache entries are segregated by server token and chip
- touched downloader and cache-key logic has >=80% automated coverage

### Phase 3. Flash Metadata Presentation And End-To-End Validation

Dependency: Phase 2, `012-flash-task-information-architecture-cleanup`

Goal:

- surface the richer remote-project metadata on the Flash page without changing local-package semantics or current flash-start gating

Stages:

1. `P3-S1` Add failing UI or presenter tests that assert the Flash page shows remote-project revision and per-artifact metadata when present, and does not require the same fields for local packages.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Update Flash-page presentation to show revision in the project summary and per-artifact metadata in a visually secondary form while preserving current package-download and start-flash affordances.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Run final validation and tighten assertions that metadata visibility does not alter flash-readiness rules, package-download flow, or runtime ownership boundaries.
   - Scope limit: <=140 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- selected remote projects show `revision` when available
- selected remote firmware rows show `size_bytes`, `modified_at`, and `sha256` when available
- local package rendering remains honest and does not invent server-only metadata
- `Start flash` enablement remains unchanged for ready versus non-ready projects
- package download remains separate from flash execution state
- touched Flash-page presentation logic has >=80% automated coverage

---

## Cross-Phase Rules

- Keep `/api/projects` as the metadata source of truth; do not derive displayed metadata from package zip download.
- Do not route flash execution through `/api/projects/{project_id}/package`.
- Do not make metadata presence part of the flash-readiness predicate.
- Convert server identity used in disk cache keys into a path-safe stable token; do not write raw URLs into cache paths.
- Prefer `sha256` over `revision` for firmware cache identity whenever both are present.
- Keep `flash_para.bin` cache behavior explicitly separate from firmware-file cache behavior.
- Keep each stage independently reviewable and within the code-size limit.
- Keep each phase within <=500 lines of planned production churn, excluding tests and fixtures where practical.
- Use TDD in every stage before implementation changes land.

---

## Test Strategy

TDD expectation:

- write failing parser and repository tests first for nullable metadata propagation
- write failing downloader tests first for server-segregated and content-aware cache identity
- write failing Flash-page tests first for remote metadata visibility and unchanged local-package behavior

Coverage target:

- >=80% coverage for all touched parsing, repository mapping, cache-key, and Flash-page presentation logic

Recommended checks:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:testDebugUnitTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:assembleDebugAndroidTest
.\gradlew.bat --no-daemon "-Dkotlin.incremental=false" :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.androidmotty.data.api.FirmwareArtifactDownloaderTest,com.example.androidmotty.data.api.MottyApiParserTest,com.example.androidmotty.feature.projects.ProjectRepositoryTest,com.example.androidmotty.app.FlashTaskPageTest"
```

Manual validation expectations:

1. point the app at a server returning the current `/api/projects` payload with `revision`, `size_bytes`, `modified_at`, and `sha256`
2. verify the Flash page shows revision at project level and available metadata for each remote artifact
3. verify fallback or degraded metadata values render as absent information rather than as Flash-page errors
4. verify local package selection still renders only package-local fields and does not display invented remote metadata
5. perform two flash attempts against the same project after changing server-side firmware content without renaming the file, and verify the second run fetches fresh bytes when `sha256` or `revision` changes
6. switch between two different `baseUrl` values exposing the same `project.id/file` names and verify remote flashing does not reuse the wrong server's cached bytes
7. verify package download still works as before and does not populate or depend on the firmware execution cache

---

## Dependency Notes

- Phase 1 lands first because cache-key and UI work both depend on richer project metadata being available in the Android model.
- Phase 2 depends on Phase 1 because content-aware cache identity needs `sha256` and `revision` in the runtime-facing project model.
- Phase 3 depends on Phase 2 because the final UX should be reviewed only after the correctness issue in remote flashing has been fixed.

---

## Review Notes

Proposal/plan alignment checks for this plan:

- the plan addresses both documented gaps: metadata visibility and stale remote flash cache reuse
- the plan keeps package export separate from flash execution, matching the earlier accepted flash/package boundary
- the plan treats `sha256` as the primary firmware cache discriminator and `revision` as the fallback discriminator
- the plan keeps `flash_para.bin` scoped by server and chip while explicitly documenting the weaker identity guarantee
- the plan keeps local-package UI honest instead of forcing artificial symmetry with remote project metadata
<!-- SECTION:PLAN:END -->
