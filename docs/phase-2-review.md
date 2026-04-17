# Phase 2 Review

Date: 2026-04-17
Plan: `docs/plans/001-android-client.md`
Proposal: `docs/proposals/proposal-android-client.md`

## Validation

- `.\gradlew.bat --no-daemon :app:testDebugUnitTest` passed.
- `.\gradlew.bat --no-daemon :app:connectedDebugAndroidTest` passed for the automated monitor-screen instrumentation suite after the USB permission/open case was marked manual-only on this MIUI device.
- Real-device `adb shell dumpsys usb` validation showed:
  - `host_connected=true`
  - `current_mode=dfp`
  - `data_role=host`
  - attached serial adapter `vendor_id=6790`, `product_id=29987`, `product_name=USB Serial`
- The device consistently showed a system USB permission dialog for MOTTY when the runtime requested access. That dialog is visible to the operator but cannot be deterministically accepted from instrumentation on this ROM because injected input is blocked.
- The automated `AndroidUsbSerialManagerInstrumentedTest` is therefore retained as a manual-validation script and excluded from default automation with `@Ignore`.

## Implemented

- `P2-S1` implemented:
  - added Android USB discovery through `UsbManager` plus `usb-serial-for-android`
  - added permission request flow behind `UsbSerialManager`
  - added serial-port opening through `usb-serial-for-android`
- `P2-S2` implemented:
  - monitor runtime now tracks active connection and clean disconnect
  - empty reads no longer terminate the monitor loop
  - monitor UI was added with device discovery, connect, disconnect, error, and log presentation
- `P2-S3` implemented with one manual gate:
  - added Compose instrumentation coverage for empty/error monitor UI states
  - documented supported hardware assumptions and ROM-specific permission behavior
  - preserved a real-device USB permission/open test as a manual script for operator-confirmed runs

## Supported Hardware Assumptions

- Current implementation assumes a chipset supported by `usb-serial-for-android`, with the initial validation target biased toward CH34x, CP210x, FTDI, CDC ACM, or Prolific-class adapters.
- The current attached device identifies as `VID:PID 6790:29987`, which is compatible with the chosen USB serial stack.
- The Android device must switch into USB host mode through OTG before enumeration can succeed.

## Architect Check

- Repository/runtime seams remain intact: composables do not call Android USB APIs directly.
- Serial-port ownership remains centralized in `MonitorSessionRuntime`, so later tunnel/flashing work still has a single authority to extend rather than competing runtimes to untangle.
- Phase 2 now satisfies the proposal/plan intent for monitor runtime structure, UI seam placement, and supported-hardware documentation.
- The remaining limitation is not architectural but operational: MIUI blocks automated acceptance of the USB permission dialog, so final permission confirmation is an explicit manual validation step.

## Gaps

- The USB permission/open flow cannot currently be made fully unattended on this phone/ROM without privileged input injection, so that part of Phase 2 remains operator-confirmed rather than fully automated.
- Tunnel ownership and flash ownership are still unimplemented and remain Phase 3 / Phase 4 work.
