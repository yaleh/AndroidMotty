# Proposal: Android Native Client for MOTTY

**Status:** Reviewed Draft  
**Date:** 2026-04-17  
**Scope:** Android client, external MOTTY service contract reuse, USB serial / tunnel / flashing workflow  
**Repository Context:** This repository currently contains only a minimal Android Compose application scaffold, not the MOTTY server implementation. Relevant local files are `app/src/main/java/com/example/androidmotty/MainActivity.kt`, `app/build.gradle.kts`, and `docs/codex-android-development-workflow.md`.  
**External Dependency:** A MOTTY-compatible test server is available at `http://transformer.jx.lrfz.com:8765/`.

---

## Background

The current Android repository is an implementation workspace, not the source of truth for MOTTY server behavior:

- `app/src/main/java/com/example/androidmotty/MainActivity.kt` is still the default Compose "Hello Android" screen.
- `app/build.gradle.kts` contains only baseline AndroidX Compose dependencies. There is no networking, USB serial, persistence, or test infrastructure for the proposed feature set.
- `docs/codex-android-development-workflow.md` defines a shell-first Android development workflow, but there is no existing Android feature architecture in the repo yet.

The proposal therefore cannot assume local access to `server/server.py`, `frontend/`, or shared protocol modules. Those components may exist in another repository, but they do not exist in this workspace today.

What is observable today is the external service contract:

- `GET /` on `http://transformer.jx.lrfz.com:8765/` returns the existing browser tunnel UI.
- `GET /api/projects` returns project metadata including chip type, erase mode, default baud rate, and firmware artifacts.

This is enough to establish the key product gap:

- The MOTTY service boundary already exists and is testable from this repository.
- The Android client is currently missing entirely.
- Android USB access is expected to be handled natively through Android USB Host APIs rather than through an embedded browser surface.

Therefore the problem is not "how to redesign MOTTY", but "how to build a native Android client against an external, already-running MOTTY service contract without inventing a second backend protocol".

---

## Goals

This proposal aims to add a native Android client that:

1. Connects to an existing MOTTY server by configurable base URL.
2. Reuses the existing HTTP and WebSocket service boundary wherever possible.
3. Supports a staged path toward:
   - project discovery
   - firmware metadata retrieval and download
   - local USB serial connection on Android
   - `/tunnel` WebSocket bridging
   - local flashing orchestration
4. Keeps the remote server deployment model unchanged.
5. Produces a reliable Android-hosted workflow for the "remote dev host + Android phone + USB-OTG device" scenario.

Non-goals:

- Rewriting the MOTTY backend.
- Defining a brand-new Android-only backend protocol up front.
- Building an IDE, editor, or firmware build environment inside the Android app.
- Supporting iOS in the same delivery track.
- Solving multi-chip flashing parity in the first milestone.

---

## Design

## 1. System Boundary

The Android app should be treated as a second client of an external MOTTY service:

```text
Remote MOTTY Service
  - GET /
  - GET /api/projects
  - firmware download endpoints
  - flash parameter endpoints
  - WebSocket /tunnel

Android App
  - service configuration
  - project list and firmware metadata
  - artifact download/cache
  - USB serial access
  - WebSocket tunnel bridge
  - local monitor and flashing UX
```

The design constraint is explicit: the Android repository must codify the server contract it consumes, not assume local shared code exists.

## 2. Contract-First Client

The first Android milestone should introduce a typed client boundary around the externally observed MOTTY API:

- base URL configuration
- project list DTOs mapped from `/api/projects`
- artifact download client for firmware files and flash parameters
- WebSocket session client for `/tunnel`

If undocumented server behaviors are discovered, they should first be captured as contract notes and tests in this repository before broader feature work continues.

## 3. Native Android Responsibilities

The Android client should be split into the following layers:

- `service-config`: stores and validates the server base URL.
- `motty-api`: HTTP/WebSocket contract client plus DTO mapping.
- `usb-serial`: Android USB Host enumeration, permission flow, port lifecycle, and byte streams.
- `session-runtime`: coordinates monitor, tunnel, and flash ownership over the serial connection.
- `feature-ui`: Compose screens for configuration, project selection, logs, and action controls.

