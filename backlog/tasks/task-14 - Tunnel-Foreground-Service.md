---
id: TASK-14
title: Tunnel Foreground Service
status: To Do
assignee: []
created_date: '2026-05-11 15:02'
updated_date: '2026-05-11 15:36'
labels:
  - tunnel
dependencies: []
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
## Background

AndroidMotty 是一个 Android 串口隧道应用，通过 USB 连接目标设备并在 `MonitorSessionRuntime` 中运行 WebSocket 隧道（`OkHttpTunnelClient`）。当前实现将 tunnel session 直接运行在 Activity 的 CoroutineScope 中——`MonitorSessionRuntime` 默认使用 `CoroutineScope(SupervisorJob() + Dispatchers.IO)` 作为 `runtimeScope`，而整个运行时在 `AppShell.kt` 的 Composable 函数里通过 `remember { MonitorSessionRuntime(...) }` 创建，其生命周期绑定于 Compose 组合树（也就是 Activity 的可见期）。

**现状问题：**

当用户将手机放入口袋（屏幕关闭、app 进入后台）约 5 分钟后，Android OS（尤其是 MIUI / HyperOS 等定制 ROM）会触发以下机制：

1. **Doze 模式**：Android 6+ 引入，屏幕关闭且设备静止一段时间后，系统进入 Doze，冻结后台网络访问，导致 TCP 连接被 OS 静默中断。
2. **后台进程限制**：Android 8+ 的后台执行限制（Background Execution Limits）会在 app 进入后台后限制其 CPU 和网络资源。
3. **厂商激进省电**：MIUI 等系统在后台会主动对没有持久通知的进程执行 TCP 连接断开或进程挂起。

上述机制共同导致 `OkHttpTunnelClient` 的 WebSocket 连接被强制断开，`MonitorSessionRuntime.bridgeTunnel()` 中的 `eventsJob` 收到 `TunnelEvent.Failure` 事件，UI 显示 `ERROR Tunnel error: Software caused connection abort`，随后触发 `runTunnelSession()` 的重连逻辑。虽然重连逻辑完善，但频繁断连破坏了隧道的可靠性，使得依赖该隧道的远程调试和数据采集场景无法稳定运行。

---

## Goals

**主要目标：**

- 将 tunnel session（`MonitorSessionRuntime` + `OkHttpTunnelClient`）迁移到 Android Foreground Service 中运行，使其在屏幕关闭、app 退到后台后保持网络连接不被 OS 中断。
- Foreground Service 显示持久通知（persistent notification），通知内容反映当前隧道状态（连接中 / 已连接 / 重连中 / 已断开）。
- UI 层（`AppShell` Composable / `TunnelTaskPage`）通过 Service 绑定（`bindService`）获取 `MonitorSessionState` 并保持现有的状态驱动渲染逻辑不变。
- 用户主动点击"Disconnect"时，停止 Foreground Service 并释放通知和 USB 资源。

**非目标：**

- 不改变 Monitor 模式和 Flash 模式的运行机制（这两个场景均为前台交互场景，不需要后台保活）。
- 不实现设备重启后的自动重连（开机自启动）。
- 不实现通知点击跳转到特定 tunnel session 的深链接（可作为后续改进）。
- 不引入后台数据持久化（数据库或文件写入）。
- 不改变 `MonitorSessionRuntime` 的核心逻辑和测试覆盖。

---

## Design

### 整体架构

引入 `TunnelForegroundService`（`android.app.Service` 子类），该 Service 内部持有 `MonitorSessionRuntime` 实例（仅用于 Tunnel owner），并通过 `Binder` 向绑定的 Activity/Composable 暴露状态流和控制接口。

```
AppShell (Activity-bound Composable)
    │
    │  bindService / ServiceConnection
    ▼
TunnelForegroundService
    ├── MonitorSessionRuntime  (runtimeScope = Service coroutine scope)
    ├── OkHttpTunnelClient
    ├── Binder (exposes StateFlow<MonitorSessionState> + control methods)
    └── NotificationManager  (updates tunnel status in persistent notification)
```

### 关键设计决策

**1. Service 生命周期与 startForegroundService**

调用 `connectTunnel()` 时，UI 通过 `startForegroundService(intent)` 启动 Service（而非单纯的 `bindService`），确保 Service 在 UI 解绑后仍能存活。Service 内部在 `onStartCommand()` 中立即调用 `startForeground(NOTIFICATION_ID, notification)`，符合 Android 8+ 的 5 秒内调用要求。

当 `desiredOwner` 变为非 Tunnel（用户断开或错误终止）时，Service 调用 `stopForeground(STOP_FOREGROUND_REMOVE)` 和 `stopSelf()`，自动清理。

**2. MonitorSessionRuntime 不修改**

`MonitorSessionRuntime` 的 `runtimeScope` 参数已设计为可注入（构造器参数，默认值为 `CoroutineScope(SupervisorJob() + Dispatchers.IO)`）。Service 创建 runtime 时传入绑定到 Service 生命周期的 scope（手动管理的 `SupervisorJob`），确保在 Service 销毁时所有 coroutine 被取消。此设计无需修改 `MonitorSessionRuntime` 的任何现有代码。

**3. UI 绑定与状态共享**

`AppShell` Composable 通过 `DisposableEffect` + `bindService` 绑定到 `TunnelForegroundService`。Service 的 `Binder` 暴露 `stateFlow: StateFlow<MonitorSessionState>`，UI 通过 `collectAsState()` 消费，保持现有渲染逻辑（`TunnelTaskPage`、`TaskDestinationScaffold` 等）完全不变。

当 Service 未运行时（用户尚未启动隧道），`AppShell` 使用本地的 `MonitorSessionState`（如同现在），Service 绑定成功后切换为 Service 的状态流。

