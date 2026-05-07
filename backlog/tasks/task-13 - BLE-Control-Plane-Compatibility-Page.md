---
id: TASK-13
title: BLE Control Plane Compatibility Page
status: To Do
assignee: []
created_date: '2026-05-07 16:25'
labels:
  - ble
  - ui
dependencies: []
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
## Background

AndroidMotty currently provides three task destinations (`AppDestination.Monitor`, `AppDestination.Tunnel`, `AppDestination.Flash`) that all operate through USB serial connections managed by `MonitorSessionRuntime`. The app communicates with embedded boards (ESP32, BL616, etc.) via the `motty` service, which maps remote serial ports to local PTY paths.

The companion project **interpose** (`/home/yale/work/interpose`) is developing a multi-board self-bootstrap BLE control plane validation topology (see `docs/proposals/proposal-self-bootstrap-multi-board-ble-control-plane-validation.md`). That proposal defines four roles in the validation architecture:

1. **Supervisor** — Host-side orchestration and assertion
2. **DUT** — Embedded board running the BLE control plane firmware under test, accessed via serial/motty
3. **BLE peer fixture** — A second ESP board acting as central or peripheral for board-to-board RF validation
4. **Phone compatibility node** — An optional final acceptance layer validating real Android BLE stack behavior against the DUT's GATT service

AndroidMotty is the natural fit for the **Phone compatibility node** role. However, there is currently no UI surface in the app for initiating BLE connections, performing GATT service discovery, executing characteristic reads/writes, or subscribing to notifications. Without this capability, the final compatibility acceptance gate cannot be automated or reported in a structured way — it requires entirely manual steps using external tools (e.g., nRF Connect).

The interpose proposal is explicit that the phone node should remain optional and not block daily regression. But when a compatibility check is required, the result must be readable, reproducible, and clearly linked to the DUT's GATT service UUID. AndroidMotty is already on the device; it is the right host for this role.

## Goals

**In scope:**

- Add a fifth navigation destination `AppDestination.Ble` and include it in `taskDestinations` alongside Monitor, Tunnel, and Flash
- Implement a `BleTaskPage` Composable with a three-panel layout:
  1. **Scan panel** — filter by interpose service UUID, display device name + RSSI + connection state, actions: Scan / Stop / Connect
  2. **GATT services panel** (visible after connection) — enumerate services and characteristics, support Read / Write / Subscribe notify per characteristic, display results using the existing `StatusLine`-style presentation
  3. **Action row** — Disconnect / Re-scan
- Introduce a `BleSessionRuntime` class — a standalone class parallel to `MonitorSessionRuntime`, holding its own `CoroutineScope(SupervisorJob() + Dispatchers.IO)` and exposing a `StateFlow<BleSessionState>` — to manage BLE scan and GATT lifecycle. The composable layer uses `collectAsState()` on this flow, consistent with how `AppShell` consumes `MonitorSessionRuntime.stateFlow`. All BLE operations execute on this runtime's coroutine scope; the composable does not own coroutine state directly.
- Apply `TaskNavigationLock` to the BLE destination: when a BLE connection is active, navigation to Tunnel and Flash is disabled with a message consistent with the existing locking convention in `TaskNavigationLock.kt`
- Declare Android BLE permissions in `AndroidManifest.xml`:
  - `BLUETOOTH_SCAN` + `BLUETOOTH_CONNECT` (Android 12+, API 31+)
  - `ACCESS_FINE_LOCATION` (Android 11 and below, API <= 30) — required by BLE scan on those versions
- Expose a known constant (or config-backed value) for the interpose DUT service UUID, sourced from or parallel to `ServiceConfig.kt`
- Require real-device validation as the acceptance gate — emulator BLE is not sufficient

**Non-goals:**

- Replacing or wrapping the USB/serial stack; the BLE page is fully independent of `MonitorSessionRuntime`
- Introducing a third-party BLE library; use Android's native `BluetoothGatt` API directly
- Implementing BLE on the DUT or peer fixture firmware (those belong to the interpose and firmware repos)
- Building a general-purpose BLE scanner or GATT browser beyond what is needed for interpose compatibility checking
- iOS support
- CI-only BLE testing (RF path requires physical hardware)

## Design

### Navigation integration

`AppDestination.kt` currently defines a sealed class with four destinations and a `taskDestinations` companion list:

```kotlin
val taskDestinations = listOf(Monitor, Tunnel, Flash)
```

A new `data object Ble : AppDestination("ble")` is added. `taskDestinations` becomes `listOf(Monitor, Tunnel, Flash, Ble)`. The bottom navigation bar in `TaskDestinationScaffold` (in `AppShell.kt`) maps each task destination to an icon and label — `Ble` gets `Icons.Filled.Bluetooth` and label "BLE".

Note: `TaskDestinationScaffold` currently hardcodes exactly four nav items (Monitor, Tunnel, Flash, Settings) inside a `Row` with `Modifier.weight(1f)` per item. Adding a fifth destination brings the total to five items including Settings. Verify that the pill layout remains readable at the narrowest supported viewport (390 dp as defined in `TaskShellSpec.reviewViewport`); if label truncation occurs, consider shortening labels or adjusting `padding`.

### Page layout (three-panel structure)

`BleTaskPage` is a new top-level Composable added to `TaskPages.kt` (or a dedicated `BleTaskPage.kt`). Its internal structure mirrors the card-based layout already used by `TunnelTaskPage` and `FlashTaskPage`:

**Panel 1 — Scan**

- A surface card following the `CompactDevicePanel` visual pattern (rounded corners, `surfaceContainerHigh` background)
- Filter input or toggle for interpose service UUID (pre-filled from `BleConfig.INTERPOSE_SERVICE_UUID`)
- A scrollable list of discovered `BleScanResult` items: device name (or address if anonymous), RSSI bar or numeric value, connection state badge
- Scan / Stop button; Connect button activates for the selected entry

**Panel 2 — GATT Services** (shown only when `bleSessionState.connectionState == BleConnectionState.Connected`)

- Expands as a surface card titled "GATT Services"
- Lists services by UUID; each service expands to show characteristics
- Per-characteristic row: UUID, properties (Read / Write / Notify flags), and an action button for each supported operation
- Results rendered as `StatusLine`-style text lines (label + value, consistent with how monitor logs and tunnel diagnostics are displayed)
- Notification subscriptions stream updates into the result area

**Panel 3 — Actions**

- "Disconnect" button (destructive styling, same convention as `TaskPrimaryButton` with `destructive = true`)
- "Re-scan" button clears connection state and restarts scan

### BLE session runtime and state

A new `BleSessionRuntime` class is introduced, modeled directly on `MonitorSessionRuntime`:

```kotlin
class BleSessionRuntime(
    private val context: Context,
    private val runtimeScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val mutableState = MutableStateFlow(BleSessionState())
    val stateFlow: StateFlow<BleSessionState> = mutableState.asStateFlow()

    fun startScan(serviceUuid: UUID) { ... }
    fun stopScan() { ... }
    suspend fun connect(deviceAddress: String) { ... }
    fun disconnect() { ... }
    suspend fun readCharacteristic(serviceUuid: UUID, charUuid: UUID) { ... }
    suspend fun writeCharacteristic(serviceUuid: UUID, charUuid: UUID, value: ByteArray) { ... }
    fun subscribeNotifications(serviceUuid: UUID, charUuid: UUID) { ... }
}
```

The state class:

