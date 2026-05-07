# Plan 024: Tunnel Session Info Panel and Event Log

**对应 Proposal：** `docs/proposals/proposal-tunnel-session-info-and-event-log.md`  
**日期：** 2026-05-07  
**状态：** Draft

---

## 概述

本 plan 将 proposal 分解为 3 个 Phase，每个 Phase 对应 proposal 的若干 Design 章节，相互之间存在顺序依赖：

| Phase | 对应 Design 章节 | 内容摘要 |
|-------|----------------|---------|
| Phase 1 | §1、§2、§3 | 数据模型层：扩展 DTO 字段、重构 `TunnelDiagnostics`、扩展 `MonitorSessionState` |
| Phase 2 | §4 | 运行时层：`MonitorSessionRuntime` 事件发射、`tunnelSession` 赋值/清空 |
| Phase 3 | §5、§6 | UI 层：`TunnelInfoPanel`、重建 `TunnelStatusPanel`（Event Log） |

**依赖关系：** Phase 2 依赖 Phase 1；Phase 3 依赖 Phase 2。

---

## Phase 1：数据模型层

**对应 Design §1、§2、§3**  
**TDD 策略：** 先更新/新增 `MottyApiParserTest` 的断言，再修改实现。

### Stage 1-A：扩展 `TunnelSessionDto` 并更新 Parser

**修改文件：**

1. `app/src/main/java/com/example/androidmotty/data/api/TunnelSessionDto.kt`  
   - 新增字段 `linkPath: String`、`slavePath: String`、`createdAt: Double`
   - 改动量：约 3 行

2. `app/src/main/java/com/example/androidmotty/data/api/MottyApiParser.kt`  
   - `parseTunnelSession()` 中补充三个字段解析，缺失时降级为 `optString/optDouble` 默认值
   - 改动量：约 3 行

3. `app/src/test/java/com/example/androidmotty/data/api/MottyApiParserTest.kt`  
   - **先写测试**：
     - 修改现有用例 `` `parseTunnelSession parses tunnel_id, ws_url and state from server response` ``，补充对 `linkPath`、`slavePath`、`createdAt` 的断言
     - 新增用例：`parseTunnelSession` 在 `link_path`/`slave_path`/`created_at` 字段缺失时降级为空字符串/0.0
   - 改动量：约 15 行

4. `app/src/test/java/com/example/androidmotty/usb/MonitorSessionRuntimeTest.kt`（第 1016 行 `RecordingMottyApi.createTunnel`）  
   - `TunnelSessionDto` 新增三个字段后，`RecordingMottyApi.createTunnel()` 的构造调用（当前第 1016 行）立即编译失败，必须在同一 Stage 补充三个字段的默认值：`linkPath = ""`、`slavePath = ""`、`createdAt = 0.0`
   - 改动量：约 3 行（在 Stage 1-A 内完成，无需等待 Stage 2-A）

**验收标准：**
- `parseTunnelSession` 从包含全部字段的 JSON 中正确解析 `linkPath`/`slavePath`/`createdAt`
- `parseTunnelSession` 在字段缺失时解析不抛出异常，字段值为空字符串/0.0
- 已有测试用例全部通过

---

### Stage 1-B：重构 `TunnelDiagnostics`，新增 `TunnelEventEntry`

**修改文件：**

1. `app/src/main/java/com/example/androidmotty/usb/UsbSerialModels.kt`  
   新增 `TunnelEventEntry` data class（含 `tsMs: Long`、`level: Level`、`message: String`、枚举 `Level`），并重构 `TunnelDiagnostics`：
   - 移除 `lastEvent: String?` 和 `lastError: String?`
   - 新增 `events: List<TunnelEventEntry> = emptyList()`
   - `MonitorSessionState` 新增 `tunnelSession: TunnelSessionDto? = null`（需要 import）
   - 改动量：约 20 行

**注意：** 移除 `lastEvent`/`lastError` 后，以下位置立即产生编译错误，需在同一 Stage 内一并修复：
  - `MonitorSessionRuntime.kt`：约 10 处 `diagnostics.copy(lastEvent = …, lastError = …)` 引用
  - `AppShell.kt` 第 1345–1351 行 `prototypeTunnelReviewState()` 中的 `TunnelDiagnostics(lastEvent = …, lastError = …)` 调用
  - `AppShell.kt` 第 411–421 行 `LaunchedEffect` 中 `diagnostics.lastEvent`/`diagnostics.lastError`
  - `DebugDiagnostics.kt` 中 `updateTunnelState` 的 `lastEvent`/`lastError` 参数
  - `TaskPages.kt` 中 `TunnelStatusPanel`（第 708–709 行）对 `tunnelDiagnostics.lastEvent`/`tunnelDiagnostics.lastError` 的引用（需在此 Stage 将两行 `StatusLine` 替换为占位文字，事件列表渲染在 Phase 3 Stage 3-B 实现）

  上述引用采用**最小可编译**策略处理：
  - `MonitorSessionRuntime.kt` 中现有 `diagnostics.copy(lastEvent = …)` 调用：**临时删除这些字段赋值**（仅保留帧数/字节数更新），功能将在 Phase 2 以 `appendTunnelEvent()` 重新实现
  - `AppShell.kt` `prototypeTunnelReviewState()`：将 `TunnelDiagnostics(lastEvent = …, lastError = …)` 改为 `TunnelDiagnostics(events = emptyList())`（events 占位，Phase 3 时填充原型数据）
  - `AppShell.kt` `LaunchedEffect`：移除对 `lastEvent`/`lastError` 的读取，对应的 `DebugDiagnostics.updateTunnelState` 调用改为不传这两个参数（同步修改 `DebugDiagnostics.kt`）
  - `DebugDiagnostics.kt`：`updateTunnelState` 移除 `lastEvent`/`lastError` 参数，`DebugDiagnosticsSnapshot` 同步移除 `tunnelLastEvent`/`tunnelLastError` 字段，`dumpState()` 同步移除这两行