**4. Monitor 和 Flash 模式维持现状**

`AppShell` 保留现有的 `MonitorSessionRuntime` 实例用于 Monitor 和 Flash 场景。Tunnel 场景则优先使用 Service 内的 runtime。两个 runtime 实例之间通过 `SessionOwner` 枚举隔离，不会冲突（同一时刻只有一个 owner 为 Tunnel/Monitor/Flash）。

**可选简化方案：** 将同一个 `MonitorSessionRuntime` 实例放入 Service，Monitor 和 Flash 也通过 Service 绑定访问。这能进一步简化状态管理，但增加了 Service 的复杂度，超出本 proposal 范围，留作后续考虑。

**5. 通知内容**

通知渠道（Notification Channel）ID：`tunnel_session`，重要性：`IMPORTANCE_LOW`（静默，不发声，不弹出）。

通知内容根据 `MonitorConnectionState` 动态更新：
- `Tunneling` → "Tunnel active"（附带目标 base URL）
- `ReconnectingTunnel` → "Reconnecting..."
- `Connecting` → "Connecting..."
- Error（且 errorMessage == "USB permission denied"）→ "USB 权限失效，请返回 App 重新连接"
- 其他 → 停止前台服务

**6. AndroidManifest 变更**

需要声明以下权限和组件：
- `<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />`
- `<uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" />` （Android 14+ 针对 USB/BT 场景的细粒度权限）
- `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` （Android 13+ 发送通知的运行时权限，**当前 Manifest 缺失**）
- `<service android:name=".tunnel.TunnelForegroundService" android:foregroundServiceType="connectedDevice" />`（`connectedDevice` 类型适用于 USB 串口场景，是正确的 `foregroundServiceType`）

**7. OkHttp WebSocket ping interval**

当前 `AppShell` 中的 `OkHttpClient` 以默认配置（`OkHttpClient()`）创建，`pingInterval` 默认为 0（禁用客户端主动 ping）。在后台运行时，即使 Foreground Service 阻止了 Doze 冻结进程，TCP 层的空闲连接仍可能被运营商 NAT/防火墙在数分钟内静默断开而不发送 TCP RST，导致 `TunnelEvent.Failure` 在长时间无数据传输后才被检测到。

`TunnelForegroundService` 内部必须使用独立的 `OkHttpClient` 实例，为其配置 `pingInterval`（建议 20–30 秒，平衡保活与电量消耗）：

```kotlin
val tunnelHttpClient = OkHttpClient.Builder()
    .pingInterval(25, TimeUnit.SECONDS)
    .build()
val tunnelClient = OkHttpTunnelClient(tunnelHttpClient)
```

此独立实例不影响现有 `AppShell` 中用于其他 API 调用的共享 `OkHttpClient`。

---

## Tradeoffs

| 权衡点 | 选择 | 理由 |
|--------|------|------|
| Foreground Service vs. WorkManager | Foreground Service | WorkManager 设计用于可延迟的后台任务，不保证网络连接持续；Foreground Service 提供持续的网络和 CPU 保活 |
| 绑定（bindService）vs. 消息（Messenger/AIDL） | Binder + StateFlow | 同进程内操作，Binder 直接暴露 Kotlin StateFlow 最简单，无需序列化；AIDL 在同进程内是过度设计 |
| 单一 runtime vs. 分离 runtime | 分离（Service 持有独立 runtime，Activity 保留现有 runtime） | 最小化变更范围，Monitor 和 Flash 逻辑无需修改，降低引入 regression 的风险 |
| 通知重要性 | IMPORTANCE_LOW | 避免打扰用户（无声音、无振动），同时满足 MIUI 识别持久通知所需的显示条件 |
| foregroundServiceType | `connectedDevice` | 对应 USB 串口场景，Android 14+ 要求明确声明类型；`connectedDevice` 不要求额外运行时权限，且不受 Android 15 的 6 小时运行上限约束（该限制仅适用于 `dataSync` 和 `mediaProcessing`） |
| onStartCommand 返回值 | `START_NOT_STICKY` | 避免 Service 被 OOM 回收后自动重启，防止在用户无感知情况下后台自动重建 USB+WebSocket 连接，损耗电量 |
| USB 权限缺失的处理方式 | `NoPermissionRequestUsbSerialManager` 包装类 | `openAuthorizedConnection` 是 `MonitorSessionRuntime` 的私有方法，直接调用 `manager.requestPermission()` 会在后台死锁；包装类覆写 `requestPermission()` 立即返回 false，无需修改 runtime |

---

## Risks

**R1：Android 14 精确前台服务限制**

Android 14 对 `foregroundServiceType` 验证更严格。若声明类型与实际使用不匹配，`startForeground()` 会抛出 `InvalidForegroundServiceTypeException`。

缓解：使用 `connectedDevice` 类型，这与 USB 设备交互的实际场景吻合，应通过审查。需在 Android 14 真机上验证。

**R2：MIUI 通知管理**

部分 MIUI 版本会在"省电策略"设置为"限制"时仍然关闭前台 Service。

缓解：在首次连接时引导用户开启"无限制"省电策略（app info 页面）。这是行业通用做法（Tasker、SerialTool 等都有此提示）。本 proposal 不强制实现，可作为 UX 改进任务。

**R3：USB 权限与 Service 生命周期**

USB 权限授予后，Service 需确保在 Service 存活期间持有 USB 设备连接。若 Service 被系统强制停止（极端 OOM），USB 连接将丢失，重启 Service 时需重新申请权限。

