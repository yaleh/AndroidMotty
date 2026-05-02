# Proposal: Debug Interface Enhancement

**状态：** Draft  
**日期：** 2026-05-02  
**范围：** debug-only 语义接口扩展，覆盖 `DebugCommandReceiver`、`DebugLaunchRequest`、`AppShell` LaunchedEffect 处理链路  
**相关文档：** `docs/proposals/proposal-semantic-debug-entrypoints.md`、`docs/plans/003-semantic-debug-entrypoints.md`、`docs/debug-and-test-strategy.md`

---

## 背景

`proposal-semantic-debug-entrypoints.md` 已实现的语义调试基础设施提供了：

- `DebugCommandReceiver`（`SET_ROUTE` / `DUMP_STATE` broadcast）
- `DebugLaunchRequest` 解析 13 个 Intent extra，包括 `debug_monitor_action`（`connect` / `send`）、`debug_monitor_command`、`debug_monitor_line_ending`、`debug_nonce`
- `AppShell` 中 `LaunchedEffect` 消费以上参数，调用 `MonitorSessionRuntime.connectMonitor()` 和 `sendMonitorInput()`

在实际设备调试中（尤其是与 JSON-RPC 嵌入式板通信时）使用这套接口，发现了若干可用性缺口：

**缺口 1：无 `clear` action**  
历史日志只能通过 UI 点击清除，无法在 shell 脚本中清理上一轮输出后再开始新测试。

**缺口 2：`send` 不能 connect-and-send**  
`send` action 依赖 Monitor 已连接。若 session 断开，须先发一次 `connect` broadcast、等待连接完成后，再发 `send` broadcast。两次 broadcast 之间没有可靠的同步点，脚本必须加盲等待。

**缺口 3：`DUMP_STATE` 不含 monitor 输出**  
`DUMP_STATE` 目前只打印路由和 session 状态，不包含最近的 serial 输出行，无法在 host 端获取板子的响应内容用于断言或记录。

**缺口 4：nonce 使用不便**  
`debug_nonce` 是重新触发 `LaunchedEffect` 的唯一机制，但没有文档化的约定，调试者必须手动管理，容易忘记导致命令被静默忽略。

---

## Goals

本 proposal 在不改变已有接口合约的前提下扩展 debug 接口，使其：

1. 支持 `debug_monitor_action: clear`，从 broadcast 清除 monitor 日志
2. 支持 `debug_monitor_action: connect_and_send`，在单次 broadcast 中完成连接等待 + 发送
3. 在 `DUMP_STATE` 的 logcat 输出中附加最近 N 行 monitor 日志
4. 为 `debug_nonce` 提供自动时间戳语义（省略时仍需手动指定，文档中提供标准 shell 片段）

Non-goals：

- 不改变 `connect` 和 `send` 现有行为
- 不暴露比当前 `sendMonitorInput` 更底层的串口写接口
- 不在 release build 中引入任何新的 exported 组件
- 不提供 monitor 输出的实时 streaming（仍依赖 logcat pull）

---

## Design

### 1. 新增 `clear` action

**位置：** `AppShell.kt` 中 Monitor LaunchedEffect（当前 `when (debugLaunchRequest.monitorAction)` 块）

```kotlin
"clear" -> {
    runtime.clearMonitorHistory()
}
```

**`DebugLaunchRequest.parse()`：** 在 `monitorAction` 合法值中加入 `"clear"`（当前只接受 `"connect"` 和 `"send"`，行 146）：

```kotlin
monitorAction = rawMonitorAction?.lowercase()
    ?.takeIf { it == "connect" || it == "send" || it == "clear" },
```

**ADB 用法：**
```bash
adb shell am broadcast \
  -a com.example.androidmotty.debug.SET_ROUTE \
  -n com.example.androidmotty/.app.debug.DebugCommandReceiver \
  --es debug_route monitor \
  --es debug_monitor_action clear \
  --es debug_nonce "$(date +%s%N)"
```

### 2. 新增 `connect_and_send` action

在 `AppShell` LaunchedEffect 中，`connect_and_send` 先执行连接（如未连接），再等待 `canSendMonitorInput` 变为 `true`，然后发送命令。等待使用 `runtime.stateFlow.first { it.canSendMonitorInput }` 配合 `withTimeoutOrNull(5_000)` 实现，比 `delay(100)` 轮询更简洁（详见 Tradeoffs §connect_and_send 轮询等待）。