**涉及文件：**
- `UsbSerialModels.kt`：约 20 行新增/修改
- `MonitorSessionRuntime.kt`：约 15 行修改（删除旧字段引用）
- `AppShell.kt`：约 15 行修改
- `DebugDiagnostics.kt`：约 15 行修改
- `TaskPages.kt`：约 5 行修改（`TunnelStatusPanel` 临时替换两行 `StatusLine` 为占位文字）
- 合计：约 70 行（本 Stage 是全 plan 中最大的一次）

**验收标准：**
- 项目可编译通过，无任何 `lastEvent`/`lastError` 引用残留
- `TunnelDiagnostics` 有 `events: List<TunnelEventEntry>` 字段
- `MonitorSessionState` 有 `tunnelSession: TunnelSessionDto? = null` 字段
- `DebugDiagnostics.updateTunnelState` 签名不再含 `lastEvent`/`lastError`

---

### Stage 1-C：更新 `MonitorSessionRuntimeTest` 现有断言

**修改文件：**

1. `app/src/test/java/com/example/androidmotty/usb/MonitorSessionRuntimeTest.kt`  
   - 第 119 行：`assertEquals("Tunnel -> serial 10 B", runtime.state.tunnelDiagnostics.lastEvent)` → 修改为检查 `events` 列表（暂时改为断言 `events.isEmpty()`，因 Phase 2 才实现追加逻辑；或直接注释掉并标注 TODO(Phase2)）
   - 第 120 行：`assertEquals(null, runtime.state.tunnelDiagnostics.lastError)` → 同上处理
   - 第 209 行：`assertEquals("WebSocket failure", runtime.state.tunnelDiagnostics.lastEvent)` → 同上
   - 第 210 行：`assertEquals("ws stalled", runtime.state.tunnelDiagnostics.lastError)` → 同上
   - 改动量：约 8 行

**验收标准：**
- 测试文件可编译通过
- 所有已有测试用例通过（4 处断言已更新，不再引用已删除字段）

---

**Phase 1 总改动量估计：**  
Stage 1-A（~24 行）+ Stage 1-B（~70 行）+ Stage 1-C（~8 行）≈ 102 行，远低于 500 行上限。

**Phase 1 验收标准：**
- `./gradlew :app:testDebugUnitTest` 全部通过
- `TunnelSessionDto` 含 `linkPath`/`slavePath`/`createdAt`
- `TunnelDiagnostics` 含 `events`，不含 `lastEvent`/`lastError`
- `MonitorSessionState` 含 `tunnelSession: TunnelSessionDto?`
- 无编译错误

---

## Phase 2：运行时层

**对应 Design §4**  
**依赖：** Phase 1 全部 Stage 完成  
**TDD 策略：** 先在 `MonitorSessionRuntimeTest` 新增测试用例（此时用例编译通过但失败），再实现功能使其通过。

### Stage 2-A：修改 `connectTunnelSocket` 签名，赋值/清空 `tunnelSession`

**修改文件：**

1. `app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt`
   - **选定方案：将 `state.copy(tunnelSession = ...)` 赋值内联到 `connectTunnelSocket` 内部**，同时将返回类型改为 `Pair<TunnelSessionDto, TunnelConnection>?`，以便调用点可在 Stage 2-B 中读取 session 信息用于事件消息构造（如 `"Session created: ${session.tunnelId}"`）
   - 函数内部：`createTunnel` 成功后：1) `state = state.copy(tunnelSession = session)`；2) 返回 `Pair(session, connection)`
   - 失败路径（`onFailure`）：已有错误处理保持不变，返回 `null`
   - 调用点位于 `connectTunnel()` 函数体内第 128 行（`val tunnel = connectTunnelSocket(baseUrl) ?: return`）：改为 `val (session, tunnel) = connectTunnelSocket(baseUrl) ?: return`（`session` 变量供 Stage 2-B 使用，此 Stage 可暂时用 `_` 忽略）
   - 调用点位于 `runTunnelSession()` 函数体内第 575 行（`val nextTunnel = connectTunnelSocket(baseUrl) ?: return`）：同样解构，`session` 变量供 Stage 2-B 使用
   - `stopSession()`（第 751 行）：在 `deleteTunnel` 调用之后，追加 `state = state.copy(tunnelSession = null)`
   - `runTunnelSession()` 正常退出（第 544–551 行）：在 `TunnelDiagnostics()` 清空的 `state.copy` 中同步加入 `tunnelSession = null`
   - 改动量：约 20 行