```kotlin
data class BleSessionState(
    val scanState: BleScanState = BleScanState.Idle,  // Idle | Scanning | Stopped
    val discoveredDevices: List<BleScanResult> = emptyList(),
    val connectionState: BleConnectionState = BleConnectionState.Idle,  // Idle | Connecting | Connected | Disconnected | Error
    val connectedDeviceAddress: String? = null,
    val discoveredServices: List<BleGattServiceSummary> = emptyList(),
    val characteristicResults: Map<String, String> = emptyMap(),  // uuid -> display value
    val errorMessage: String? = null
)
```

`BleSessionRuntime` is instantiated in `AppShell` composable via `remember`, parallel to how `MonitorSessionRuntime` is instantiated there. The composable collects its `stateFlow` via `collectAsState()`.

#### BluetoothGatt callback bridge

All `BluetoothGattCallback` overrides (`onConnectionStateChange`, `onServicesDiscovered`, `onCharacteristicRead`, `onCharacteristicChanged`, etc.) run on the Android Binder thread pool. They must not perform `state.copy(...)` read-modify-write sequences outside a coroutine context. The established pattern is:

```kotlin
// Inside BleSessionRuntime
private val gattEventChannel = Channel<GattEvent>(Channel.BUFFERED)

// In the BluetoothGattCallback
override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
    gattEventChannel.trySend(GattEvent.ConnectionStateChange(status, newState))
}

// In a coroutine launched on runtimeScope at connection time
private fun launchEventLoop() {
    runtimeScope.launch {
        for (event in gattEventChannel) {
            processGattEvent(event)  // updates mutableState safely on runtimeScope
        }
    }
}
```

This is the canonical Android approach for bridging async callbacks into coroutines, consistent with how the USB serial layer uses coroutines for I/O. Using `callbackFlow` is an equally valid alternative. The key constraint is that state updates must be sequenced through `runtimeScope`, not dispatched directly from the Binder thread.

#### ViewModel vs. plain class

`MonitorSessionRuntime` is a plain class (not a ViewModel) instantiated inside the `AppShell` composable with `remember`. `BleSessionRuntime` should follow the same pattern for consistency. A ViewModel would survive configuration changes more cleanly (the current `MonitorSessionRuntime` does not survive rotation either — this is an existing architectural limitation). If rotation-survival is desired for BLE, it should be addressed as a separate task for the entire session runtime layer, not introduced piecemeal for BLE only.

### TaskNavigationLock extension

`TaskNavigationLock.kt` currently maps `SessionOwner` (an enum covering `None`, `Monitor`, `Tunnel`, `Flash` — all serial session owners) to enabled/disabled states for each nav destination. The existing `taskNavigationItemState` signature is:

```kotlin
fun taskNavigationItemState(
    destination: AppDestination,
    currentRoute: String?,
    sessionOwner: SessionOwner
): TaskNavigationItemState
```

The BLE lock is a separate concern from `SessionOwner` (which is serial-only). Two integration options:

**Option A (preferred):** Add `bleLocked: Boolean = false` to `taskNavigationItemState`. When `bleLocked == true`, disable Tunnel and Flash nav items with message `"BLE owns the wireless session. Disconnect before switching tasks."` Monitor and Config remain unrestricted. This keeps `SessionOwner` and `UsbSerialModels.kt` unmodified.

**Option B:** Extend `SessionOwner` with a `Ble` entry. This is more disruptive — it requires updating every `when(sessionOwner)` exhaustive branch in the codebase (at minimum `TaskNavigationLock.kt`, `AppShell.kt`, and `UsbSerialModels.kt`). Not recommended unless BLE is elevated to a first-class serial-equivalent session in the future.

Additionally: `AppDestination.Ble` itself must not be disabled by an active `SessionOwner.Flash` or `SessionOwner.Tunnel` lock — BLE does not touch the serial stack, so a flash or tunnel session should not prevent the user from navigating to the BLE page. The `taskNavigationLockedMessageForRoute` function must be updated to exclude `AppDestination.Ble.route` from serial-session locking.

### GATT implementation

All BLE operations use `android.bluetooth.BluetoothGatt` and related classes directly:

- `BluetoothManager` obtained via `context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager`, then `bluetoothManager.adapter` — **do not use** the deprecated `BluetoothAdapter.getDefaultAdapter()` (deprecated since API 31)
- `BluetoothLeScanner.startScan()` with a `ScanFilter` on the interpose service UUID and a `ScanSettings` object (at minimum `SCAN_MODE_LOW_LATENCY` for active scanning)
- `BluetoothDevice.connectGatt(context, autoConnect = false, callback, BluetoothDevice.TRANSPORT_LE)` — the `TRANSPORT_LE` parameter is required on dual-mode devices to prevent accidentally connecting via BR/EDR, which can cause silent GATT discovery failures
- `BluetoothGatt.discoverServices()` called inside the `onConnectionStateChange(GATT_SUCCESS, STATE_CONNECTED)` branch
- `BluetoothGatt.readCharacteristic()`, `setCharacteristicNotification()` + descriptor write for `CLIENT_CHARACTERISTIC_CONFIGURATION_DESCRIPTOR_UUID` for notification subscription
- On API 33+, use `gatt.writeCharacteristic(characteristic, value, writeType)` (new overload); on API < 33, use `characteristic.value = value; gatt.writeCharacteristic(characteristic)` (deprecated but necessary for older SDKs). Branch on `Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU`.
- All GATT callbacks are marshalled back to `runtimeScope` via `Channel` or `callbackFlow` as described above

No third-party BLE library (RxBLE, Nordic BLE Library, etc.) is introduced. This keeps the dependency surface minimal and consistent with the existing approach of using Android SDK APIs directly (as seen in `MonitorSessionRuntime.kt` using `android.hardware.usb.*` directly).

### Service UUID constant

The interpose DUT service UUID is defined as a constant in a new file (e.g., `BleConfig.kt`) or alongside `ServiceConfig.kt`:

```kotlin
object BleConfig {
    val INTERPOSE_SERVICE_UUID: UUID = UUID.fromString("...")
}
```

The actual UUID value is sourced from the interpose firmware definition. If the UUID is not yet stable, the scan panel provides a text field to override it — consistent with how `ServiceConfig` allows the base URL to be changed at runtime. The scan panel pre-fills the field with `BleConfig.INTERPOSE_SERVICE_UUID.toString()`; the user can clear and enter an alternate UUID for pre-production firmware.

### Permissions

The current `AndroidManifest.xml` declares only `INTERNET` and `android.hardware.usb.host`. BLE requires additional entries. In `AndroidManifest.xml`:

```xml
<!-- Android 12+ (API 31+) -->
<uses-permission android:name="android.permission.BLUETOOTH_SCAN"
    android:usesPermissionFlags="neverForLocation"
    android:minSdkVersion="31" />
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT"
    android:minSdkVersion="31" />

<!-- Android 11 and below (API <= 30): BLE scan requires location -->
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"
    android:maxSdkVersion="30" />

<!-- Optional: declare BLE hardware requirement (set required=false to allow non-BLE devices to install) -->
<uses-feature android:name="android.hardware.bluetooth_le" android:required="false" />
```

The `android:usesPermissionFlags="neverForLocation"` attribute on `BLUETOOTH_SCAN` is critical: it signals to the OS that scan results will not be used to derive location, which suppresses the location-permission prompt on Android 12+. This is correct for the interpose use case (scanning for a specific service UUID, not building a location map).

Runtime permission handling must branch on `Build.VERSION.SDK_INT`:

```kotlin
val requiredPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
} else {
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
}
```