缓解：USB 权限**必须在 Activity 前台可见时**完成授予（`usbManager.requestPermission()` 弹窗在后台无法显示）。Service 内使用 `NoPermissionRequestUsbSerialManager` 包装 `AndroidUsbSerialManager`，覆写 `requestPermission()` 使其立即返回 false。`MonitorSessionRuntime.openAuthorizedConnection()` 检测到 `granted=false` 后立即设置 `errorMessage = "USB permission denied"`，重连循环终止。通知显示"USB 权限失效，请返回 App 重新连接"，引导用户手动操作。

**R4：Service 与 Activity 状态同步时序**

Activity 重建（如横竖屏旋转）时，绑定会短暂断开再重连，可能导致 UI 状态闪烁。

缓解：`MonitorSessionRuntime.stateFlow` 是 `StateFlow`（带 replay=1），重新订阅后立即获得最新状态，闪烁窗口极短（一帧内）。

实现时需定义明确的绑定状态机（`ServiceBinding.Unbound / Binding / Bound(binder)`），UI 在 `Binding` 期间使用本地乐观状态（显示"Connecting..."），绑定完成后无缝切换到 Service 的 StateFlow。

**R5：多 runtime 实例竞争 USB 设备**

分离 runtime 方案中，若用户在 Tunnel 活跃时切换到 Monitor 标签页并点击 Connect，可能有两个 runtime 同时尝试打开同一 USB 设备。

缓解：`AppShell` 中的 Monitor/Flash runtime 在 `connectMonitor()` 时会先检查 `SessionOwner`，若检测到 Tunnel 正在运行（来自 Service），应禁用 Monitor Connect 按钮。现有 `taskNavigationLockedMessageForRoute()` 逻辑已提供类似的导航锁定机制，可在此基础上扩展。

**R6：USB 热插拔感知缺失（新增）**

当前 `UsbDeviceRefreshController` 仅在 Activity 侧注册 `ACTION_USB_DEVICE_ATTACHED/DETACHED` 广播（`AppShell.kt` 第 427–445 行），绑定到 Activity lifecycleOwner。Activity 锁屏后，Service 内部无法收到 USB 拔出广播，只能依赖读写失败才能感知断开。在快拔快插场景下，Service 可能持有旧端口句柄而无法打开新端口。

缓解：Service 内部应独立注册一个 `ACTION_USB_DEVICE_DETACHED/ATTACHED` 广播接收器（使用 `applicationContext`），在检测到 detach 时主动调用 `runtime.disconnectAndAwait()` 清理资源。

---

## 架构师审查意见

> 审查日期：2026-05-11。基于 `MonitorSessionRuntime.kt`、`AppShell.kt`、`OkHttpTunnelClient.kt`、`AndroidUsbSerialManager.kt`、`AndroidManifest.xml`、`UsbSerialModels.kt`、`build.gradle.kts`、`libs.versions.toml` 以及 Android 14/15 官方文档进行审查。

### 严重问题（实现前必须解决）

**[CRIT-1] OkHttpClient 单例共享，WebSocket 无 pingInterval，NAT 静默断连未被解决**

`AppShell.kt` 第 329 行：`val httpClient = remember { OkHttpClient() }` 使用零配置实例，`pingInterval` 默认为 0（禁用）。该实例被 `HttpMottyApi`、`FirmwareArtifactDownloader`、`ProjectPackageDownloader` 和 `OkHttpTunnelClient` 共享。

原始 Proposal 的 Design 章节完全未提及此问题。Foreground Service 能防止 Doze 冻结进程，但不能阻止运营商 NAT/防火墙在 30–60 秒内静默断开空闲 TCP 连接。没有 WebSocket ping/pong，OkHttp 无法检测到这类"僵尸连接"，直到下一次串口数据写入 WebSocket 失败才会触发 `TunnelEvent.Failure`。在远程调试场景中，设备长时间静默（无串口输出），这个窗口可能长达数分钟。

**决策要求**：Service 内部使用专用 `OkHttpClient` 实例，配置 `pingInterval(25, TimeUnit.SECONDS)`，禁止与外部 API 共享。已在 Design 第 7 节补充。

**[CRIT-2] USB 权限请求不能在 Service 内发起，且 `openAuthorizedConnection` 为私有方法无法直接修改**

`openAuthorizedConnection` 是 `MonitorSessionRuntime` 的私有方法，在 `device.hasPermission == false` 时调用 `manager.requestPermission(device)`（`MonitorSessionRuntime.kt` 第 393 行）。`AndroidUsbSerialManager.requestPermission()` 通过 `PendingIntent.getBroadcast` + `usbManager.requestPermission()` 显示系统弹窗，Android 10+ 后台启动限制导致弹窗只有在 Activity 前台时才能显示。若 Service 在锁屏后重连循环中遭遇 `device.hasPermission == false`，协程将挂起等待永不到来的广播，陷入死锁。

直接修改 `MonitorSessionRuntime` 违反非目标约束。

**决策要求**：引入 `NoPermissionRequestUsbSerialManager` 包装类（实现 `UsbSerialManager` 接口，委托所有方法给 `AndroidUsbSerialManager`，但覆写 `requestPermission()` 立即返回 `false`）。Service 将此包装类传入 `MonitorSessionRuntime` 构造器，使 runtime 在 `device.hasPermission == false` 时立即得到 `granted=false`，设置 `errorMessage = "USB permission denied"`，重连循环终止，通知引导用户返回前台。此方案无需修改 runtime。已在 R3 补充，方案细节见 Design Tradeoffs 表。

**[CRIT-3] `AndroidUsbSerialManager` 持有 Activity Context，放入长生命周期 Service 会泄漏 Activity**

`AppShell.kt` 第 333 行：`val usbSerialManager = remember { AndroidUsbSerialManager(context = context) }` 其中 `context` 是 `LocalContext.current`（Activity 实例）。如果将此实例或包含它的 `MonitorSessionRuntime` 传入 Service，Service（生命周期长于 Activity）将持有 Activity 引用，造成内存泄漏。