2. `app/src/test/java/com/example/androidmotty/usb/MonitorSessionRuntimeTest.kt`（先写）  
   新增测试用例：
   - `` `tunnel session is populated in state after connect` ``：连接成功后 `runtime.state.tunnelSession` 不为 null，`tunnelId` 与 `RecordingMottyApi` 返回值一致
   - `` `tunnel session is cleared in state after disconnect` ``：`disconnectAndAwait()` 后 `runtime.state.tunnelSession` 为 null
   - 改动量：约 35 行

**注意：** `RecordingMottyApi` 定义于 `MonitorSessionRuntimeTest.kt` 第 1006 行，其 `createTunnel()` 的三字段补充已在 Stage 1-A 完成，此处无需重复修改。

**验收标准：**
- 连接成功后 `state.tunnelSession` 与 `createTunnel` 返回的 DTO 一致
- `disconnectAndAwait()` 后 `state.tunnelSession == null`
- `runTunnelSession` 正常退出（非重连退出）后 `state.tunnelSession == null`

---

### Stage 2-B：新增 `appendTunnelEvent()`，实现生命周期事件发射

**修改文件：**

1. `app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt`  
   新增私有辅助函数 `appendTunnelEvent(level: TunnelEventEntry.Level, message: String)`：
   ```kotlin
   private fun appendTunnelEvent(level: TunnelEventEntry.Level, message: String) {
       val entry = TunnelEventEntry(tsMs = System.currentTimeMillis(), level = level, message = message)
       val current = state.tunnelDiagnostics.events
       val updated = if (current.size >= 200) current.drop(1) + entry else current + entry
       state = state.copy(
           tunnelDiagnostics = state.tunnelDiagnostics.copy(events = updated)
       )
   }
   ```
   新增公开函数 `fun clearTunnelEvents()`：
   ```kotlin
   fun clearTunnelEvents() {
       state = state.copy(tunnelDiagnostics = state.tunnelDiagnostics.copy(events = emptyList()))
   }
   ```

   在以下生命周期节点调用 `appendTunnelEvent()`，替换 Phase 1 中被临时删除的字段赋值：

   | 位置 | 触发点 | Level | 消息 |
   |------|-------|-------|------|
   | `connectTunnel()` 初始化 | 原 `TunnelDiagnostics(lastEvent = "Opening tunnel session")` 处 | INFO | `"Opening tunnel session"` |
   | `connectTunnelSocket()` 成功 | `activeTunnelId = session.tunnelId` 之后 | INFO | `"Session created: ${session.tunnelId}"` |
   | `connectTunnel()` 连接完成 | 原 `lastEvent = "Tunnel session created"` 处 | INFO | `"Tunnel session created"` |
   | `bridgeTunnel()` 入口 | 原 `lastEvent = "Tunnel bridge active"` 处 | INFO | `"Tunnel bridge active"` |
   | `TunnelEvent.Opened` 处理 | 原 `lastEvent = "WebSocket opened"` 处 | INFO | `"Tunnel connected"` |
   | `TunnelEvent.Closed` 处理 | 原 `lastEvent = "WebSocket closed (…)"` 处 | INFO | `"Tunnel closed (↓${inbound}B ↑${outbound}B)"` |
   | `TunnelEvent.Failure` 处理 | 原 `lastEvent = "WebSocket failure"` 处 | ERROR | `"Tunnel error: ${event.throwable.message}"` |
   | `runTunnelSession` 进入重连分支 | 原 `lastEvent = "Tunnel bridge failed"` 处（getOrElse） | WARN | `"Reconnecting tunnel..."` |
   | `connectTunnelSocket` 失败 | 原 `lastEvent = "Tunnel connect failed"` 处 | ERROR | `"Tunnel connect failed: ${error.message}"` |
   | `runTunnelSession` 重连成功 | 原 `lastEvent = "Tunnel reconnected"` 处 | INFO | `"Tunnel reconnected"` |
   | `stopSession()` 中 | `deleteTunnel` 调用前 | INFO | `"Session released"` |
   | `recordTunnelError` | 原 `lastEvent = "Tunnel send rejected"` 处 | ERROR | `"Tunnel send rejected: ${message}"` |
   | `bridgeTunnel` serialJob 失败 | 原 `lastEvent = "Serial bridge failed"` 处 | ERROR | `"Serial bridge failed: ${error.message}"` |

   **注意：`recordTunnelOutbound` 和 `recordTunnelInbound` 不追加到事件列表。** 这两个函数逐帧调用（每次 serial 读/写都触发），若改为追加事件，大量数据传输时会在数秒内将 200 条容量消耗殆尽，导致生命周期事件（连接、断开、错误）被推出历史。这两个函数只保留帧数/字节数计数的 `state.copy`，移除 `lastEvent` 赋值即可（不替换为 `appendTunnelEvent`）。

   改动量：约 45 行（新增 2 个函数约 15 行 + 各调用点替换约 30 行）