This logic is encapsulated in a single `BluetoothPermissionHelper` function used by the scan panel, requested via `rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions())`. If permission is denied, the scan panel shows a `StatusLine`-style error and a "Grant permissions" retry button.

### Development in a separate worktree

Per the design consensus, implementation is done in an isolated Git worktree (`git worktree add`) to avoid disrupting the main branch during development.

## Tradeoffs

**Native BluetoothGatt API vs. a BLE library**

The native API is verbose and callback-heavy. Wrapping it in a `Channel`-based event loop (or `callbackFlow`) is necessary to make it usable from coroutines. However, introducing a library like Nordic's BLE Library would add a significant dependency and an abstraction layer that the interpose use case does not need — the GATT profile is fixed and small. The added code is localized to `BleSessionRuntime` and is worth the dependency savings.

**BLE session as a separate runtime vs. unified with MonitorSessionRuntime**

Keeping BLE fully separate from `MonitorSessionRuntime` avoids adding BLE lifecycle complexity to a class already managing USB serial, tunnel, and flash flows. The cost is a second state holder and a slightly more complex `TaskNavigationLock` that must check two independent session sources. This is the right tradeoff: BLE and serial are genuinely independent transport planes, and the interpose proposal explicitly calls them out as separate communication boundaries.

**Phone compatibility node as optional vs. required**

The interpose proposal designates the phone node as optional and not part of daily regression. This page is built to be self-contained — it does not require `motty` connectivity, does not require a project to be selected in Flash, and does not affect Monitor or Tunnel state. This isolation means the feature can be merged without risk to existing flows.

**UUID as a constant vs. discoverable from config**

Hardcoding the interpose service UUID as a constant is simpler and sufficient for the initial compatibility gate. A text field override makes it possible to test with pre-production firmware that uses a different UUID. Full config-file-driven UUID management is out of scope for this task.

## Risks

**Android BLE API reliability**

Android's BLE stack has well-documented quirks: connection reliability varies by manufacturer, GATT discovery can fail silently on some devices, and notification subscriptions require explicit descriptor writes that must be sequenced carefully after `discoverServices()`. The GATT callback implementation must handle `onConnectionStateChange` with `GATT_FAILURE` as well as `STATE_DISCONNECTED`, and the UI must clearly surface these error states rather than silently stalling.

Mitigation: expose all GATT callback events as observable state with explicit error messages in the GATT services panel.

**Permission model divergence between Android versions**

`BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT` were introduced in API 31. On API 30 and below, `ACCESS_FINE_LOCATION` is required for BLE scan. Handling this at the manifest level (`minSdkVersion` / `maxSdkVersion` attributes) is straightforward, but runtime permission code must branch on `Build.VERSION.SDK_INT` to request the correct permission set.

Mitigation: encapsulate permission resolution in a single `BluetoothPermissionHelper` function used by the scan panel.

**Navigation lock interaction with BLE connection drop**

If a BLE connection is unexpectedly dropped while navigation is locked, the lock must be released automatically so the user is not stranded on the BLE page. The `BleSessionState.connectionState` must transition to `Disconnected` or `Error` on `onConnectionStateChange(GATT_FAILURE / STATE_DISCONNECTED)`, and the navigation lock must be derived from `connectionState == Connected` only — not from any persistent flag.

Mitigation: derive the BLE navigation lock purely from the live connection state, not from a separate boolean.

**Real-device validation requirement**

BLE cannot be tested on an emulator. Acceptance requires a physical Android device, the DUT running interpose BLE control plane firmware, and a confirmed GATT connection + characteristic read. This extends the acceptance timeline compared to purely UI-testable features. The MIUI instrumentation workaround documented in project memory (`feedback_miui_instrumentation.md`) — launching `MainActivity` via shell before `ActivityScenario.launch()` — applies to BLE UI tests as well.

Mitigation: document the test device setup steps in the task and treat real-device validation as a mandatory acceptance criterion before the task is moved to Done.

---

## 架构师审查意见

审查日期：2026-05-07

### 问题 1：BluetoothGatt 回调线程安全 — 原方案描述不足（严重）

**问题：** 原方案仅说"All GATT callbacks are marshalled back to the UI coroutine scope via `Channel` or `callbackFlow`"，没有给出具体模式，也没有说明为什么不能直接写 `mutableState.value`。

**审查结论：** `BluetoothGattCallback` 的所有 override 均运行在 Android Binder 线程池，不属于任何协程上下文。若在回调里做 `state.copy(...)` 读-改-写序列，并从多个回调并发写入，存在竞态风险。正确做法是通过 `Channel.trySend()` 将 GattEvent 推入事件队列，在 `runtimeScope` 内顺序处理。原方案在 Design 章节没有明确这一约束，现已在更新后的 Design 章节补充完整的 `gattEventChannel` 模式。

### 问题 2：`BluetoothAdapter.getDefaultAdapter()` 已弃用 — API 使用错误（严重）

**问题：** 原方案写"`BluetoothAdapter.getDefaultAdapter()` / `BluetoothManager` for adapter access"，将已弃用 API 与正确 API 并列，容易误导实现者。

**审查结论：** `BluetoothAdapter.getDefaultAdapter()` 自 API 31 起已弃用，正确做法是通过 `context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager`，再调用 `bluetoothManager.adapter`。已在更新后的 GATT 实现章节修正，并明确标注不应使用旧 API。

### 问题 3：`connectGatt()` 缺少 `TRANSPORT_LE` 参数 — 双模设备行为不确定（严重）

**问题：** 原方案只写了 `BluetoothDevice.connectGatt()`，未指定 `transport` 参数。

**审查结论：** 在双模（BLE + BR/EDR）设备上，不指定 `transport` 时系统使用 `TRANSPORT_AUTO`，可能导致意外以 BR/EDR 连接，产生"BLE 设备连接成功但 GATT 发现失败"的诡异症状。必须显式传入 `BluetoothDevice.TRANSPORT_LE`。已在更新后的 GATT 实现章节补充。

### 问题 4：API 33 writeCharacteristic 新签名 — 版本分叉未提及（中等）

**问题：** 原方案未提及 `BluetoothGatt.writeCharacteristic()` 在 API 33 引入了新签名。

**审查结论：** API 33 新签名为 `writeCharacteristic(BluetoothGattCharacteristic, ByteArray, Int)`，废弃了通过 `characteristic.value = ...` 再调用 `gatt.writeCharacteristic(characteristic)` 的旧模式。实现必须以 `Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU` 做分叉。已在更新后的 GATT 实现章节补充。

### 问题 5：底部导航栏五项布局容量 — 方案未评估（中等）

**问题：** 原方案直接说"add Ble to taskDestinations"，没有评估底部导航栏从 4 项变为 5 项（含 Settings）对 390 dp 视口的影响。

**审查结论：** `TaskDestinationScaffold` 中每个导航项用 `Modifier.weight(1f)`，当前 4 项（Monitor、Tunnel、Flash、Settings）每项约 97.5 dp。增加到 5 项后变为 78 dp，对于含图标+文字标签的 pill 来说较为紧凑，需要在实际设备或 Compose Preview 上验证标签是否被截断。已在 Navigation integration 章节添加此注意事项。

### 问题 6：TaskNavigationLock 扩展方案 — 原方案缺少具体 API 选择及对称性说明（中等）

**问题：** 原方案只说"`taskNavigationItemState` is extended to accept an optional BLE lock state"，没有给出选项比较，也没有说清楚 `AppDestination.Ble` 在 Flash/Tunnel session 期间是否可导航。