```kotlin
"connect_and_send" -> {
    // 1. 如果已连接，跳过 connect 步骤
    if (!runtime.state.canSendMonitorInput) {
        val targetDevice = monitorState.availableDevices.resolveDebugMonitorDevice(
            portIndex = debugLaunchRequest.monitorPortIndex,
            selectedDevice = selectedMonitorDevice
        ) ?: return@LaunchedEffect
        selectedMonitorDeviceId.value = targetDevice.deviceId
        val baudRate = debugLaunchRequest.monitorBaudRate
            ?.takeIf { it > 0 }
            ?: selectedMonitorBaudRate
            ?: return@LaunchedEffect
        runtime.connectMonitor(targetDevice, baudRate = baudRate)
        // 2. 等待 canSendMonitorInput，超时 5 秒（Flow 订阅，无盲轮询）
        val connected = withTimeoutOrNull(5_000) {
            runtime.stateFlow.first { it.canSendMonitorInput }
        } != null
        if (!connected) return@LaunchedEffect
    }
    // 3. 设置行尾符并发送
    debugLaunchRequest.monitorLineEnding
        ?.toMonitorLineEndingOrNull()
        ?.let(runtime::setMonitorLineEnding)
    val command = debugLaunchRequest.monitorCommand ?: return@LaunchedEffect
    runtime.sendMonitorInput(command)
}
```

**ADB 用法（单次 broadcast 完成连接+发送）：**
```bash
adb shell am broadcast \
  -a com.example.androidmotty.debug.SET_ROUTE \
  -n com.example.androidmotty/.app.debug.DebugCommandReceiver \
  --es debug_route monitor \
  --es debug_monitor_action connect_and_send \
  --ei debug_monitor_baud_rate 115200 \
  --es debug_monitor_command '{"jsonrpc":"2.0","method":"ping","id":1}' \
  --es debug_monitor_line_ending CRLF \
  --es debug_nonce "$(date +%s%N)"
```

### 3. `DUMP_STATE` 附加 monitor 日志

**采用 Option C 设计**（详见 Tradeoffs §`DUMP_STATE` 访问 runtime）：通过 `DebugDiagnostics` 现有 push 模式缓存 logs，无需访问 `MonitorSessionRuntime`。

**`DebugDiagnosticsSnapshot` 新增字段：**

```kotlin
data class DebugDiagnosticsSnapshot(
    // ... 现有字段 ...
    val monitorLogs: List<String> = emptyList()
)
```

**`DebugDiagnostics` 新增 push 方法：**

```kotlin
fun updateMonitorLogs(logs: List<String>) {
    currentSnapshot = currentSnapshot.copy(monitorLogs = logs)
}
```

**`DebugDiagnostics.dumpState()` 在现有 dump 末尾附加 logs（签名和返回类型 `String` 不变）：**

```kotlin
fun dumpState(reason: String): String {
    val snapshot = currentSnapshot
    val dump = buildString {
        // ... 现有路由/session 状态字段 ...
        if (snapshot.monitorLogs.isNotEmpty()) {
            append(" monitorLogLines=").append(snapshot.monitorLogs.size)
        }
    }
    debugLog(dump)
    snapshot.monitorLogs.takeLast(20).forEachIndexed { i, line ->
        debugLog("monitor_log[$i] $line")
    }
    return dump
}
```

**`AppShell.kt` 新增 LaunchedEffect（与现有 `updateMonitorState` 调用附近）：**

```kotlin
LaunchedEffect(runtimeState.logs) {
    DebugDiagnostics.updateMonitorLogs(runtimeState.logs)
}
```

`DebugCommandReceiver` 的 `ACTION_DUMP_STATE` **无需改动**，仍直接调用 `DebugDiagnostics.dumpState(reason)`，logs 已由 AppShell 推入 snapshot。

**ADB 用法：**
```bash
adb shell am broadcast \
  -a com.example.androidmotty.debug.DUMP_STATE \
  -n com.example.androidmotty/.app.debug.DebugCommandReceiver

# 读取输出
adb logcat -d -s AndroidMottyDebug
```

### 4. Nonce 使用约定（文档化，不改代码）