2. `app/src/test/java/com/example/androidmotty/usb/MonitorSessionRuntimeTest.kt`（先写）  
   新增测试用例（在实现前写，预期失败，实现后通过）：
   - `` `tunnel events record lifecycle transitions` ``：`connectTunnel()` 后 `events` 非空，包含 INFO 事件且 `message` 含 `"connected"` 或 `"created"`
   - `` `tunnel failure appends error event` ``：`TunnelEvent.Failure` 触发后 `events.last().level == ERROR` 且 `message` 含错误文字
   - `` `events list drops oldest entry when capacity exceeds 200` ``：向 `events` 追加 201 条后 `events.size == 200`，最旧的条目被丢弃（可通过 `appendTunnelEvent` 直接多次调用运行时来测试，或封装成单独的 state 操作单元测试）
   - `` `clearTunnelEvents empties the events list` ``：`clearTunnelEvents()` 后 `events.isEmpty()`
   - 修复 Stage 1-C 中标注 `TODO(Phase2)` 的断言：将第 119 行断言改为 `assertEquals("Tunnel -> serial 10 B", runtime.state.tunnelDiagnostics.events.last { it.level == TunnelEventEntry.Level.INFO }.message)`；第 120 行（原 `lastError == null`）可移除或改为验证无 ERROR 事件；第 209 行改为 `assertEquals(TunnelEventEntry.Level.ERROR, runtime.state.tunnelDiagnostics.events.last().level)` 且 `message` 包含 `"ws stalled"` 或 `"Tunnel error"`；第 210 行类似
   **注意（Stage 1-C 断言修复策略）：** Stage 1-C 将四处 `lastEvent`/`lastError` 断言临时改为 `events.isEmpty()`（因彼时尚无追加逻辑）。Stage 2-B 实现追加逻辑后，这四处断言必须在本 Stage 更新为正确的 `events` 检查，否则 `events.isEmpty()` 断言在实现后反而失败。统一选择**先改为 `events.isEmpty()` 临时通过 Phase 1，再在 Stage 2-B 内更新为最终断言**，两步修改均包含在 Stage 1-C 和 Stage 2-B 各自的 commit 中。
   - 改动量：约 55 行

**验收标准：**
- 连接成功后 `events` 包含 `level=INFO`、`message` 含 `"connected"` 的条目
- `TunnelEvent.Failure` 后 `events` 最新条目为 `level=ERROR`
- 201 次追加后 `events.size == 200`
- `clearTunnelEvents()` 后 `events.isEmpty()`
- `recordTunnelInbound` 后 `events` 中**不含**字节传输条目（字节帧不追加事件，验收第 119 行需改为检查生命周期事件，详见审查意见）
- `TunnelEvent.Failure` 后最新事件为 ERROR，消息含原 `lastError` 字符串（回归验收第 209–210 行）

---

### Stage 2-C：信号帧追加事件

**修改文件：**

1. `app/src/main/java/com/example/androidmotty/usb/MonitorSessionRuntime.kt`  
   在 `bridgeTunnel()` 的 `eventsJob` 中，`is TunnelEvent.SignalReceived ->` 分支追加事件日志：
   ```kotlin
   is TunnelEvent.SignalReceived -> {
       connection.setControlLines(
           dataTerminalReady = event.dataTerminalReady,
           requestToSend = event.requestToSend
       )
       appendTunnelEvent(
           TunnelEventEntry.Level.INFO,
           "DTR=${if (event.dataTerminalReady) 1 else 0} RTS=${if (event.requestToSend) 1 else 0}"
       )
   }
   ```
   改动量：约 5 行

2. `app/src/test/java/com/example/androidmotty/usb/MonitorSessionRuntimeTest.kt`（先写）  
   新增测试用例：
   - `` `signal frame from tunnel appends DTR RTS event to events list` ``：发送 `TunnelEvent.SignalReceived(dataTerminalReady = false, requestToSend = true)` 后，`events` 中存在 `level=INFO`、`message == "DTR=0 RTS=1"` 的条目
   - 改动量：约 20 行

**验收标准：**
- `TunnelEvent.SignalReceived` 触发后 `events` 追加一条 `"DTR=x RTS=y"` 格式的 INFO 事件
- 现有信号帧测试（`setControlLines` 调用验证）仍然通过

---

**Phase 2 总改动量估计：**  
Stage 2-A（~55 行）+ Stage 2-B（~100 行）+ Stage 2-C（~25 行）≈ 180 行，低于 500 行上限。

**Phase 2 验收标准：**
- `./gradlew :app:testDebugUnitTest` 全部通过，包括所有新增用例
- `state.tunnelSession` 在连接后填充、断开后清空
- `state.tunnelDiagnostics.events` 在各生命周期节点正确追加
- 信号帧追加 DTR/RTS INFO 事件
- `clearTunnelEvents()` 可清空列表
- 200 条 FIFO 上限生效

---

## Phase 3：UI 层

**对应 Design §5、§6**  
**依赖：** Phase 2 全部 Stage 完成  
**TDD 策略：** 本 Phase 主要涉及 Compose UI，以 Compose Preview 和人工验证为主。如有 Compose 单元测试框架，可补充基础 UI 测试；否则以 Preview 覆盖各分支。

### Stage 3-A：`TunnelInfoPanel` composable

**修改文件：**