**审查结论：** 正确做法是在 `taskNavigationItemState` 加 `bleLocked: Boolean = false` 参数（Option A），保持 `SessionOwner` 枚举和 `UsbSerialModels.kt` 不变。同时，`AppDestination.Ble` 本身不应受 `SessionOwner.Flash` 或 `SessionOwner.Tunnel` 锁定——BLE 不接触串口栈，所以串口 session 不应阻止用户导航到 BLE 页面。已在更新后的 TaskNavigationLock 章节补充 Option A/B 对比及这一澄清。

### 问题 7：BleSessionRuntime 生命周期决策 — 原方案歧义（轻微）

**问题：** 原方案说"inside `BleSessionRuntime` or inline in composable"，留下了"or inline"的歧义，没有说明是否推荐 ViewModel。

**审查结论：** `BleSessionRuntime` 应遵循与 `MonitorSessionRuntime` 相同的模式（平坦类，在 `AppShell` 中以 `remember` 持有），不应单独引入 ViewModel。在不修复 `MonitorSessionRuntime` 的前提下为 BLE 单独引入 ViewModel 会造成风格不一致，且增加不必要的复杂性。已在更新后的设计章节明确此决策。

### 综合结论

方案整体方向正确，BLE 独立于串口栈的设计决策合理。问题 1、2、3（回调线程安全、API 弃用、`TRANSPORT_LE` 缺失）属于实现风险高的技术细节，在本次 description 更新中全部修正。其余问题为中低优先级补充说明，亦已纳入。方案现已可进入实现阶段。
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Phase 1 完成：AndroidManifest.xml 声明 BLE 权限（BLUETOOTH_SCAN/CONNECT + ACCESS_FINE_LOCATION）；BleConfig、BleSessionState 数据类、GattEvent sealed class、BleSessionRuntime 骨架编译通过；初始 stateFlow 状态单元测试通过
- [ ] #2 Phase 2 完成：startScan/stopScan 逻辑通过 JVM 单元测试（注入 FakeBluetoothScanner，覆盖扫描状态流转、设备去重）；BleScanPanel Composable 渲染正确（权限提示、设备列表、Scan/Stop/Connect 按钮）；UI 测试通过
- [ ] #3 Phase 3 完成：connect/disconnect GATT 连接流程通过 JVM 单元测试（注入 FakeGattController，覆盖 Connecting→Connected→Disconnected 状态机）；GattCallback 回调桥仅通过 Channel.trySend 路径（代码审查确认）；GattServicesPanel Composable UI 测试通过
- [ ] #4 Phase 4 完成：readCharacteristic/writeCharacteristic/subscribeNotifications 通过单元测试；API 33 writeCharacteristic 分叉覆盖；Write hex 输入校验 UI 测试通过；Subscribe 后 notificationResults 更新验证通过
- [ ] #5 Phase 5 完成：AppDestination.Ble 注册到导航图；底部导航 5 项在 390dp 视口无截断；TaskNavigationLock bleLocked 参数扩展通过单元测试；集成测试（导航到 BLE 页面、BLE 锁互斥）通过；真机验证（连接真实 Android 设备 + interpose ESP DUT、扫描发现 DUT、GATT 服务发现、特征 Read/Write/Notify 交互）全部步骤完成并有截图证据附于 task comment
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
# Implementation Plan — BLE Control Plane Compatibility Page

## Worktree 开发说明

每个 Phase 应在独立的 git worktree 中开发，避免干扰 master 分支。**每个 Phase 的 worktree 必须基于前一 Phase 合并到 master 后再创建**，不可预先批量创建：

```bash
# Phase 1：从当前 master 创建
git worktree add ../AndroidMotty-ble-phase1 -b feat/ble-phase1

# Phase 2：等 feat/ble-phase1 合并到 master 后再创建
git checkout master && git merge feat/ble-phase1 --ff-only
git worktree add ../AndroidMotty-ble-phase2 -b feat/ble-phase2

# Phase N 完成后：
git worktree remove ../AndroidMotty-ble-phaseN
```

线性历史要求：每个 Phase 的 feature branch 必须以前一 Phase 合并后的 master HEAD 为起点，禁止从未合并的 Phase N-1 branch 直接分叉（避免合并时产生 octopus merge）。

---

## 测试边界声明（所有 Phase 通用）

**项目当前无 Robolectric 依赖**（`build.gradle.kts` 仅有 `junit`、`kotlinx.coroutines.test`）。计划中所有 BLE 运行时测试的执行策略如下：

- **BleSessionRuntime 单元测试**：通过接口提取（`BluetoothScanner`、`GattController`）隔离 Android framework 类，注入手写 fake，在标准 JVM（`testImplementation`）下运行。**不引入 Robolectric**，因为 `ShadowBluetoothGatt` 在 Robolectric 中并不存在（只有 `ShadowBluetoothAdapter` 和 `ShadowBluetoothDevice`），无法覆盖 GATT 回调逻辑。
- **BleTaskPage Composable UI 测试**：在 androidTest（`ComposeTestRule`）中运行，注入 fake `BleSessionRuntime` 或直接驱动 `BleSessionState` StateFlow。
- **≥80% 覆盖率目标**：适用于 `BleSessionRuntime` 的业务逻辑层（状态机、事件分发），通过接口隔离后可达；不适用于直接调用 `BluetoothGatt.connectGatt()` 等 framework API 的 one-liner 适配代码，这部分由真机验证覆盖。

---

## 概述表格

| Phase | 内容摘要 | 依赖 | 预估生产代码行数 |
|-------|---------|------|---------|
| 1 | 权限声明 + BleConfig + BleSessionState 数据类 + GattEvent sealed class + BleSessionRuntime 骨架（含接口提取） | 无 | ~210 |
| 2 | BLE 扫描逻辑（BluetoothScanner 接口实现）+ 扫描面板 UI | Phase 1 | ~310 |
| 3 | GATT 连接 + 服务发现（GattController 接口实现）+ 服务面板 UI | Phase 2 | ~310 |
| 4 | GATT Read / Write / Notify 交互 + 结果渲染 | Phase 3 | ~290 |
| 5 | AppShell 集成 + AppDestination.Ble + TaskNavigationLock 扩展 + 导航注册 + 真机验证 | Phase 4 | ~170 |

总计：约 1290 行生产代码；各 Phase 各 Stage ≤200 行生产代码。

---

## Phase 1：权限声明 + BleSessionRuntime 骨架

**目标：** 声明所有必要的 Android BLE 权限；建立 `BleSessionRuntime` 的类骨架，含 `GattEvent` sealed class、`Channel`-based 回调桥、`BleSessionState`，以及空实现的公共方法签名。此 Phase 不涉及任何 Composable 修改。

### Stage 1-A：AndroidManifest.xml 权限声明

**涉及文件：**
- `app/src/main/AndroidManifest.xml`

**实现要求：**
- 添加 `BLUETOOTH_SCAN`（`android:usesPermissionFlags="neverForLocation"`，`android:minSdkVersion="31"`）
- 添加 `BLUETOOTH_CONNECT`（`android:minSdkVersion="31"`）
- 添加 `ACCESS_FINE_LOCATION`（`android:maxSdkVersion="30"`，用于 API ≤30 的 BLE scan）
- 添加 `<uses-feature android:name="android.hardware.bluetooth_le" android:required="false" />`
- 不添加旧的 `BLUETOOTH` / `BLUETOOTH_ADMIN` 权限

**TDD 要求：** Manifest 层无独立单元测试；接受 `./gradlew lint` 无 BLE 权限 lint 警告作为替代验收。