如果在 Service 中新建 `AndroidUsbSerialManager(context = serviceContext)`，其内部 `knownDrivers` 缓存为空，首次 USB 操作前需要执行 `discoverDevices()`，而 Proposal 没有定义此初始化时序。

**决策要求**：Service 必须用 `applicationContext` 创建独立的 `AndroidUsbSerialManager` 实例，并在 `Service.onCreate()` 中调用一次 `discoverDevices()` 初始化设备缓存，将结果写入 runtime state 供 UI 绑定后读取。

**[CRIT-4] `UsbSerialDevice` 非 Parcelable，不能通过 Intent extras 传递**

`UsbSerialDevice`（`UsbSerialModels.kt` 第 3 行）是普通 Kotlin data class，未实现 `Parcelable` 或 `Serializable`。原始 plan 的 Stage 2-B 描述"从 Intent extras 提取 `device`、`baseUrl`、`baudRate`"无法实现——`putExtra(device)` 在编译期或运行期报错。

**决策要求**：Intent extras 只传 `deviceId: String`（及 `baseUrl`、`baudRate`），Service 在 `onStartCommand` 中从 `runtime.stateFlow.value.availableDevices` 按 `deviceId` 查找 `UsbSerialDevice`。若未找到（Service 刚启动，`discoverDevices()` 尚未完成），应等待发现完成后再查找，或设置 Error 状态并 `stopSelf()`（不重试）。已在 plan 对应 Stage 修正。

---

### 重要问题（实现时需明确决策）

**[WARN-1] Android 15 connectedDevice 豁免已确认，但防御性 onTimeout 实现仍属最佳实践**

Android 15 的 6 小时运行上限仅适用于 `dataSync` 和 `mediaProcessing` 类型，`connectedDevice` 不在限制之内——这对隧道场景是利好。已在 Tradeoffs 表中补充说明。即便如此，建议在实现时为 `TunnelForegroundService` 覆写 `onTimeout(int startId, int fgsType)` 并记录日志，防止未来系统变更引入静默失效。**注意**：此 API 需 `@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)` 注解（API 35）。

**[WARN-2] `onStartCommand` 返回值未定义，建议 `START_NOT_STICKY`**

Proposal 原文未说明 `onStartCommand()` 的返回值。`START_STICKY` 会在 OOM 回收后自动重启 Service，在用户无感知的情况下后台重建 USB + WebSocket 连接，增加不必要的电量消耗，并可能触发"为什么我的 app 在后台运行"的用户投诉。已在 Tradeoffs 表中补充 `START_NOT_STICKY` 作为推荐选择。

**[WARN-3] `POST_NOTIFICATIONS` 权限缺失会导致 Android 13+ 设备通知静默失败**

当前 `AndroidManifest.xml` 仅声明 `INTERNET` 权限，无 `POST_NOTIFICATIONS`（Android 13 / API 33 引入的运行时权限）。如不声明并在首次建立 Tunnel 前请求此权限，持久通知在 Android 13+ 设备上静默失败——Service 本身仍能运行，但厂商省电策略可能因缺少可见通知而不将进程识别为"前台感知"，反而削弱保活效果。已在 Design 第 6 节补充至 Manifest 变更清单。运行时权限请求逻辑统一在 Phase 4 的 AppShell 修改中实现，与 Service 启动触发点在同一处，避免跨 Phase 分散修改同一文件。

**[WARN-4] 绑定竞态窗口缺少过渡状态定义**

`startForegroundService()` 和 `bindService()` 均为异步调用。在 `onServiceConnected()` 返回前存在一个时间窗口，UI 已切换为"Connecting"状态但无法访问 Service 的 StateFlow。若 Activity 在此期间发生 Configuration Change（横竖屏），窗口会进一步延长。Proposal 未定义此过渡期的 UI 状态来源。

建议实现时定义明确的绑定状态机 `ServiceBinding.Unbound / Binding / Bound(binder)`，过渡期使用本地 runtime 的乐观状态（显示"Connecting..."），绑定完成后无缝切换到 Service StateFlow。已在 R4 补充。

**[WARN-5] Robolectric 和 MockK 在项目中缺失，需 Phase 0 引入**

`gradle/libs.versions.toml` 和 `app/build.gradle.kts` 均未声明 Robolectric 或 MockK 依赖（当前测试仅使用 JUnit 4 + kotlinx.coroutines.test）。原始 plan 直接在 Phase 2 使用 Robolectric + MockK 编写测试，在依赖未就绪时无法编译。需在 Phase 1 前增加独立的 Phase 0 处理测试依赖，确保所有后续 Phase 的测试框架可用。

---

### 小问题（可在实现中顺手解决）

**[INFO-1] `AppShell` 中的 Activity-side `MonitorSessionRuntime` 的 runtimeScope 未受 LifecycleScope 管理**

`AppShell.kt` 第 364–373 行创建的 `runtime` 使用 `MonitorSessionRuntime` 的默认 `runtimeScope`（`CoroutineScope(SupervisorJob() + Dispatchers.IO)`），不绑定任何 LifecycleScope，Composable 被回收时不会自动取消。这个问题在引入 Service 架构之前已存在但影响较小（Monitor/Flash 无长期网络连接）。Service 架构引入后，建议在 `AppShell` 的 `DisposableEffect` 的 `onDispose` 中显式调用 `runtime.disconnectAndAwait()`，Service 的 `onDestroy()` 中取消 service-scope coroutine。

**[INFO-2] `OkHttpTunnelConnection.close()` 的双重关闭行为在服务端可能产生非预期错误日志**