This avoids the main architectural failure mode currently implied by the empty scaffold: putting networking, USB handling, and state management directly into a single activity.

## 4. Delivery Scope

The delivery sequence should be intentionally narrow:

1. Service configuration and project discovery.
2. Android USB serial monitor loop on a supported device set.
3. `/tunnel` bridging between MOTTY WebSocket and local serial.
4. BL61X-oriented local flashing using downloaded artifacts.

This ordering is stricter than the current draft proposal. Flashing should not be treated as phase one, because the app currently has no proven USB abstraction, no API client, and no runtime ownership model.

## 5. Testing and Validation Model

Because this is Android runtime-heavy work, testing must be layered:

- unit tests for DTO mapping, state transitions, and orchestration logic
- instrumentation tests for permission and screen-level behavior where feasible
- manual device validation for USB-OTG access, serial stability, and flashing flows
- recorded evidence under `docs/` or `.codex-artifacts/`

The test server at `http://transformer.jx.lrfz.com:8765/` should be used as the default integration target until a local mock or fixture-backed test harness exists.

---

## Tradeoffs

## Option A: Native Android client against the existing MOTTY service

Pros:

- preserves the current server deployment shape
- keeps the Android work focused on the actual missing platform capability
- allows incremental delivery with a live test endpoint

Cons:

- requires this repository to define and maintain its own client-side contract models
- depends on an external server whose behavior is not versioned inside this repo
- requires real-device validation, not only unit tests

Conclusion: recommended.

## Option B: Define a new Android-specific backend protocol

Pros:

- could optimize payloads and flows for mobile-specific needs

Cons:

- duplicates server semantics
- creates long-term divergence from the existing browser client
- increases documentation and maintenance cost immediately

Conclusion: reject unless the existing contract is proven insufficient.

## Option C: Wrap the browser client in WebView

Pros:

- appears faster at first glance

Cons:

- does not remove the need for native USB handling
- creates a fragile native-bridge-plus-WebView architecture
- makes testing and lifecycle management harder

Conclusion: reject.

---

## Risks

## 1. Missing local source of truth for the server contract

This is the largest architectural issue in the current draft. The proposal previously referenced server and frontend paths that do not exist in this repository.

Mitigation:

- treat the external test server as the initial integration contract
- capture observed API shapes as typed models and tests in this repo
- add contract fixtures before broadening feature work

## 2. USB serial compatibility variance across Android devices

Compatibility may differ by Android version, OEM ROM, USB-UART chipset, and OTG power conditions.

Mitigation:

- define an explicit supported-device matrix
- validate on a small fixed hardware set before generalizing
- keep USB support isolated behind a dedicated abstraction

## 3. Feature coupling between monitor, tunnel, and flash

A naive implementation can easily create ownership conflicts over the serial port.

Mitigation:

- define a single session runtime responsible for port ownership
- deliver monitor before tunnel, and tunnel before flash
- test state transitions independently from UI

## 4. External endpoint drift

The test server is useful, but it can change independently of this repo.

Mitigation:

- add DTO parsing tests and stored fixtures
- log exact assumptions about endpoint shapes
- keep integration tests optional and fixture tests mandatory

---

## Architect Review Result

The original draft direction was broadly correct, but it had one major flaw: it cited code and documents that are not present in this repository, which made the proposal look more grounded than it actually was.

After review, the proposal is accepted with these constraints:

1. The Android app must be designed as a client of an external MOTTY service contract, not as a direct extension of locally available shared modules.
2. The first implementation phase must codify the contract and configuration boundary before USB, tunnel, or flash work.
3. The initial end-to-end target should use the verified test server at `http://transformer.jx.lrfz.com:8765/`.
4. BL61X-focused flashing is acceptable as the first chip-specific scope, but only after the transport and ownership layers are proven.

---

## Conclusion

This repository should proceed with a native Android client for MOTTY, but the implementation plan must start from the repository's real baseline: an empty Android shell plus an external live server contract.

The winning path is:

1. codify the external MOTTY contract locally
2. establish service configuration and project discovery
3. prove native Android USB serial handling
4. add tunnel coordination
5. add BL61X-focused local flashing

That sequence keeps the architecture honest, reduces coupling, and fits the actual state of the codebase.
