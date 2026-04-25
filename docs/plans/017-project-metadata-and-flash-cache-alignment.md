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
