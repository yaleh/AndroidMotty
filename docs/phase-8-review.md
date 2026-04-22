# Phase 8 Review

Date: 2026-04-21  
Plan: `docs/plans/008-service-endpoint-default-and-history.md`  
Proposal: `docs/proposals/proposal-service-endpoint-default-and-history.md`

## Validation

- `.\gradlew.bat --no-daemon :app:testDebugUnitTest` passed after the default-endpoint and MRU-history changes.
- `.\gradlew.bat --no-daemon :app:assembleDebugAndroidTest` passed.
- Real-device validation was rerun on Android device `PFGM00` over wireless ADB endpoint `10.64.240.120:33099`.
- Emulator validation was rerun on AVD `Medium_Phone_API_36.0` because wireless ADB later dropped during Phase 4 follow-up checks.
- The app and test packages were uninstalled and reinstalled successfully:
  - `com.example.androidmotty`
  - `com.example.androidmotty.test`
- `ServiceConfigRouteTest` passed on-device:
  - `tappingRecentEndpointPopulatesFieldButDoesNotSaveImplicitly`
  - `serviceConfigRouteShowsDefaultHintAndRecentEndpoints`
  - `saveButtonEnablesWhenRecentEndpointPopulatesField`
- Debug-route device evidence was captured for the settings/config surface:
  - UI hierarchy dump: [service-config-route.xml](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/service-config-route.xml)
  - screenshot: [service-config-route.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/service-config-route.png)
- Emulator debug-entrypoint validation passed:
  - `DebugEntryPointsInstrumentedTest`
  - route retargeting from `tunnel` back to `monitor`
  - prototype monitor review launch
  - deep-link and broadcast receiver resolution
- Emulator startup evidence was captured for default cold-launch diagnostics:
  - UI hierarchy dump: [phase8-monitor-default.xml](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/phase8-monitor-default.xml)
  - screenshot: [phase8-monitor-default.png](C:/Users/calvi/AndroidStudioProjects/AndroidMotty/.codex-artifacts/archive/2026-04-22-plan-010/phase8-monitor-default.png)
- The captured settings route confirms:
  - current endpoint field renders `http://localhost`
  - fallback copy explicitly says `Default fallback: http://localhost`
  - reachability warning explicitly says device networking or port forwarding still matters
  - save action remains explicit rather than implicit on recent-endpoint tap
- Emulator `AndroidMottyDebug` logs confirmed:
  - cold launch with no debug override reports `currentRoute=monitor effectiveBaseUrl=http://localhost effectiveBaseUrlSource=default`
  - explicit `debug_route=tunnel` plus `debug_base_url=http://lab.local:8765` reports `currentRoute=tunnel effectiveBaseUrl=http://lab.local:8765 effectiveBaseUrlSource=debug_override`

## Runtime Notes

- Startup resolution now uses:
  - debug override
  - persisted endpoint
  - built-in default `http://localhost`
- The built-in default is not silently written into persisted storage during startup fallback.
- Existing `base_url` installs remain readable, and MRU history is derived safely when the new history key is absent.
- Recent-endpoint selection populates the field but does not save until the explicit `Save and continue` action is pressed.

## Device Constraints Observed

- The device ROM rejected `pm clear com.example.androidmotty` from shell with `android.permission.CLEAR_APP_USER_DATA`.
- Clean-state validation therefore used uninstall/reinstall rather than `pm clear`.
- Wireless ADB dropped later in the session, so the debug-entrypoint follow-up checks were completed on the local emulator instead of the phone.
- `http://localhost` remains a product default, not proof that the Android device can actually reach the intended MOTTY server host without local hosting, reverse port forwarding, or equivalent networking setup.

## Implemented

- `P1-S1` to `P1-S3` satisfied:
  - startup no longer blocks on missing persisted endpoint
  - invalid persisted endpoint data is treated as absent for resolution
  - diagnostics report `debug_override`, `persisted`, or `default` endpoint source
- `P2-S1` to `P2-S3` satisfied:
  - endpoint history persists as MRU string list
  - history is normalized, deduplicated, and capped
  - legacy `base_url` remains backward compatible
- `P3-S1` to `P3-S3` satisfied:
  - settings/config route renders current endpoint plus recent endpoints
  - recent endpoints are compact and reusable without retyping
  - copy explicitly distinguishes fallback default from runtime reachability
- `P4-S1` to `P4-S3` satisfied:
  - stale task-oriented startup docs were aligned to the later default-endpoint semantics
  - debug-entrypoint documentation was aligned to current routes and endpoint behavior
  - repository validation notes now document both the chosen default and the Android reachability caveat

## Architect Check

- The implementation keeps the product-default fallback separate from persisted user intent, which was the central architecture constraint of the proposal.
- Endpoint history remains a small MRU list and has not drifted into profile management or task-local endpoint scope.
- Debug override behavior remains temporary and higher precedence than persisted state, consistent with the semantic debug-entrypoint design.
- The settings surface remains an edit/recovery route rather than a mandatory onboarding gate, which is now consistent across code, tests, and updated planning documents.
- The `http://localhost` default is still a deliberate tradeoff: it improves first-run continuity while accepting that many Android deployments will need explicit networking setup before endpoint-dependent actions succeed.

## Gaps

- Jacoco or equivalent machine-reported coverage is still not configured, so the `>=80%` target remains validated by test breadth rather than by a committed coverage report.