**验收标准：** `./gradlew lint` 无 BLE 权限相关警告；Manifest Merger 报告无冲突。

**预估改动：** +10 行。

---

### Stage 1-B：BleConfig 常量文件

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BleConfig.kt`（新建）

**实现要求：**
- `object BleConfig { val INTERPOSE_SERVICE_UUID: UUID = UUID.fromString("...") }`
- UUID 值使用占位符 `"00000000-0000-0000-0000-000000000000"` 并在文件顶部以注释说明需替换为 interpose 固件定义的实际服务 UUID
- 放置在独立包 `com.example.androidmotty.ble`，与 `usb` / `config` 包平行

**TDD 要求：** 单元测试 `BleConfigTest`：
- `BleConfig.INTERPOSE_SERVICE_UUID` 不为 null
- `toString()` 符合 UUID 格式（`[0-9a-f-]{36}`）

**验收标准：** `BleConfigTest` 通过；`BleConfig.INTERPOSE_SERVICE_UUID` 可被其他模块引用。

**预估改动：** +15 行（含测试约 20 行）。

---

### Stage 1-C：BleSessionState 数据类层

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BleSessionState.kt`（新建）

**实现要求：**

```
sealed class BleScanState { Idle | Scanning | Stopped }
sealed class BleConnectionState { Idle | Connecting | Connected | Disconnected | Error(message) }
data class BleScanResult(address, name?, rssi)
data class BleGattCharacteristicSummary(uuid, canRead, canWrite, canNotify)
data class BleGattServiceSummary(uuid, characteristics)
data class BleSessionState(
    scanState, discoveredDevices, connectionState, connectedDeviceAddress,
    discoveredServices, characteristicResults: Map<String,String>,
    notificationResults: Map<String,String>, errorMessage
)
```

**TDD 要求：** 单元测试 `BleSessionStateTest`：
- 默认构造产生 `BleScanState.Idle`、空设备列表、`BleConnectionState.Idle`
- `copy()` 修改 `connectionState` 不影响 `scanState`

**验收标准：** 所有数据类为纯数据；测试通过。

**预估改动：** ~60 行（含测试约 40 行）。

---

### Stage 1-D：GattEvent sealed class + BleSessionRuntime 骨架（含接口提取）

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BleSessionRuntime.kt`（新建）
- `app/src/test/java/com/example/androidmotty/ble/BleSessionRuntimeSkeletonTest.kt`（新建）

**实现要求：**

**接口提取（可测试性关键）：**
`BluetoothGatt`、`BluetoothLeScanner` 等 Android 类是 final/concrete，无法直接 mock 且 Robolectric 不提供 `ShadowBluetoothGatt`。必须提取接口以支持 JVM 单元测试：

```kotlin
// 内部接口，仅供 BleSessionRuntime 和测试使用
internal interface BluetoothScanner {
    fun startScan(filters: List<ScanFilter>, settings: ScanSettings, callback: ScanCallback)
    fun stopScan(callback: ScanCallback)
}

internal interface GattController {
    fun connect(address: String): Boolean
    fun discoverServices(): Boolean
    fun readCharacteristic(serviceUuid: UUID, charUuid: UUID): Boolean
    fun writeCharacteristic(serviceUuid: UUID, charUuid: UUID, value: ByteArray): Boolean
    fun setCharacteristicNotification(serviceUuid: UUID, charUuid: UUID, enable: Boolean): Boolean
    fun writeDescriptor(serviceUuid: UUID, charUuid: UUID, value: ByteArray): Boolean
    fun disconnect()
    fun close()
}
```

生产实现 `AndroidBluetoothScanner` 和 `AndroidGattController` 包装真实 framework API，在 `BleSessionRuntime` 构造函数中作为默认参数注入（可替换为 fake 进行单元测试）。

**GattEvent sealed class：**
`sealed class GattEvent`：`ConnectionStateChange(status, newState)`、`ServicesDiscovered(status)`、`CharacteristicRead(uuid, status, value)`、`CharacteristicWrite(uuid, status)`、`CharacteristicChanged(uuid, value)`

**BleSessionRuntime 骨架：**
- `class BleSessionRuntime(context: Context, scanner: BluetoothScanner = ..., runtimeScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO))`
- `private val mutableState = MutableStateFlow(BleSessionState())`
- `val stateFlow: StateFlow<BleSessionState> = mutableState.asStateFlow()`
- `private val gattEventChannel = Channel<GattEvent>(Channel.BUFFERED)`
- 所有公共方法（`startScan`、`stopScan`、`connect`、`disconnect`、`readCharacteristic`、`writeCharacteristic`、`subscribeNotifications`）以 `TODO()` 占位
- `private fun launchEventLoop()` 和 `private fun processGattEvent(event: GattEvent)` 以空 `when` 占位
- 关键注释：`BluetoothGattCallback` override **只能**调用 `gattEventChannel.trySend()`，不得直接写 `mutableState`，避免 Binder 线程竞态

**TDD 要求：** 单元测试（标准 JVM，注入 fake `BluetoothScanner`，无需 Robolectric）：
- 初始 `stateFlow.value == BleSessionState()`
- `gattEventChannel.trySend(GattEvent.ConnectionStateChange(0, 0))` 不抛异常

**验收标准：** 骨架编译通过；`stateFlow` 初始状态测试通过；接口提取完整（Stage 2/3 可直接注入 fake）；线程安全约束有注释。

**预估改动：** ~130 行生产代码 + ~40 行测试代码。

---

**Phase 1 总计：约 210 行生产代码 + 100 行测试代码，各 Stage ≤200 行生产代码。**

---

## Phase 2：扫描面板 UI + 扫描逻辑

**目标：** 实现 `BleSessionRuntime.startScan()` / `stopScan()` 的真实逻辑（BluetoothLeScanner + ScanFilter）；实现 `BleTaskPage` 的扫描 Panel Composable（含权限请求、设备列表、Scan/Stop/Connect 按钮）。

### Stage 2-A：BleSessionRuntime 扫描逻辑

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BleSessionRuntime.kt`（修改）
- `app/src/test/java/com/example/androidmotty/ble/BleSessionRuntimeScanTest.kt`（新建）

**实现要求：**
- `AndroidBluetoothScanner` 实现（在 `BleSessionRuntime.kt` 内或独立文件）：通过 `context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager` 获取适配器（**不使用**已弃用的 `BluetoothAdapter.getDefaultAdapter()`），获取 `bluetoothManager.adapter.bluetoothLeScanner` 委托扫描
- `startScan(serviceUuid: UUID)` 构建 `ScanFilter.Builder().setServiceUuid(ParcelUuid(serviceUuid)).build()` 和 `ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()`，委托给 `scanner.startScan(...)`
- `ScanCallback.onScanResult` 内通过 `runtimeScope.launch { mutableState.update { ... } }` 更新 `discoveredDevices`（以 `address` 去重，更新 RSSI）
- `stopScan()` 委托给 `scanner.stopScan(callback)` 并将 `scanState` 置为 `BleScanState.Stopped`
- 扫描异常（adapter 为 null、BT 未开启）通过 `errorMessage` 字段上报

**TDD 要求：** 单元测试（标准 JVM，注入 `FakeBluetoothScanner`，无需 Robolectric）：
- `startScan()` 后 `scanState == BleScanState.Scanning`
- fake 触发 `onScanResult` 回调后 `discoveredDevices` 包含对应 `BleScanResult`
- `stopScan()` 后 `scanState == BleScanState.Stopped`
- 重复 address 扫描结果更新 RSSI 不追加新条目