1. `app/src/main/java/com/example/androidmotty/app/task/TaskPages.kt`  
   新增私有 composable `TunnelInfoPanel(tunnelSession: TunnelSessionDto?, modifier: Modifier = Modifier)`：
   - 当 `tunnelSession == null` 时不渲染（early return / `if (tunnelSession == null) return`）
   - 折叠状态用 `rememberSaveable { mutableStateOf(false) }` 维护（`false` = 折叠）。**设计决策：** 折叠状态不随 `tunnelSession` 变化重置——用户展开面板后断开再重连，面板保持之前的展开状态，这是有意行为（避免操作被打断）。若需要重置，可改为 `key = tunnelSession?.tunnelId` 的 `remember`，但此行为变化不在本 proposal 范围内
   - 折叠时：标题行显示 `slavePath`（若空则显示 `tunnelId` 前 8 位），右侧展开箭头，整行 clickable
   - 展开时：标题行加 `[Copy All]` 按钮；正文展示 5 个字段行（Tunnel ID、Link Path、Slave Path、Created、State）
   - `Created` 格式：将 `createdAt` (Double，Unix 秒) 转为本地时区 `yyyy-MM-dd HH:mm:ss`（使用 `SimpleDateFormat` 或 `java.time.LocalDateTime`）
   - `[Copy All]`：通过 `LocalClipboardManager.current.setText(AnnotatedString(...))` 静默复制，格式与 proposal 一致
   - 需要 import：`com.example.androidmotty.data.api.TunnelSessionDto`
   - 改动量：约 80 行

   在内层 `TunnelTaskPage`（有 `selectedDeviceId` 参数的重载）的 `TaskPageFrame` 内容块中，在 `EndpointContextPanel` 之后、`TunnelStatusPanel` 之前插入：
   ```kotlin
   TunnelInfoPanel(
       tunnelSession = tunnelSession,
       modifier = Modifier.testTag("tunnel_info_panel")
   )
   ```
   改动量：约 5 行

2. 外层 `TunnelTaskPage` 重载（无 `selectedDeviceId` 参数）：
   新增参数 `tunnelSession: TunnelSessionDto? = null`，透传给内层重载。  
   改动量：约 4 行

**验收标准：**
- `tunnelSession == null` 时，`TunnelInfoPanel` 不渲染（`tunnel_info_panel` tag 不存在）
- `tunnelSession != null` 时，折叠状态显示 `slavePath`；点击展开后显示所有字段
- `[Copy All]` 仅在展开状态下可见
- `createdAt = 0.0` 时 `Created` 显示 `"1970-01-01 ..."` 等合理默认值（无崩溃）

---

### Stage 3-B：重建 `TunnelStatusPanel`（Event Log）

**修改文件：**

1. `app/src/main/java/com/example/androidmotty/app/task/TaskPages.kt`  
   重写私有 composable `TunnelStatusPanel`，参数由 `tunnelDiagnostics: TunnelDiagnostics` 扩展为同时接收事件列表和清空回调：

   函数签名变更为：
   ```kotlin
   private fun TunnelStatusPanel(
       tunnelDiagnostics: TunnelDiagnostics,
       onClearTunnelEvents: () -> Unit = {},
       modifier: Modifier = Modifier
   )
   ```

   内容结构：
   - 保留现有 `MetricRow`（帧计数行）
   - 将原 `StatusLine(text = tunnelDiagnostics.lastEvent ?: "No tunnel activity yet")` 和 `StatusLine(text = tunnelDiagnostics.lastError ?: "No tunnel error")` **替换**为事件日志区域：
     - 顶部操作行：`"Events"` 标签，右侧 `[Copy]` 和 `[Clear]` 按钮
     - 事件列表：`LazyColumn`（`heightIn(max = 200.dp)`），`rememberLazyListState()`
     - 空列表时：`"No tunnel activity yet"` 占位文字
     - 非空时：每条渲染时间戳（`HH:mm:ss`）+ 消息，ERROR 条目用 `MaterialTheme.colorScheme.error` 着色，WARN 用 `onSurfaceVariant`，INFO 用默认色
     - 字体：`FontFamily.Monospace`，`12.sp`
     - 新事件追加后自动滚动：`LaunchedEffect(events.size) { if (events.isNotEmpty()) listState.animateScrollToItem(events.size - 1) }`
   - `[Copy]` 将可见事件格式化为 `[HH:mm:ss] MESSAGE` 或 `[HH:mm:ss] ERROR MESSAGE` 每行一条，通过 `LocalClipboardManager` 静默复制
   - `[Clear]` 调用 `onClearTunnelEvents()`

   改动量：约 70 行（删除旧实现约 10 行，新增约 80 行，净增约 70 行）

2. 内层 `TunnelTaskPage` 调用点更新，传入 `onClearTunnelEvents`：
   ```kotlin
   TunnelStatusPanel(
       tunnelDiagnostics = tunnelDiagnostics,
       onClearTunnelEvents = onClearTunnelEvents,
       modifier = Modifier.testTag("tunnel_status_panel")
   )
   ```
   改动量：约 3 行

3. 内层 `TunnelTaskPage` 参数列表新增 `onClearTunnelEvents: () -> Unit = {}`  
   外层 `TunnelTaskPage` 同步新增并透传  
   改动量：约 6 行