在 `docs/debug-and-test-strategy.md` 中补充标准 shell 片段：

```bash
# 每次调用自动生成唯一 nonce，避免 LaunchedEffect 不重触发
NONCE=$(date +%s%N)
adb shell am broadcast \
  -a com.example.androidmotty.debug.SET_ROUTE \
  -n com.example.androidmotty/.app.debug.DebugCommandReceiver \
  --es debug_monitor_action send \
  --es debug_monitor_command '{"jsonrpc":"2.0","method":"status","id":2}' \
  --es debug_monitor_line_ending CRLF \
  --es debug_nonce "$NONCE"
```

约定：`debug_nonce` 省略时行为不变（`LaunchedEffect` key 不变，不重触发）。文档明确要求每次期望触发的调用都必须传入不同 nonce。

---

## Tradeoffs

### `DUMP_STATE` 访问 runtime：Option A vs B vs C

**Option A：通过全局可变引用暴露 runtime**

- 在 `AppShell` 首次组合时将 `runtime` 引用存入一个 companion object 字段
- `DebugCommandReceiver` 从该字段读取

优点：实现简单，不需要新增 DI 依赖  
缺点：`MonitorSessionRuntime` **不是** Application 级单例——它是在 `AppShell` Composable 内通过 `remember(...)` 创建的，生命周期与 Composable 树绑定（不是 Application）。引入全局可变引用是新的架构风险，不是"正式化已有的"。测试中需要注意 teardown。

**Option B：`DUMP_STATE` 通过发 Intent 到 MainActivity 处理**

- `ACTION_DUMP_STATE` 在 receiver 中转为 `startActivity`（类似 `SET_ROUTE`），由 `AppShell` 的 `LaunchedEffect` 调用 `DebugDiagnostics.dumpState()`

优点：不需要全局引用，逻辑仍在 AppShell 内  
缺点：需要 Activity 在前台；后台 dump 无法工作

**Option C（推荐）：通过 `DebugDiagnostics` 的现有 push 模式缓存 logs**

`DebugDiagnostics` 已经是真正的 `object` 单例，且已有 `updateMonitorState()`、`updateTunnelState()` 等 push 方法，由 Composable 在状态变化时主动推送。对 monitor logs 采用同样模式：在 AppShell 的 `LaunchedEffect` 中监听 `runtimeState.logs` 变化，调用 `DebugDiagnostics.updateMonitorLogs(logs)`，将最近 N 行缓存进 snapshot。`DUMP_STATE` 时直接从已有 snapshot 读取，无需访问 `MonitorSessionRuntime`。

```kotlin
// DebugDiagnostics.kt 新增：
fun updateMonitorLogs(logs: List<String>) {
    currentSnapshot = currentSnapshot.copy(monitorLogs = logs)
}

// DebugDiagnosticsSnapshot 新增字段：
val monitorLogs: List<String> = emptyList()

// dumpState() 中读取 snapshot.monitorLogs（无需改签名）
```

```kotlin
// AppShell.kt 新增 LaunchedEffect（在已有 updateMonitorState 调用附近）：
LaunchedEffect(runtimeState.logs) {
    DebugDiagnostics.updateMonitorLogs(runtimeState.logs)
}
```

优点：与已有架构完全一致，无新的全局可变引用，`dumpState()` 签名不需要改变，`DUMP_STATE` 无需前台 Activity  
缺点：logs 是 Composable 推送的快照，broadcast 到达时若 AppShell 尚未运行则为空（与 Option A 后台场景一致，但更安全）

**结论：** 推荐 Option C。它与 `DebugDiagnostics` 现有架构一致，无需引入全局 runtime 引用，`dumpState()` 现有签名和返回类型（`String`）无需变更。

### `connect_and_send` 中的轮询等待

用 `delay(100)` 轮询 + 5 秒超时，而非 `stateFlow.first { }` 的 Flow 订阅。

`LaunchedEffect` 已在 coroutine scope 中，`delay` 完全合法。

更优雅的写法是 `runtime.stateFlow.first { it.canSendMonitorInput }`——`stateFlow` 在 `MonitorSessionRuntime` 中已作为 `StateFlow<MonitorSessionState>` 公开暴露，可直接在 LaunchedEffect 的 coroutine 中 `collect`/`first`。`LaunchedEffect` 的 coroutine 在 key 变化时自动取消，无需额外处理取消逻辑。

