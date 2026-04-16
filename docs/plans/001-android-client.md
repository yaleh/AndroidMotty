# Plan: Android Native Client for MOTTY

**Plan ID:** 001  
**Date:** 2026-04-17  
**Proposal:** `docs/proposals/proposal-android-client.md`

---

## Phase Overview

### Phase 1. Contract and App Skeleton

Dependency: none

Goal:

- turn the current scaffold into a testable Android client shell with explicit service configuration and typed API access

Stages:

1. `P1-S1` Define package structure, app navigation shell, and configuration storage seam.
   - Scope limit: <=200 lines changed
   - Dependency: none
2. `P1-S2` Add HTTP client, DTOs, repository seam, and `/api/projects` parsing tests using captured fixtures from the live test server.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S1`
3. `P1-S3` Implement a basic project list screen backed by the repository and test doubles.
   - Scope limit: <=200 lines changed
   - Dependency: `P1-S2`

Acceptance criteria:

- app can store and load a MOTTY base URL
- app can fetch and render project list data from the configured server
- DTO mapping and repository behavior have >=80% unit test coverage for touched code
- no USB or WebSocket logic is required yet

### Phase 2. USB Serial Monitor Runtime

Dependency: Phase 1

Goal:

- prove that Android can enumerate, authorize, open, and monitor a supported USB serial device under a controlled abstraction

Stages:

1. `P2-S1` Introduce USB device discovery, permission request flow, and a serial-port interface with fakes for tests.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 1
2. `P2-S2` Implement monitor session state machine and log stream presentation.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S1`
3. `P2-S3` Add instrumentation coverage for permission/UI flows and document supported hardware assumptions.
   - Scope limit: <=200 lines changed
   - Dependency: `P2-S2`

Acceptance criteria:

- at least one supported USB serial chipset/device pair can be detected and opened on a real Android device
- monitor logs appear in the app and recover cleanly from disconnect
- state machine logic has >=80% unit test coverage for touched code
- device-validation notes are recorded

### Phase 3. Tunnel Bridge

Dependency: Phase 2

Goal:

- bridge MOTTY `/tunnel` traffic to the local serial session without conflicting port ownership

Stages:

1. `P3-S1` Add WebSocket client seam and contract tests around `/tunnel` session events.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 2
2. `P3-S2` Implement a single-owner session runtime for monitor versus tunnel modes.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S1`
3. `P3-S3` Add UI controls, reconnect handling, and failure reporting.
   - Scope limit: <=200 lines changed
   - Dependency: `P3-S2`

Acceptance criteria:

- tunnel mode can connect to the configured server and exchange bytes with the selected serial device
- monitor/tunnel ownership transitions are deterministic and test-covered
- reconnect and disconnect behavior is documented and manually validated

### Phase 4. BL61X Local Flashing

Dependency: Phase 3

Goal:

- add BL61X-focused flashing using downloaded firmware artifacts and explicit runtime ownership

Stages:

1. `P4-S1` Implement artifact download/cache pipeline for firmware files and flash parameter assets.
   - Scope limit: <=200 lines changed
   - Dependency: Phase 3
2. `P4-S2` Implement BL61X flashing orchestration behind a dedicated interface and fake-driven tests.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S1`
3. `P4-S3` Add flashing UI, progress reporting, cancel flow, and real-device validation notes.
   - Scope limit: <=200 lines changed
   - Dependency: `P4-S2`

Acceptance criteria:

- app can select a project artifact set from the MOTTY server and download required files
- flashing flow reports progress, failure, and completion states coherently
- flash orchestration logic has >=80% unit test coverage for touched code
- real-device BL61X validation has documented evidence

---

## Cross-Phase Rules

- Each stage must remain reviewable and independently mergeable.
- Each phase must stay within roughly 500 lines of production-code change, excluding generated files and test fixtures when practical.
- Contract assumptions discovered from the live server must be captured as fixtures or notes before dependent stages continue.
- UI work must not bypass repository/runtime seams by calling transport code directly from composables.
- Serial-port ownership must have exactly one runtime authority.

---

## Test Strategy

TDD expectation:

- write or update failing tests before implementing DTO mapping, repositories, state machines, and flashing orchestration logic
- use fakes for transport layers where Android framework dependencies would otherwise block unit tests

Coverage target:

- >=80% coverage for touched domain, repository, and session-runtime code in each phase
- instrumentation coverage where Android permission or lifecycle behavior is central

Validation commands:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest
```

Manual validation expectations:

- verify a real device appears in `adb devices -l`
- validate USB permission flow and cable/device behavior on hardware
- retain logs, screenshots, or notes under `docs/` or `.codex-artifacts/`

---

## Review Notes

Proposal/plan alignment checks completed:

- the plan starts with contract codification because the repository does not contain the MOTTY backend source
- USB, tunnel, and flash are sequenced to respect serial-port ownership complexity
- the verified test server at `http://transformer.jx.lrfz.com:8765/` is treated as the initial integration target
- BL61X flashing remains in scope, but only after the transport layers are proven

Open constraint:

- this workspace is not currently inside a Git repository, so the plan can be created and reviewed here, but the final document-only commit must be done from the actual Git checkout or after `.git` metadata is restored