**验收标准：**
- 事件列表为空时显示 `"No tunnel activity yet"`
- 有事件时每条渲染时间戳 + 消息
- ERROR 条目颜色不同于 INFO
- `[Clear]` 触发后事件列表清空
- 新事件追加后自动滚动到底部
- `[Copy]` 生成带 `[HH:mm:ss]` 前缀的纯文本

---

### Stage 3-C：`AppShell.kt` 注入参数，更新原型数据

**修改文件：**

1. `app/src/main/java/com/example/androidmotty/app/shell/AppShell.kt`  
   在 `composable(AppDestination.Tunnel.route)` 的 `TunnelTaskPage` 调用处新增两个参数：
   ```kotlin
   tunnelSession = tunnelState.tunnelSession,
   onClearTunnelEvents = { runtime.clearTunnelEvents() },
   ```
   当 `debugLaunchRequest.tunnelReviewState == ScreenReviewState.Prototype` 时，`onClearTunnelEvents = {}`（禁止清空原型数据）。  
   改动量：约 5 行

   更新 `prototypeTunnelReviewState()` 中的 `TunnelDiagnostics` 构造（Phase 1 Stage 1-B 已改为 `events = emptyList()`），在此补充有意义的原型事件列表：
   ```kotlin
   tunnelDiagnostics = TunnelDiagnostics(
       inboundFrames = 4,
       inboundBytes = 128,
       outboundFrames = 3,
       outboundBytes = 96,
       events = listOf(
           TunnelEventEntry(tsMs = System.currentTimeMillis() - 60_000, level = TunnelEventEntry.Level.INFO, message = "Session created: abc123def456"),
           TunnelEventEntry(tsMs = System.currentTimeMillis() - 59_000, level = TunnelEventEntry.Level.INFO, message = "Tunnel connected"),
           TunnelEventEntry(tsMs = System.currentTimeMillis() - 58_000, level = TunnelEventEntry.Level.INFO, message = "DTR=1 RTS=0"),
           TunnelEventEntry(tsMs = System.currentTimeMillis() - 30_000, level = TunnelEventEntry.Level.WARN, message = "Reconnecting tunnel..."),
           TunnelEventEntry(tsMs = System.currentTimeMillis() - 29_000, level = TunnelEventEntry.Level.ERROR, message = "Tunnel error: timeout")
       )
   )
   ```
   改动量：约 15 行

   同时为 `prototypeTunnelReviewState()` 补充 `tunnelSession`，以使 `TunnelInfoPanel` 在 Prototype 模式下有数据可展示：
   ```kotlin
   tunnelSession = TunnelSessionDto(
       tunnelId = "abc123def456",
       wsUrl = "/tunnel/abc123def456",
       state = "active",
       linkPath = "tunnels/abc123def456/tty",
       slavePath = "/dev/pts/5",
       createdAt = (System.currentTimeMillis() / 1000.0) - 60.0
   )
   ```
   需要在 `AppShell.kt` 顶部 import `com.example.androidmotty.data.api.TunnelSessionDto` 和 `com.example.androidmotty.usb.TunnelEventEntry`。  
   改动量：约 20 行

**验收标准：**
- Runtime 模式：`TunnelInfoPanel` 和 Event Log 从 `runtimeState` 正确读取数据
- Prototype 模式：`TunnelInfoPanel` 展示 `/dev/pts/5` 占位数据；Event Log 展示 5 条原型事件，颜色正确
- `[Clear]` 在 Runtime 模式下调用 `runtime.clearTunnelEvents()`

---

**Phase 3 总改动量估计：**  
Stage 3-A（~90 行）+ Stage 3-B（~80 行）+ Stage 3-C（~40 行）≈ 210 行，低于 500 行上限。

**Phase 3 验收标准：**
- `TunnelInfoPanel` 在 `tunnelSession == null` 时不渲染，在 `tunnelSession != null` 时折叠展开正常
- Event Log 渲染正确，包括空列表占位、颜色区分、自动滚动
- Prototype 模式展示有意义的预设数据
- `./gradlew :app:testDebugUnitTest` 全部通过

---

## 文件变更汇总

| 文件 | 所在 Phase/Stage | 改动类型 |
|------|----------------|---------|
| `data/api/TunnelSessionDto.kt` | Phase 1 / 1-A | 新增 3 个字段 |
| `data/api/MottyApiParser.kt` | Phase 1 / 1-A | 补充 3 个字段解析 |
| `data/api/MottyApiParserTest.kt` | Phase 1 / 1-A | 更新断言 + 新增降级测试 |
| `usb/UsbSerialModels.kt` | Phase 1 / 1-B | 新增 `TunnelEventEntry`；重构 `TunnelDiagnostics`；`MonitorSessionState` 新增字段 |
| `usb/MonitorSessionRuntime.kt` | Phase 1 / 1-B + Phase 2 | 移除旧字段引用；修改签名；新增 `appendTunnelEvent`/`clearTunnelEvents`；各节点追加事件 |
| `app/shell/AppShell.kt` | Phase 1 / 1-B + Phase 3 / 3-C | 移除旧字段引用；注入新参数；更新原型数据 |
| `app/debug/DebugDiagnostics.kt` | Phase 1 / 1-B | 移除 `lastEvent`/`lastError` 参数和字段 |
| `usb/MonitorSessionRuntimeTest.kt` | Phase 1 / 1-C + Phase 2 | 修复旧断言；新增事件相关测试用例 |
| `app/task/TaskPages.kt` | Phase 1 / 1-B（临时占位）+ Phase 3 / 3-A、3-B | Phase 1-B 临时替换 `TunnelStatusPanel` 的 `lastEvent`/`lastError` 引用；Phase 3 新增 `TunnelInfoPanel`；重建 `TunnelStatusPanel`；参数列表扩展 |