`close()` 先发 close frame（`socket.close(1000, "client closing")`）再立即调用 `socket.cancel()` 强制终止，服务端在收到 close frame 后立即收到 TCP RST，可能记录为异常断开。此行为在 Service 场景的 `stopSelf()` → `disconnectAndAwait()` → `stopSession()` → `activeTunnel.close()` 路径中同样触发。建议观察服务端日志，如有异常，在实现时将 `socket.cancel()` 改为仅在 `close()` 超时时才调用。

**[INFO-3] `tunnelHttpClient.dispatcher.executorService.shutdown()` 不应在 Composable onDispose 中调用**

关闭 `Dispatcher.executorService` 会使 OkHttpClient 进入不可恢复状态。在 Composable onDispose 中执行此操作会导致用户导航返回后 tunnelHttpClient 不可用（线程池已关闭）。此调用应仅在 Service `onDestroy()` 中针对 Service 持有的专用 tunnelHttpClient 实例执行；Activity 侧的 Composable 中无需（也不应）调用。
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Phase 0 完成：Robolectric 和 MockK 依赖在 libs.versions.toml 和 app/build.gradle.kts 中声明，testOptions.unitTests.isIncludeAndroidResources = true 已配置
- [ ] #2 Phase 1 完成：TunnelHttpClientFactory 提供 pingInterval=25s 的独立 OkHttpClient，AppShell tunnel client 与 API client 解耦，onDispose 中不调用 executorService.shutdown()，单元测试全绿
- [ ] #3 Phase 2 完成：TunnelForegroundService 实现，使用 applicationContext 创建 AndroidUsbSerialManager，NoPermissionRequestUsbSerialManager 包装确保不调用系统弹窗，Intent 只传 deviceId（非 UsbSerialDevice 对象），onStartCommand 返回 START_NOT_STICKY，onTimeout 覆写带 @RequiresApi(VANILLA_ICE_CREAM) 注解，Robolectric 测试全绿
- [ ] #4 Phase 3 完成：Manifest 声明 FOREGROUND_SERVICE / FOREGROUND_SERVICE_CONNECTED_DEVICE / POST_NOTIFICATIONS 权限，Service 声明 foregroundServiceType=connectedDevice，通知 Channel tunnel_session 以 IMPORTANCE_LOW 创建，USB 权限失效通知消息已定义
- [ ] #5 Phase 4 完成：AppShell 绑定状态机（Unbound/Binding/Bound）实现，POST_NOTIFICATIONS 运行时权限请求在 connectTunnel 触发时处理，Binding 过渡期使用本地乐观状态，绑定成功后 UI 状态来源切换到 Service StateFlow，Tunnel 活跃时 Monitor Connect 禁用，Configuration Change 无状态闪烁
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
# Implementation Plan — Tunnel Foreground Service

## 概述表格

| Phase | 内容摘要 | 依赖 |
|-------|---------|------|
| Phase 0 | 测试依赖引入（Robolectric + MockK） | 无 |
| Phase 1 | OkHttpClient 专用实例 + pingInterval | Phase 0 |
| Phase 2 | TunnelForegroundService 核心实现 | Phase 1 |
| Phase 3 | Manifest 权限 + 通知 Channel + 生命周期管理 | Phase 2 |
| Phase 4 | AppShell 迁移 + 绑定状态机 + UI 状态切换 | Phase 3 |

---

## Phase 0 — 测试依赖引入

**目标：** 在项目中声明 Robolectric 和 MockK，后续 Phase 的测试均依赖此 Phase。

### Stage 0-A：libs.versions.toml + build.gradle.kts（≤30 行）

文件：`gradle/libs.versions.toml`

新增版本与依赖声明：
```toml
[versions]
robolectric = "4.13"
mockk = "1.13.12"

[libraries]
robolectric = { group = "org.robolectric", name = "robolectric", version.ref = "robolectric" }
mockk = { group = "io.mockk", name = "mockk", version.ref = "mockk" }
```

文件：`app/build.gradle.kts`

```kotlin
testImplementation(libs.robolectric)
testImplementation(libs.mockk)
```

同时在 `android {}` 块中确认（或添加）：
```kotlin
testOptions {
    unitTests.isIncludeAndroidResources = true
}
```

**Phase 0 总计：** ~30 行，≤200 行限制。

---

## Phase 1 — OkHttpClient 专用实例 + pingInterval

**目标：** 为 Tunnel 场景创建独立的 `OkHttpClient`，配置 `pingInterval(25s)`，与 API 共享实例解耦。

### Stage 1-A：提取 `TunnelHttpClientFactory`（≤30 行）

新建 `app/src/main/java/com/example/androidmotty/data/api/TunnelHttpClientFactory.kt`：

```kotlin
object TunnelHttpClientFactory {
    fun create(): OkHttpClient = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .build()
}
```

### Stage 1-B：`AppShell` 中解耦 tunnel client（≤20 行修改）

文件：`app/src/main/java/com/example/androidmotty/app/shell/AppShell.kt`

- 第 329 行：现有 `val httpClient = remember { OkHttpClient() }` 保留（用于 API 调用）。
- 新增 `val tunnelHttpClient = remember { TunnelHttpClientFactory.create() }`。
- 第 334 行：`val tunnelClient = remember { OkHttpTunnelClient(tunnelHttpClient) }` — 改用专用实例。
- **注意**：`tunnelHttpClient` 的 `onDispose` 中**不调用** `dispatcher.executorService.shutdown()`，避免用户导航返回时 client 不可用。Service 持有独立实例，由 Service `onDestroy()` 负责清理。

### Stage 1-C：单元测试（≤60 行）