但 `stateFlow.first { }` 没有内建超时，需要配合 `withTimeoutOrNull(5_000) { stateFlow.first { it.canSendMonitorInput } }`。两者行为等价，`stateFlow.first` 版本更简洁且不需要计算 deadline：

```kotlin
val connected = withTimeoutOrNull(5_000) {
    runtime.stateFlow.first { it.canSendMonitorInput }
} != null
if (!connected) return@LaunchedEffect
```

实现时可择一，`stateFlow.first` 版本推荐优先。

---

## Risks

**风险 1：`connect_and_send` 在设备尚未插入时永远不触发**  
缓解：5 秒超时 `return@LaunchedEffect` 静默退出，不 crash，`DUMP_STATE` 可检查状态。

**风险 2：DUMP_STATE 读取的 logs 为空（AppShell 未运行）**  
Option C 下，logs 由 AppShell 推送至 `DebugDiagnostics` snapshot；若 AppShell 尚未完成组合（如 Activity 刚启动），broadcast 到达时 snapshot 可能为空。缓解：`dumpState()` 在 log 末尾输出 `monitorLogLines=0`，host 脚本可据此判断是否需要重试。`DebugDiagnostics.reset()` 已在测试 teardown 中被调用，无全局引用残留风险。

**风险 3：`clear` action 误清除正在进行中的调试输出**  
缓解：`clear` 和 `send` 是独立 action，不会自动串联。脚本中需要明确决定调用顺序。

---

## 实现范围

| 文件 | 改动内容 |
|------|---------|
| `app/src/debug/.../DebugCommandReceiver.kt` | **无需改动**（Option C 下 DUMP_STATE 路径不变） |
| `app/src/main/.../app/debug/DebugLaunchRequest.kt` | `monitorAction` 合法值加 `clear`、`connect_and_send`（行 146） |
| `app/src/main/.../app/shell/AppShell.kt` | LaunchedEffect 加 `clear`、`connect_and_send` 分支；新增 `updateMonitorLogs` push LaunchedEffect |
| `app/src/main/.../app/debug/DebugDiagnostics.kt` | `DebugDiagnosticsSnapshot` 加 `monitorLogs` 字段；新增 `updateMonitorLogs()` 方法；`dumpState()` 末尾附加 logs 输出（签名不变） |
| `docs/debug-and-test-strategy.md` | 补充 nonce 使用约定和标准 shell 片段 |
| `app/src/test/.../app/DebugLaunchRequestTest.kt` | 新增 3 个测试：`clear` / `connect_and_send` 解析正确性、大小写折叠、非法值拒绝 |
| `app/src/test/.../app/DebugDiagnosticsTest.kt` | 新增 4 个测试：`updateMonitorLogs` 存储、`dumpState` 含/不含 logs 行数、最多 20 行截取 |

新增单元测试：`DebugLaunchRequest` 解析 `clear` 和 `connect_and_send` 的正确性；`DebugDiagnostics` 的 `updateMonitorLogs` 存储行为及 `dumpState` 附加 logs 输出。`connect_and_send` 的等待逻辑通过现有 `MonitorSessionRuntimeTest` 的 fake infrastructure 可在未来 androidTest 中端到端验证。

---

## Conclusion

现有语义调试接口已能覆盖大部分调试场景，主要缺口集中在三点：清除日志、单次 broadcast 完成连接+发送、以及从 host 读取 monitor 输出。本 proposal 的改动量小（约 40 行生产代码 + ~60 行测试 + ~25 行文档），不改变任何已有接口合约，可独立于其他 feature 实现和 merge。

---

## 架构师审查意见

**审查日期：** 2026-05-02  
**审查基准代码：** commit `01722d4`（branch `test/e7bac4f-esp32-wrover-b`）

### 问题 1（严重）：Option A 对 MonitorSessionRuntime 生命周期的误判

**原文声明：** "MonitorSessionRuntime 已经是 Application 级单例（在 AppShell 中 `remember` + `rememberUpdatedState`，实际生命周期跟随 Application）"

**实际情况：** 经审查 `AppShell.kt` 第 362 行：

```kotlin
val runtime = remember(usbSerialManager, tunnelClient, ...) {
    MonitorSessionRuntime(...)
}
```