---

## 测试策略

### 单元测试（TDD）

所有 Phase 1 和 Phase 2 的改动遵循 **TDD 顺序**：先写/修改测试，再实现，再验证测试通过。

**`MottyApiParserTest.kt` 需覆盖：**
- 完整 JSON 响应解析三个新字段
- 字段缺失时降级行为

**`MonitorSessionRuntimeTest.kt` 需覆盖：**
- 现有 4 处断言更新（Phase 1 Stage 1-C → Phase 2 Stage 2-B 补全）
- `tunnelSession` 连接后填充、断开后清空
- 生命周期各节点追加正确 level/message 的事件
- `TunnelEvent.SignalReceived` 追加 `"DTR=x RTS=y"` INFO 事件
- 200 条 FIFO 上限
- `clearTunnelEvents()` 清空

### UI 验证（Preview）

Phase 3 在 `TaskPages.kt` 新增 Compose Preview 函数：

- `TunnelInfoPanelPreview_Null`：`tunnelSession = null` 时空渲染验证
- `TunnelInfoPanelPreview_Collapsed`：有数据时折叠状态
- `TunnelInfoPanelPreview_Expanded`：有数据时展开状态
- `TunnelStatusPanelPreview_Empty`：事件列表为空
- `TunnelStatusPanelPreview_WithEvents`：含 INFO/WARN/ERROR 混合事件

---

## 风险与注意事项

1. **Stage 1-B 是最复杂的单一 Stage**（约 70 行跨 5 个文件），必须在一次 commit 内完成（保证编译不中断）。建议按以下顺序处理：先改 `UsbSerialModels.kt`，再改 `DebugDiagnostics.kt`，再改 `AppShell.kt`，再改 `TaskPages.kt`（临时占位），最后改 `MonitorSessionRuntime.kt` 中的引用点。

2. **`RecordingMottyApi` 的 `TunnelSessionDto` 三字段补充** 已前移至 Stage 1-A 处理（`RecordingMottyApi` 位于 `MonitorSessionRuntimeTest.kt` 第 1006 行），Stage 2-A 无需重复修改。

3. **`connectTunnelSocket` 签名变更**：调用点包含 `connectTunnel()`（第 128 行）和 `runTunnelSession()` 中的重连路径（第 575 行），两处均需同步修改解构方式；否则会产生类型不匹配编译错误。

4. **`TunnelEvent.Closed` 的 `↓/↑` 字节数**：proposal 示例消息为 `"Tunnel closed (↓1234B ↑567B)"`，实现时需从 `state.tunnelDiagnostics` 读取当前帧字节数，注意此时 state 尚未更新，读取顺序正确。

5. **`SimpleDateFormat` 线程安全**：`TunnelInfoPanel` 和 `TunnelStatusPanel` 中时间格式化仅在 Compose 主线程执行，`SimpleDateFormat` 实例在 `remember {}` 中创建，无线程安全问题。

6. **`LazyColumn` 自动滚动**：`animateScrollToItem` 需在 coroutine 上下文中调用，`LaunchedEffect` 已提供正确的 scope，`events.size == 0` 时跳过调用（`if (events.isNotEmpty())`）。

---

## 审查意见

**审查日期：** 2026-05-07  
**审查结论：** 发现 7 处问题，其中 5 处已在本文档中直接修正，2 处补充了设计决策说明。

---

### 问题 1（已修正）：`TunnelStatusPanel` 是第 5 个 Stage 1-B 编译失败点

**原文：** Stage 1-B "注意" 列出 4 处编译错误来源，遗漏了 `TaskPages.kt` 中 `TunnelStatusPanel`（第 708–709 行）对 `tunnelDiagnostics.lastEvent`/`tunnelDiagnostics.lastError` 的直接引用。

**实际代码：**
```kotlin
StatusLine(text = tunnelDiagnostics.lastEvent ?: "No tunnel activity yet")
StatusLine(text = tunnelDiagnostics.lastError ?: "No tunnel error")
```

移除 `TunnelDiagnostics.lastEvent`/`lastError` 字段后，这两行立即编译失败。必须在 Stage 1-B 内一并处理（临时替换为占位文字，Phase 3 Stage 3-B 重建为事件列表）。

**修正：** Stage 1-B "注意"列表补充第 5 条；涉及文件表格更新 `TaskPages.kt` 条目；Stage 1-B 总改动量从约 65 行更新为约 70 行。

---

### 问题 2（已修正）：`RecordingMottyApi` 编译断裂被错误延迟到 Stage 2-A

**原文：** Stage 1-A 修改 `TunnelSessionDto.kt` 新增三字段后，风险条目 2 称"需在 Phase 2 Stage 2-A 中更新 `RecordingMottyApi`"。