测试文件：`app/src/test/java/com/example/androidmotty/data/api/TunnelHttpClientFactoryTest.kt`

- `pingInterval 为 25 000 ms`
- `create() 每次返回新实例，与默认 OkHttpClient() 实例不同`

### Phase 1 验收标准

- [ ] `TunnelHttpClientFactory.create()` 返回 pingInterval = 25s 的 OkHttpClient
- [ ] AppShell tunnel client 使用专用实例，不共享 httpClient
- [ ] onDispose 中不调用 executorService.shutdown()
- [ ] 单元测试覆盖率 ≥80%，Stage 1-C 全绿

**预估行数：** Stage 1-A ~30 行，1-B ~15 行修改，1-C ~60 行测试。Phase 1 总计 ~105 行，≤500 行限制。

---

## Phase 2 — TunnelForegroundService 核心实现

**目标：** 实现 `TunnelForegroundService`，内含 `NoPermissionRequestUsbSerialManager`（包装 `AndroidUsbSerialManager`）、`MonitorSessionRuntime`、`OkHttpTunnelClient(pingInterval=25s)`，通过 Binder 暴露 StateFlow 和控制接口。

**依赖：** Phase 0 完成（测试依赖可用）、Phase 1 完成（TunnelHttpClientFactory 可用）。

### 关键设计说明：CRIT-2 + CRIT-4 的实现方式

**CRIT-2**：`openAuthorizedConnection` 是 `MonitorSessionRuntime` 的私有方法（第 393 行：`val granted = device.hasPermission || manager.requestPermission(device)`）。Service 传入 `NoPermissionRequestUsbSerialManager`，其 `requestPermission()` 立即返回 `false`，runtime 检测到 `granted=false` 后设置 `errorMessage = "USB permission denied"`，重连停止。无需修改 runtime。

**CRIT-4**：`UsbSerialDevice` 非 `Parcelable`，Intent extras 只传 `deviceId: String`。Service 在 `onStartCommand` 中从 `runtime.stateFlow.value.availableDevices` 按 `deviceId` 查找设备；若未找到则设置 Error 状态并 `stopSelf()`。

### Stage 2-A：Binder 接口定义（≤50 行）

新建 `app/src/main/java/com/example/androidmotty/tunnel/TunnelServiceBinder.kt`：

```kotlin
interface TunnelServiceBinder {
    val stateFlow: StateFlow<MonitorSessionState>
    fun connectTunnel(device: UsbSerialDevice, baseUrl: String, baudRate: Int)
    fun disconnectTunnel()
    fun refreshDevices()
}
```

**注意**：`connectTunnel` 和 `disconnectTunnel` 声明为普通函数（非 `suspend`），在 Binder 实现内部用 `serviceScope.launch` 调度。

### Stage 2-B：`NoPermissionRequestUsbSerialManager` 包装（≤40 行）

新建 `app/src/main/java/com/example/androidmotty/tunnel/NoPermissionRequestUsbSerialManager.kt`：

```kotlin
class NoPermissionRequestUsbSerialManager(
    private val delegate: UsbSerialManager
) : UsbSerialManager by delegate {
    override suspend fun requestPermission(device: UsbSerialDevice): Boolean = false
}
```

单元测试：`requestPermission` 返回 false，其余方法委托给 delegate。

### Stage 2-C：`TunnelForegroundService` 骨架（≤150 行）

新建 `app/src/main/java/com/example/androidmotty/tunnel/TunnelForegroundService.kt`：

关键实现点：
- `onCreate()`：
  - 用 `applicationContext` 创建 `AndroidUsbSerialManager`，再用 `NoPermissionRequestUsbSerialManager` 包装
  - `serviceScope.launch { usbManager.discoverDevices() }` 初始化设备缓存
  - 用 `TunnelHttpClientFactory.create()` 创建专用 `OkHttpClient`（存入 `tunnelHttpClient` 字段）
  - 创建 `MonitorSessionRuntime`，传入 `serviceScope` 和包装后的 `usbManager`
  - 注册 USB detach 广播接收器（`applicationContext`，`ACTION_USB_DEVICE_DETACHED`）
- `onStartCommand(intent, flags, startId)`：
  - 立即 `startForeground(NOTIFICATION_ID, buildNotification(...))` — 5 秒内调用
  - 从 extras 提取 `deviceId: String`、`baseUrl: String`、`baudRate: Int`
  - 从 `runtime.stateFlow.value.availableDevices` 按 `deviceId` 查找设备，找不到则设置 Error + `stopSelf()`
  - `serviceScope.launch { runtime.connectTunnel(device, baseUrl, baudRate) }`
  - 返回 `START_NOT_STICKY`
- `onBind(intent)`：返回实现 `TunnelServiceBinder` 的 `LocalBinder : Binder()`
- `onDestroy()`：
  - `supervisorJob.cancel()`（取消 serviceScope）
  - 取消注册 USB 广播
  - `tunnelHttpClient.dispatcher.executorService.shutdown()`
- USB detach：`serviceScope.launch { runtime.disconnectAndAwait() }`
- `onTimeout(startId: Int, fgsType: Int)`（需 `@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)` 注解）：Log.w 记录，`stopSelf()`

### Stage 2-D：单元测试（≤120 行）

测试文件：`app/src/test/java/com/example/androidmotty/tunnel/TunnelForegroundServiceTest.kt`（Robolectric + MockK）

- `onStartCommand 返回 START_NOT_STICKY`
- `deviceId 找不到时设置 Error 状态并 stopSelf`
- `serviceScope 在 onDestroy 后被取消`
- `USB detach 广播触发 disconnectAndAwait`
- `NoPermissionRequestUsbSerialManager.requestPermission 返回 false`