`runtime` 是通过普通 `remember(...)` 在 `AppShell` Composable 内创建的，生命周期与 Composable 树绑定，不是 Application 级单例。代码中也不存在 `rememberUpdatedState` 包装。若 AppShell 重组或重建（如 Activity recreate），`remember` 的 key 不变则复用，key 变则重建。这不是"事实上的单例"。

**影响：** Option A 中"正式化这一点不引入新风险"的结论不成立——引入全局可变 runtime 引用是全新的架构风险。

**修正：** 正文 Tradeoffs 章节已修正 Option A 描述，并新增 Option C（沿用 `DebugDiagnostics` 现有 push 模式），推荐 Option C 替代 Option A。

---

### 问题 2（中）：`dumpState()` 签名和返回类型不匹配

**原文设计：** 将 `dumpState()` 改为 `fun dumpState(reason: String, monitorLogs: List<String> = emptyList())`（无返回值）

**实际签名（`DebugDiagnostics.kt` 第 61 行）：** `fun dumpState(reason: String): String`

实际方法有返回值（返回 dump 字符串），且已有调用方（`DebugCommandReceiver`、`DebugDiagnosticsTest`）依赖该返回值。提案改签名会破坏已有调用方，且改为 `Unit` 丢失了返回值的可测试性。

**修正：** 正文 Design §3 已改为 Option C 方案——不修改 `dumpState()` 签名，而是通过新增 `updateMonitorLogs()` push 方法将 logs 写入 snapshot，`dumpState()` 直接读取 snapshot 输出。签名、返回类型均不变。

---

### 问题 3（中）：`connect_and_send` 中 `stateFlow.first{}` 可行性描述不准确

**原文：** "`stateFlow.first { it.canSendMonitorInput }` 更优雅，但需要在 LaunchedEffect 的 coroutine 中处理取消，行为等价但代码更复杂"

**实际情况：** `LaunchedEffect` coroutine 在 key 变化时会自动取消，无需额外处理取消。`stateFlow` 已作为 `StateFlow<MonitorSessionState>` 在 `MonitorSessionRuntime` 中公开暴露（第 37 行），在 LaunchedEffect 内直接使用 `runtime.stateFlow.first { it.canSendMonitorInput }` 完全合法，配合 `withTimeoutOrNull` 替代手动 deadline 计算更简洁：

```kotlin
val connected = withTimeoutOrNull(5_000) {
    runtime.stateFlow.first { it.canSendMonitorInput }
} != null
```

**修正：** 正文 Tradeoffs 章节已更新，推荐 `stateFlow.first` 版本优先。

---

### 问题 4（轻）：`DebugCommandReceiver.SET_ROUTE` extras 转发完整性

**审查点：** `connect_and_send` 需要 `debug_monitor_port_index`、`debug_monitor_baud_rate` 等字段，需确认 receiver 已转发。

**实际情况（`DebugCommandReceiver.kt` 第 32-43 行）：** 两个 int extra 均已正确转发（含 `hasExtra` 检查后的 `putExtra`）。无遗漏。此审查点通过。

---

### 问题 5（轻）：`DebugLaunchRequest.parse()` 行号引用

**原文：** "行 146"指 `monitorAction` 过滤逻辑。

**实际情况（`DebugLaunchRequest.kt` 第 146 行）：** 确认该行为：

```kotlin
monitorAction = rawMonitorAction?.lowercase()?.takeIf { it == "connect" || it == "send" },
```

行号与提案一致，修改位置正确。加入 `"clear"` 和 `"connect_and_send"` 的逻辑无误。

---

### 修正汇总

| 编号 | 严重程度 | 问题 | 修正位置 |
|------|---------|------|---------|
| 1 | 严重 | Option A 对 runtime 生命周期的错误描述导致风险低估 | Tradeoffs §Option A/B/C 全部重写；推荐 Option C |
| 2 | 中 | `dumpState()` 拟变更签名与实际签名冲突 | Design §3 改为 Option C 方案，签名不变 |
| 3 | 中 | `stateFlow.first{}` 可行性描述有误 | Tradeoffs §connect_and_send 轮询等待 更新 |
| 4 | 轻 | DebugCommandReceiver extras 转发完整性（通过） | 无需修改 |
| 5 | 轻 | 行号引用（通过） | 无需修改 |