**验收标准：** 4 个测试通过；扫描结果更新通过 `runtimeScope.launch` 路径写 state（代码审查确认）。

**预估改动：** ~110 行。

---

### Stage 2-B：BluetoothPermissionHelper

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BluetoothPermissionHelper.kt`（新建）

**实现要求：**

```kotlin
object BluetoothPermissionHelper {
    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun allGranted(context: Context): Boolean =
        requiredPermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
}
```

**TDD 要求：** 单元测试（标准 JVM，通过反射设置 `Build.VERSION.SDK_INT`）：
- API 31+ 时 `requiredPermissions()` 包含 `BLUETOOTH_SCAN` 和 `BLUETOOTH_CONNECT`
- API 30 时包含 `ACCESS_FINE_LOCATION`

注：`allGranted()` 依赖 `ContextCompat`（Android framework），不在 JVM 单元测试中覆盖；由 androidTest 验证。

**验收标准：** 2 个 JVM 单元测试通过；helper 不持有 Context 引用（`allGranted` 仅按需传入 Context）。

**预估改动：** ~30 行生产代码 + ~30 行测试代码。

---

### Stage 2-C：扫描 Panel Composable（BleTaskPage 骨架 + ScanPanel）

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BleTaskPage.kt`（新建）

**实现要求：**
- `@Composable fun BleTaskPage(bleRuntime: BleSessionRuntime)` 顶层函数，`val state by bleRuntime.stateFlow.collectAsState()`
- `BlePermissionPanel`：权限未授予时显示 `StatusLine`-style 错误提示 + "Grant Permissions" 按钮（`rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions())`）
- `BleScanPanel`（Surface card，`surfaceContainerHigh`，`RoundedCornerShape(28.dp)`，与 `CompactDevicePanel` 视觉一致）：
  - UUID 文本框（预填 `BleConfig.INTERPOSE_SERVICE_UUID.toString()`，可编辑）
  - 设备列表（`LazyColumn`：名称/地址、RSSI `InfoChip`、连接状态 badge）
  - 选中设备用 `rememberSaveable` 持有
  - Scan / Stop 按钮（`TaskSecondaryButton`）；Connect 按钮（`TaskPrimaryButton`，仅选中设备时启用）
- 用 `TaskPageFrame` 包裹，与 `TunnelTaskPage` / `FlashTaskPage` 结构一致
- testTag：`"ble_scan_panel"`、`"ble_uuid_input"`、`"ble_scan_action"`、`"ble_stop_action"`、`"ble_connect_action"`

**TDD 要求：** Compose UI 测试（`createComposeRule()`）：
- 初始状态 Scan 按钮可见
- 权限未授予时显示权限错误面板
- `BleScanState.Scanning` 时 Stop 按钮显示，Scan 按钮隐藏
- 有扫描结果时列表渲染正确条目数

**验收标准：** 4 个 UI 测试通过；Panel 视觉规范与现有 card 一致；主要交互元素有 testTag。

**预估改动：** ~180 行（含测试约 80 行）。

---

**Phase 2 总计：约 320 行生产代码 + 110 行测试代码，各 Stage ≤200 行生产代码。**

---

## Phase 3：GATT 连接 + 服务发现面板

**目标：** 实现 `BleSessionRuntime.connect()` / `disconnect()` 的真实 GATT 连接逻辑（含 `BluetoothGattCallback` → `GattEvent Channel` 桥）；实现服务/特征列表 Panel Composable。

### Stage 3-A：AndroidGattController 实现 + connect/disconnect 逻辑

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BleSessionRuntime.kt`（修改）
- `app/src/test/java/com/example/androidmotty/ble/BleSessionRuntimeGattTest.kt`（新建）

**实现要求：**
- `AndroidGattController` 类实现 `GattController` 接口：
  - `connect(address)` 调用 `bluetoothAdapter.getRemoteDevice(address).connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)`（**必须指定 `TRANSPORT_LE`**，避免双模设备意外以 BR/EDR 连接导致 GATT 发现失败）
  - `BluetoothGattCallback` 的所有 override **仅调用** `gattEventChannel.trySend(GattEvent.*)`，不写 `mutableState`（Binder 线程安全约束）
  - 其余方法（`discoverServices`、`readCharacteristic` 等）委托给底层 `BluetoothGatt` 实例
- `BleSessionRuntime.connect(deviceAddress)` 实现：
  - state → `connectionState = BleConnectionState.Connecting`
  - 调用 `gattController.connect(deviceAddress)`
  - 调用 `launchEventLoop()`（若尚未启动）
- `processGattEvent(GattEvent.ConnectionStateChange)` 处理：
  - `GATT_SUCCESS + STATE_CONNECTED` → `gattController.discoverServices()`，state → `Connected`
  - `STATE_DISCONNECTED` → state → `Disconnected`；若 `status != GATT_SUCCESS` 则填 `errorMessage`
- `processGattEvent(GattEvent.ServicesDiscovered)` 处理：
  - `GATT_SUCCESS` → 解析服务列表填充 `discoveredServices`
  - 失败 → `connectionState = BleConnectionState.Error("Service discovery failed: $status")`
- `disconnect()` 实现：委托 `gattController.disconnect(); gattController.close()`，state 清空

注：`AndroidGattController` 直接调用 framework API，不被 JVM 单元测试覆盖；其正确性（包括 `TRANSPORT_LE` 和 API 33 分叉行为）由真机验证（Phase 5-C）保证。

**TDD 要求：** 单元测试（标准 JVM，注入 `FakeGattController`，无需 Robolectric，`ShadowBluetoothGatt` 在 Robolectric 中不存在）：
- `connect()` 后 `connectionState == Connecting`
- fake 触发 `GattEvent.ConnectionStateChange(GATT_SUCCESS, STATE_CONNECTED)` → state → `Connected`
- fake 触发 `GattEvent.ConnectionStateChange(GATT_SUCCESS, STATE_DISCONNECTED)` → state → `Disconnected`
- fake 触发 `GattEvent.ServicesDiscovered(GATT_SUCCESS)` → `discoveredServices` 非空

**验收标准：** 4 个测试通过；`AndroidGattController` 的 `BluetoothGattCallback` override 只调 `trySend`（代码审查确认）。

**预估改动：** ~160 行。

---

### Stage 3-B：GATT 服务面板 Composable

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BleTaskPage.kt`（修改）

**实现要求：**
- `GattServicesPanel`（仅当 `state.connectionState == BleConnectionState.Connected` 时显示）：
  - Surface card（`surfaceContainerHigh`，`RoundedCornerShape(28.dp)`），标题 "GATT Services"
  - 服务列表（`LazyColumn`）：UUID 文本；每服务展开显示特征列表
  - 每特征行：UUID、`InfoChip` 标注 Read/Write/Notify 属性；Read/Write/Subscribe 按钮（此 Stage disabled，逻辑在 Phase 4 接入）
  - `StatusLine`（来自 `state.characteristicResults[uuid]` 和 `state.notificationResults[uuid]`）
- `BleActionRow`（始终显示）：
  - "Disconnect" 按钮（`TaskPrimaryButton(destructive = true)`，仅 Connected 时 enabled）
  - "Re-scan" 按钮（`TaskSecondaryButton`）
- testTag：`"ble_gatt_panel"`、`"ble_disconnect_action"`、`"ble_rescan_action"`

**TDD 要求：** Compose UI 测试：
- `BleConnectionState.Idle` 时 GATT 面板不可见
- `BleConnectionState.Connected` 且有服务时，服务 UUID 渲染在列表中
- "Disconnect" 按钮在非 Connected 状态下 disabled