**Phase 2 总计：** Stage 2-A ~50 行，2-B ~40 行，2-C ~150 行，2-D ~120 行 = ~360 行，≤500 行限制（含测试），实现代码 ~240 行。

### Phase 2 验收标准

- [ ] `TunnelForegroundService` 使用 `applicationContext` 创建 `AndroidUsbSerialManager`
- [ ] `NoPermissionRequestUsbSerialManager` 确保 Service 内不调用系统权限弹窗
- [ ] Intent extras 只传 `deviceId`（String），Service 内从设备列表查找
- [ ] `onStartCommand` 返回 `START_NOT_STICKY`
- [ ] `onTimeout` 覆写，带 `@RequiresApi(VANILLA_ICE_CREAM)` 注解
- [ ] `serviceScope` 在 `onDestroy` 时取消
- [ ] Robolectric 测试全绿，覆盖率 ≥80%

---

## Phase 3 — Manifest 权限 + 通知 Channel + 生命周期管理

**目标：** 完成 Android 系统集成：Manifest 声明、通知 Channel 创建、通知内容动态更新。

**依赖：** Phase 2 完成（`TunnelForegroundService` 存在）。

### Stage 3-A：AndroidManifest.xml 变更（≤20 行）

文件：`app/src/main/AndroidManifest.xml`

新增权限声明：
```xml
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

新增 service 声明：
```xml
<service
    android:name=".tunnel.TunnelForegroundService"
    android:foregroundServiceType="connectedDevice"
    android:exported="false" />
```

### Stage 3-B：通知 Channel 创建 + 动态通知更新（≤100 行）

新建 `app/src/main/java/com/example/androidmotty/tunnel/TunnelNotificationManager.kt`：

- `createChannel(context)`：Channel ID `tunnel_session`，`IMPORTANCE_LOW`，幂等
- `buildNotification(context, state: MonitorConnectionState, baseUrl: String?): Notification`：
  - `Tunneling` → "Tunnel active — $baseUrl"
  - `ReconnectingTunnel` → "Reconnecting..."
  - `Connecting` → "Connecting..."
  - Error（errorMessage == "USB permission denied"）→ "USB 权限失效，请返回 App 重新连接"
  - 其他状态 → 调用方负责 `stopForeground` + `stopSelf`
- `TunnelForegroundService` 在 `serviceScope` 中 collect `runtime.stateFlow`，根据状态调用 `notificationManager.notify(...)` 或 `stopForeground(STOP_FOREGROUND_REMOVE)` + `stopSelf()`

**注意**：`POST_NOTIFICATIONS` 运行时权限请求代码放在 Phase 4（Stage 4-B），与 `connectTunnel` 触发逻辑统一处理，避免 AppShell.kt 被两个 Phase 分散修改。

### Stage 3-C：单元/集成测试（≤60 行）

- `TunnelNotificationManagerTest`：验证各状态对应通知标题（含 USB 权限失效消息）
- `ManifestTest`（Robolectric）：验证 `TunnelForegroundService` 在 Manifest 注册，`foregroundServiceType` 包含 `connectedDevice`

**Phase 3 总计：** ~180 行，≤500 行限制。

### Phase 3 验收标准

- [ ] Manifest 包含 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_CONNECTED_DEVICE`、`POST_NOTIFICATIONS` 权限
- [ ] `TunnelForegroundService` 声明 `foregroundServiceType="connectedDevice"`
- [ ] 通知 Channel `tunnel_session` 以 `IMPORTANCE_LOW` 创建（幂等）
- [ ] 通知内容随 `MonitorConnectionState` 动态更新（含 USB 权限失效消息）
- [ ] 测试覆盖率 ≥80%

---

## Phase 4 — AppShell 迁移 + 绑定状态机 + UI 状态切换

**目标：** 将 `AppShell` 中的 Tunnel 场景完全迁移到 `TunnelForegroundService`，定义绑定状态机，处理竞态窗口，将 UI 状态来源从本地 runtime 切换到 Service StateFlow，同时处理 `POST_NOTIFICATIONS` 运行时权限请求。

**依赖：** Phase 3 完成（Service 可运行）。

### Stage 4-A：绑定状态机定义（≤40 行）

新建 `app/src/main/java/com/example/androidmotty/tunnel/ServiceBinding.kt`：

```kotlin
sealed interface ServiceBinding {
    object Unbound : ServiceBinding
    object Binding : ServiceBinding
    data class Bound(val binder: TunnelServiceBinder) : ServiceBinding
}
```

### Stage 4-B：`AppShell` Service 绑定集成 + POST_NOTIFICATIONS 权限（≤180 行修改）

文件：`app/src/main/java/com/example/androidmotty/app/shell/AppShell.kt`

- 新增 `var serviceBinding by remember { mutableStateOf<ServiceBinding>(ServiceBinding.Unbound) }`
- 新增 `DisposableEffect(context)`，`onDispose` 中：
  - `context.unbindService(serviceConnection)`（仅当非 Unbound 时）
  - `localRuntime.disconnectAndAwait()`
- `ServiceConnection` 实现：
  - `onServiceConnected`：设置 `serviceBinding = ServiceBinding.Bound(binder as TunnelServiceBinder)`
  - `onServiceDisconnected`：设置 `serviceBinding = ServiceBinding.Unbound`
- `POST_NOTIFICATIONS` 运行时权限：
  - `val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) doStartAndBindService() }`
  - `connectTunnel` 触发时：API < 33 → 直接 `doStartAndBindService()`；API 33+ 且未授权 → `notificationPermissionLauncher.launch(POST_NOTIFICATIONS)`
- `doStartAndBindService()` 内部：
  1. 设置 `serviceBinding = ServiceBinding.Binding`
  2. `startForegroundService(intent)` — 携带 `deviceId`、`baseUrl`、`baudRate`
  3. `bindService(intent, serviceConnection, BIND_AUTO_CREATE)`