**实际代码（`MonitorSessionRuntimeTest.kt` 第 1016 行）：**
```kotlin
return TunnelSessionDto(tunnelId = id, wsUrl = "/tunnel/$id", state = "created")
```
`TunnelSessionDto` 新增三个无默认值的必填字段后，该构造调用在 Stage 1-A commit 之后立即编译失败，无法等到 Stage 2-A 再修复。

**修正：** 将 `RecordingMottyApi.createTunnel()` 的三字段补充（`linkPath = ""`、`slavePath = ""`、`createdAt = 0.0`）前移至 Stage 1-A，同一 commit 完成。Stage 2-A 注意条目更新为确认位置已知、无需重复操作。

---

### 问题 3（已修正）：`connectTunnelSocket` 签名变更描述存在歧义

**原文：** Proposal Section 4 和 Plan Stage 2-A 同时提到"将赋值内联到函数内部"和"返回 `Pair<TunnelSessionDto, TunnelConnection>?`"，两种方案并列，未明确选择哪种。

**问题：** 若仅内联赋值不改返回类型，Stage 2-B 中调用点（`connectTunnel()`、重连路径）无法在本地变量中拿到 `session` 对象来构造 `"Session created: ${session.tunnelId}"` 等事件消息。

**修正：** 明确选定方案为**两者结合**：函数内部内联 `state = state.copy(tunnelSession = session)`，同时将返回类型改为 `Pair<TunnelSessionDto, TunnelConnection>?`，调用点解构后 `session` 变量供 Stage 2-B 使用（当前 Stage 2-A 可用 `_` 占位）。

---

### 问题 4（已修正）：字节帧逐帧追加事件会破坏事件日志的信号价值

**原文：** Stage 2-B 触发点表格包含 `recordTunnelOutbound`/`recordTunnelInbound` 两行，将每个字节帧（每次 serial 读写）都追加为 INFO 事件。

**问题：** 这两个函数逐帧调用。esptool 烧录期间数据传输量可达数百 KB，每帧追加一条事件会在数秒内耗尽 200 条容量上限，将连接建立、断开、错误等生命周期事件完全推出历史。Proposal 原文也未要求字节帧追加事件（原文字节帧仅更新帧计数/字节数）。

**修正：** 从 Stage 2-B 触发点表格移除 `recordTunnelOutbound`/`recordTunnelInbound` 两行，明确说明这两个函数只保留帧数/字节数计数更新，不追加 `appendTunnelEvent`。Stage 2-B 验收标准对应修改（原"第 119 行回归验收"改为说明字节帧不产生事件）。

---

### 问题 5（已修正）：Stage 1-C 的 TODO 断言策略与 Stage 2-B 的衔接不明确

**原文：** Stage 1-C 写"暂时改为断言 `events.isEmpty()`，或直接注释掉并标注 TODO(Phase2)"，未统一选择，且未说明 Stage 2-B 内需再次修改这些断言。

**问题：** 若 Stage 1-C 改为 `events.isEmpty()`，Stage 2-B 实现追加逻辑后该断言立即反向失败。Stage 2-B 的描述虽提到"修复 Stage 1-C 中标注 TODO(Phase2) 的断言"，但未明确这两次修改的责任归属（Stage 1-C 负责临时改，Stage 2-B 负责最终改）。

**修正：** 明确统一策略：Stage 1-C 改为 `events.isEmpty()`（临时通过编译，Phase 1 验收可过）；Stage 2-B 在同一 commit 内将其更新为最终的 `events` 内容检查断言。两步均在各自 Stage 的描述中明确列出。

---

### 问题 6（补充说明）：`rememberSaveable` 折叠状态不随 session 重置——设计决策未明确

**原文：** Proposal 和 Plan 均使用 `rememberSaveable { mutableStateOf(false) }` 但未说明 `tunnelSession` 变化（null → 新对象）时折叠状态的预期行为。

**分析：** 使用 `rememberSaveable` 的 `Boolean` 状态会在 Activity 重建时恢复，但不会随 `tunnelSession` 的 null→非null 切换重置。用户展开面板后断开再重连，面板保持展开状态。

**结论：** 此行为有意义（避免用户操作被断连打断），但需要明确说明是设计决策而非遗漏。**修正：** 在 Stage 3-A 折叠状态描述处补充说明设计决策及若要重置的替代方案（`key = tunnelSession?.tunnelId` 的 `remember`）。

---

### 问题 7（补充说明）：`connectTunnel()` 调用点行号描述存在歧义

**原文：** Stage 2-A 写"调用点 `connectTunnel()`（第 128 行）"。

**实际：** 第 128 行是 `connectTunnel()` 函数体内的 `val tunnel = connectTunnelSocket(baseUrl) ?: return` 这一行，即 `connectTunnelSocket` 的调用语句，不是 `connectTunnel` 函数的定义行。表述容易被误读为"第 128 行是 `connectTunnel()` 函数签名"。

**修正：** 描述改为"调用点位于 `connectTunnel()` 函数体内第 128 行（`val tunnel = connectTunnelSocket(baseUrl) ?: return`）"，明确指出是函数体内的调用语句，不是函数定义。