**验收标准：** 3 个 UI 测试通过；testTag 覆盖主要元素。

**预估改动：** ~160 行（含测试约 60 行）。

---

**Phase 3 总计：约 300 行生产代码 + 80 行测试代码，各 Stage ≤200 行生产代码。**

---

## Phase 4：GATT Read / Write / Notify 交互

**目标：** 实现 `readCharacteristic`、`writeCharacteristic`、`subscribeNotifications` 的完整逻辑（含 API 33 分叉）；在 UI 面板中连接按钮事件。

### Stage 4-A：readCharacteristic + writeCharacteristic 逻辑

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BleSessionRuntime.kt`（修改）

**实现要求：**
- `processGattEvent(GattEvent.CharacteristicRead)` 处理：`GATT_SUCCESS` → `characteristicResults[uuid]` = UTF-8 解码（失败则 hex）
- `readCharacteristic(serviceUuid, charUuid)` 实现：`gatt.getService(serviceUuid)?.getCharacteristic(charUuid)` → `gatt.readCharacteristic(characteristic)`
- `writeCharacteristic(serviceUuid, charUuid, value)` 实现：
  - API ≥ 33（`Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU`）：`gatt.writeCharacteristic(characteristic, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)`
  - API < 33：`characteristic.value = value; gatt.writeCharacteristic(characteristic)` （弃用但必要）
- `processGattEvent(GattEvent.CharacteristicWrite)` 处理：`characteristicResults[uuid]` = "Write OK" 或 "Write failed: $status"

**TDD 要求：** 单元测试（标准 JVM，注入 `FakeGattController`）：
- fake 触发 `GattEvent.CharacteristicRead(uuid, GATT_SUCCESS, value)` → `characteristicResults[uuid]` 非空
- fake 触发 `GattEvent.CharacteristicWrite(uuid, GATT_SUCCESS)` → `characteristicResults[uuid] == "Write OK"`
- API 版本分叉在 `AndroidGattController.writeCharacteristic()` 内部；JVM 单元测试无法修改 `Build.VERSION.SDK_INT`，分叉正确性由真机验证（Phase 5-C）覆盖

**验收标准：** JVM 单元测试通过；API 分叉有注释说明（API 33 新签名废弃旧签名，弃用但 API < 33 必要）。

**预估改动：** ~100 行。

---

### Stage 4-B：subscribeNotifications 逻辑

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BleSessionRuntime.kt`（修改）

**实现要求：**
- `subscribeNotifications(serviceUuid, charUuid)` 实现：
  1. `gatt.setCharacteristicNotification(characteristic, true)`
  2. 获取 CCC descriptor（UUID: `"00002902-0000-1000-8000-00805f9b34fb"`，GATT 规范定义）
  3. API ≥ 33：`gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)`；API < 33：`descriptor.value = ENABLE_NOTIFICATION_VALUE; gatt.writeDescriptor(descriptor)`
  4. 状态保护：`connectionState != Connected` 时静默返回
- `processGattEvent(GattEvent.CharacteristicChanged)` 处理：`notificationResults[uuid]` = 解码后最新值

**TDD 要求：**
- 模拟 `onCharacteristicChanged(uuid, value)` → `notificationResults[uuid]` 非空
- `connectionState != Connected` 时调 `subscribeNotifications` 不崩溃

**验收标准：** 测试通过；CCC descriptor UUID 来源有注释（GATT 规范）。

**预估改动：** ~80 行。

---

### Stage 4-C：UI 面板按钮事件连接

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/ble/BleTaskPage.kt`（修改）

**实现要求：**
- `GattServicesPanel` 每特征行：
  - Read 按钮 onClick → `scope.launch { bleRuntime.readCharacteristic(serviceUuid, charUuid) }`
  - Write 按钮（仅 `canWrite`）onClick → inline `OutlinedTextField`（hex 输入）+ 确认按钮 → `scope.launch { bleRuntime.writeCharacteristic(..., hex.decodeHex()) }`；非法 hex 禁用确认
  - Subscribe 按钮（仅 `canNotify`）onClick → `bleRuntime.subscribeNotifications(...)`
- `StatusLine(text = state.characteristicResults[uuid] ?: "—")` 和 `StatusLine(text = state.notificationResults[uuid] ?: "No notifications")` 渲染
- `BleActionRow`：Disconnect → `bleRuntime.disconnect()`；Re-scan → `bleRuntime.stopScan(); bleRuntime.startScan(uuid)`

**TDD 要求：** Compose UI 测试（fake runtime 注入）：
- Read 按钮点击后对应 `StatusLine` 内容更新
- Subscribe 按钮仅在 `canNotify == true` 时可见
- Write 输入非法 hex 时确认按钮 disabled

**验收标准：** 3 个 UI 测试通过；Write 输入校验有测试覆盖。

**预估改动：** ~130 行（含测试约 70 行）。

---

**Phase 4 总计：约 310 行生产代码 + 90 行测试代码，各 Stage ≤200 行生产代码。**

---

## Phase 5：AppShell 集成 + 导航注册 + 真机验证

**目标：** 将 `AppDestination.Ble` 注册到导航图；在 `TaskDestinationScaffold` 中加入第 5 个导航项；扩展 `taskNavigationItemState` 支持 `bleLocked` 参数；在 `AppShell` composable 中实例化 `BleSessionRuntime`；完成真机验证。

### Stage 5-A：AppDestination.Ble + TaskNavigationLock 扩展

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/app/AppDestination.kt`（修改）
- `app/src/main/java/com/example/androidmotty/app/TaskNavigationLock.kt`（修改）

**实现要求（AppDestination.kt）：**
- 添加 `data object Ble : AppDestination("ble")`
- `taskDestinations = listOf(Monitor, Tunnel, Flash, Ble)`

**实现要求（TaskNavigationLock.kt）：**
- `taskNavigationItemState` 新增 `bleLocked: Boolean = false` 参数（向后兼容，默认 false）
- `bleLocked == true` 且 `destination` 为 `Tunnel` 或 `Flash` 时：`enabled = false`，`lockedMessage = "BLE owns the wireless session. Disconnect before switching tasks."`
- Monitor 和 Config 不受 `bleLocked` 影响
- **Bug 修复**：`taskNavigationLockedMessageForRoute` 当前实现为 `sessionOwner != None && currentRoute != sessionOwner.route`，在 `currentRoute == "ble"` 且 `sessionOwner == Flash` 时会错误返回串口锁消息（因 "ble" ≠ "flash"）。必须补充豁免条件：`|| currentRoute == AppDestination.Ble.route`，使 BLE 页面不受串口 session 锁定影响。
- `SessionOwner` 枚举和 `UsbSerialModels.kt` 保持不变（Option A 设计）

**TDD 要求：** 新增单元测试：
- `bleLocked = true` + `destination = AppDestination.Tunnel` → `enabled = false`
- `bleLocked = true` + `destination = AppDestination.Monitor` → `enabled = true`
- `bleLocked = false` → 与现有行为一致（回归，运行原有 4 个测试）
- `sessionOwner = SessionOwner.Flash`，`currentRoute = AppDestination.Ble.route` → `taskNavigationLockedMessageForRoute` 返回 null

**验收标准：** 4 个新测试通过；现有 `TaskNavigationLock` 全部测试通过（无回归）。

**预估改动：** ~50 行（含测试约 60 行）。

---

### Stage 5-B：TaskDestinationScaffold 底部导航 + AppShell composable 集成