- UI 状态来源：
  ```kotlin
  val effectiveState by when (val b = serviceBinding) {
      is ServiceBinding.Bound -> b.binder.stateFlow
      else -> localRuntime.stateFlow
  }.collectAsState()
  ```
- Monitor Connect 按钮：当 `serviceBinding is ServiceBinding.Bound` 且 `effectiveState.owner == SessionOwner.Tunnel` 时禁用，复用 `taskNavigationLockedMessageForRoute()` 机制

### Stage 4-C：集成测试（≤120 行）

文件：`app/src/test/java/com/example/androidmotty/app/AppShellServiceBindingTest.kt`（Robolectric + MockK）

- 验证 `connectTunnel` 触发 `startForegroundService`
- 验证绑定成功后 `effectiveState` 来源切换到 Service StateFlow
- 验证 Configuration Change 后 UI 状态无闪烁（StateFlow replay=1）
- 验证 `disconnectTunnel` 后 `serviceBinding` 回到 `Unbound`
- 验证 API 33+ 时先请求 `POST_NOTIFICATIONS`，授权后才启动 Service

**Phase 4 总计：** Stage 4-A ~40 行，4-B ~180 行，4-C ~120 行 = ~340 行，≤500 行限制。

### Phase 4 验收标准

- [ ] `ServiceBinding` 状态机完整实现（Unbound / Binding / Bound）
- [ ] `Binding` 过渡期使用本地 runtime 乐观状态，绑定成功后无缝切换
- [ ] Activity Configuration Change 后 UI 状态无闪烁
- [ ] Monitor Connect 按钮在 Tunnel 活跃时被禁用
- [ ] `localRuntime.disconnectAndAwait()` 在 onDispose 中正确调用
- [ ] `POST_NOTIFICATIONS` 运行时权限请求在 API 33+ 触发，授权后才启动 Service
- [ ] 集成测试覆盖率 ≥80%，全绿

---

## 依赖关系图

```
Phase 0 (测试依赖)
    └─→ Phase 1 (OkHttpClient)
            └─→ Phase 2 (TunnelForegroundService 核心)
                    └─→ Phase 3 (Manifest + Notification)
                            └─→ Phase 4 (AppShell 迁移 + 绑定状态机)
```

各 Stage 内部：
- Phase 2：Stage 2-A (接口) → Stage 2-B (包装类) → Stage 2-C (Service 实现) → Stage 2-D (测试)
- Phase 3：Stage 3-A (Manifest) 与 Stage 3-B (通知) 可并行，Stage 3-C (测试) 依赖两者
- Phase 4：Stage 4-A (状态机) → Stage 4-B (绑定 + 权限) → Stage 4-C (测试)

---

## 测试策略

### 方针：TDD

每个 Stage 先写测试（红），再实现（绿），最后重构。

### 测试分层

| 层次 | 工具 | 覆盖范围 |
|------|------|---------|
| 单元测试 | JUnit 4 + MockK | TunnelHttpClientFactory, NoPermissionRequestUsbSerialManager, TunnelNotificationManager, ServiceBinding 状态机 |
| Robolectric 测试 | Robolectric 4.x + MockK | TunnelForegroundService 生命周期、onStartCommand 返回值、通知创建、USB 广播处理 |
| Instrumented 测试 | AndroidJUnit4 + Espresso | AppShell 绑定流程、UI 状态切换（在 CI 真机/模拟器上执行） |

### 覆盖率目标

- 每个 Phase 新增代码的行覆盖率 ≥80%
- `TunnelForegroundService` 核心路径（connectTunnel、USB 权限缺失、onDestroy）100% 覆盖
- `ServiceBinding` 状态转换 100% 覆盖

### 关键测试用例清单

1. `pingInterval = 25 000 ms`（Phase 1）
2. `START_NOT_STICKY 返回值`（Phase 2）
3. `deviceId 找不到时设置 Error + stopSelf`（Phase 2）
4. `NoPermissionRequestUsbSerialManager.requestPermission 立即返回 false`（Phase 2）
5. `serviceScope 在 onDestroy 后被取消`（Phase 2）
6. `USB detach 广播触发断开`（Phase 2）
7. `通知各状态内容正确（含 USB 权限失效消息）`（Phase 3）
8. `TunnelForegroundService 在 Manifest 注册，foregroundServiceType=connectedDevice`（Phase 3）
9. `POST_NOTIFICATIONS 请求在 API 33+ 且未授权时触发`（Phase 4）
10. `绑定过渡期乐观状态正确`（Phase 4）
11. `Configuration Change 后无状态闪烁`（Phase 4）
12. `Tunnel 活跃时 Monitor Connect 禁用`（Phase 4）

---

## 关键文件变更清单

| Phase | 新建文件 | 修改文件 |
|-------|---------|---------|
| 0 | — | `gradle/libs.versions.toml`、`app/build.gradle.kts` |
| 1 | `data/api/TunnelHttpClientFactory.kt` | `app/shell/AppShell.kt`（第 329–334 行） |
| 2 | `tunnel/TunnelServiceBinder.kt`、`tunnel/NoPermissionRequestUsbSerialManager.kt`、`tunnel/TunnelForegroundService.kt` | — |
| 3 | `tunnel/TunnelNotificationManager.kt` | `AndroidManifest.xml` |
| 4 | `tunnel/ServiceBinding.kt` | `app/shell/AppShell.kt`（绑定状态机 + UI 状态切换 + POST_NOTIFICATIONS） |

**`MonitorSessionRuntime.kt` 全程不修改。**
<!-- SECTION:PLAN:END -->