**涉及文件：**
- `app/src/main/java/com/example/androidmotty/app/AppShell.kt`（修改）

**实现要求：**
- `TaskDestinationScaffold` 参数新增 `bleLocked: Boolean = false`，透传给 `taskNavigationItemState`
- 底部导航 list 追加 `TaskNavVisual(AppDestination.Ble.route, "BLE", Icons.Filled.Bluetooth)`（5 项：Monitor、Tunnel、Flash、BLE、Settings）
- `when(item.route)` destination 解析分支**必须**补充 `AppDestination.Ble.route -> AppDestination.Ble`（当前 `else -> AppDestination.Flash` 会静默错误地将 "ble" 解析为 Flash，必须在增加 BLE nav 时一并修复）
- `AppShell` composable 中：
  - `val bleRuntime = remember(context) { BleSessionRuntime(context) }`
  - `val bleState by bleRuntime.stateFlow.collectAsState()`
  - `val bleLocked = bleState.connectionState == BleConnectionState.Connected`
  - 所有 `TaskDestinationScaffold` 调用传入 `bleLocked`
- `composable(AppDestination.Ble.route)` 注册块：`TaskDestinationScaffold(...) { BleTaskPage(bleRuntime) }`
- **布局验证**：390 dp 视口下 5 个 nav pill（4 任务 + Settings）标签不截断；若截断，可将 "Monitor" → "Mon"（最长标签），其他保持；通过 Compose Preview 截图或 `LocalDensity` 测量验证

**TDD 要求：** 集成测试（`ActivityScenario` + MIUI 适配）：
- 导航到 `AppDestination.Ble.route` 后，`task_content_host` 下 `ble_scan_panel` 可见
- `bleLocked = true` 时，Tunnel pill semantics `enabled == false`
- 现有 Monitor / Tunnel / Flash 路由集成测试全部通过（无回归）

**MIUI 适配：** 集成测试需在 MIUI 设备上先执行 `adb shell am start -n com.example.androidmotty/.MainActivity` 预启动，再运行 `ActivityScenario.launch()`（见 `feedback_miui_instrumentation.md`）。

**验收标准：** 3 个集成测试通过；390 dp 布局手动验证无截断。

**预估改动：** ~120 行（含测试约 80 行）。

---

### Stage 5-C：真机验证（Phone Compatibility Node 验收）

**涉及文件：** 无新增文件；此 Stage 为验收执行步骤。

**真机验证步骤：**

**1. 设备准备**
- 物理 Android 设备（非模拟器）安装 Debug APK
- DUT：运行 interpose ESP BLE control plane 固件的 ESP32 板
- 确认 DUT 固件广播 `BleConfig.INTERPOSE_SERVICE_UUID`

**2. BLE 权限验证**
- 首次导航到 BLE 页面 → 确认权限请求 dialog 弹出
- 授权后 → 扫描面板显示
- API 31+ 设备：验证 `BLUETOOTH_SCAN` + `BLUETOOTH_CONNECT` 被请求
- API ≤30 设备：验证 `ACCESS_FINE_LOCATION` 被请求

**3. 扫描验证**
- 点击 Scan → DUT 出现在设备列表（名称或地址）
- RSSI 数值实时更新
- 点击 Stop → 列表冻结

**4. GATT 连接 + 服务发现验证**
- 选中 DUT → 点击 Connect → 状态依次经过 `Connecting` → `Connected`
- GATT Services 面板展示 interpose 服务 UUID 及其特征列表
- 底部导航 Tunnel 和 Flash pill 变为 disabled（bleLocked 生效）
- 导航到 Monitor 页面正常（不受 BLE 锁影响）

**5. GATT 交互验证**
- 对 Read 特征点击 Read → 结果显示在 `StatusLine`
- 对 Write 特征输入合法 hex → 点击 Write → 结果显示 "Write OK"
- 对 Notify 特征点击 Subscribe → 等待 DUT notification → `notificationResults` 更新
- 记录特征 UUID、属性、读取值，形成 GATT 兼容性矩阵（附在 task comment 中）

**6. 断连恢复验证**
- 物理关闭 DUT 电源 → `connectionState` 自动变为 `Disconnected`（`onConnectionStateChange` 触发）
- Tunnel / Flash 导航锁自动解除
- 点击 Re-scan → 扫描重新启动

**7. MIUI 适配验证**（若测试设备为 MIUI）
- 按 `feedback_miui_instrumentation.md` 方案：`adb shell am start` 预启动后执行 UI 测试
- 确认 BLE 页面在 MIUI 前台窗口条件下正常渲染

**验收门槛：** 步骤 2~6 全部通过，且截图 / 录制证据附在 task comment 中，方可将 task 移至 Done。

**预估改动：** 0 行（验收执行，非代码）。

---

**Phase 5 总计：约 170 行生产代码 + 140 行测试代码，各 Stage ≤200 行生产代码。**

---

## 测试策略

### TDD 原则

每个 Stage 遵循 Red-Green-Refactor：先写失败测试，再实现代码，最后重构。可测试逻辑以接口隔离 Android framework 类（`BluetoothScanner`、`GattController`），注入手写 fake，在标准 JVM 下运行。不引入 Robolectric（项目当前无此依赖，且 `ShadowBluetoothGatt` 不存在于 Robolectric）。

### BluetoothGatt mock 边界

`BluetoothGatt` 是 Android final 类，**无法**用 JVM Mockito 直接 mock；Robolectric 也**不提供** `ShadowBluetoothGatt`。本计划通过 `GattController` 接口隔离所有 GATT 操作，单元测试注入 `FakeGattController`。`AndroidGattController` 本身（直接调用 framework API 的适配层）不被单元测试直接覆盖，其正确性由真机验证（Phase 5-C）保证。

### 覆盖率目标（≥80%）

| 组件 | 目标覆盖率 | 测试方式 |
|------|----------|---------|
| `BleSessionRuntime`（状态机 / 事件分发） | ≥80% 行覆盖 | JVM 单元测试（注入 fake 接口） |
| `BleSessionState` 数据类 | 100% | JVM 单元测试 |
| `BluetoothPermissionHelper.requiredPermissions()` | 100% | JVM 单元测试 |
| `TaskNavigationLock` 新增逻辑 | 100% | JVM 单元测试 |
| `BleTaskPage` Composable | ≥60%（主要状态分支） | Compose UI 测试（androidTest） |
| `AndroidGattController`（framework 适配器） | 真机验证覆盖，不计入 ≥80% 目标 | Phase 5-C 真机验证 |

### 验证层级

| 层级 | 工具 | 范围 |
|------|------|------|
| 单元测试 | JUnit + kotlinx.coroutines.test（当前依赖，无需新增） | `BleSessionRuntime`、`BleSessionState`、`BluetoothPermissionHelper`、`TaskNavigationLock` |
| Compose UI 测试 | `ComposeTestRule`（androidTest） | `BleTaskPage` 各面板状态、按钮交互 |
| 集成测试 | `ActivityScenario` + MIUI 适配 | `AppShell` 导航流、BLE 页面可达性 |
| 真机验证 | 物理 Android 设备 + interpose ESP DUT | 完整 GATT 交互（Phase 5-C）；`AndroidGattController` framework 适配覆盖 |

BLE RF 路径不可在模拟器验证。真机验证是 `AndroidGattController`（`TRANSPORT_LE`、API 33 writeCharacteristic 分叉、CCC descriptor write 时序）的唯一完整验收手段。

<!-- SECTION:PLAN:END -->
