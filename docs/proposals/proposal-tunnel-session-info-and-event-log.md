# Proposal: Tunnel Session Info Panel and Event Log

**状态：** Draft  
**日期：** 2026-05-07  
**范围：** Tunnel 页面新增会话信息面板和事件日志，两处均提供一键复制文本功能  
**相关文档：** `docs/proposals/proposal-tunnel-flash-prototype-fidelity.md`、`docs/plans/007-tunnel-flash-prototype-fidelity.md`、`docs/references/server-api.md`

---

## 背景

Motty 浏览器前端的 Tunnel 页面已具备两个信息区域，AndroidMotty 目前均未实现：

**Tunnel 信息面板（Session Meta）**：浏览器在建立隧道后展示来自 `POST /api/tunnels` 响应的会话元数据——Tunnel ID、Link Path、Slave Path、创建时间、State。这些字段是服务端 PTY 会话的唯一标识，在调试断连、定位进程、向服务端管理员报告问题时均有实用价值。

**Tunnel 事件日志（Event Log）**：浏览器在 Tunnel 页面维护一个可滚动的客户端事件列表，记录 WebSocket 连接/断开、错误、DTR/RTS 信号变化等时序事件。AndroidMotty 目前仅在 `TunnelDiagnostics` 保留 `lastEvent` 和 `lastError` 两个最新字符串，无历史记录，无法追溯。

与此同时，`TunnelSessionDto` 目前只解析了响应的三个字段（`tunnel_id`、`ws_url`、`state`），`link_path`、`slave_path`、`created_at` 在 JSON 中存在但未被捕获。

当前 branch（`test/e7bac4f-esp32-wrover-b`）已完成 `POST /api/tunnels` 和 `DELETE /api/tunnels/{id}` 的接入，本 proposal 在此基础上补充这两块信息展示。

---

## Goals

主要目标：

1. 在 Tunnel 页面新增 **Session Info 面板**，展示 Tunnel ID、Link Path、Slave Path、Created At、State
2. 在 Tunnel 页面新增可滚动的 **Event Log 面板**，替换当前 `TunnelStatusPanel` 中的两行静态状态文字
3. Session Info 面板每个字段提供**单字段复制**入口；面板整体提供**一键复制全部**，输出格式化纯文本
4. Event Log 面板提供**一键复制全部**，将可见事件输出为带时间戳的纯文本；并提供 **Clear** 清空按钮
5. 扩展 `TunnelSessionDto` 解析 `link_path`、`slave_path`、`created_at`

非目标：

- 不轮询 `GET /api/tunnels/{id}/events`（服务端事件历史），仅维护客户端产生的事件
- 不实现 Lock 管理（`POST/DELETE /api/tunnels/{id}/lock`），保留为独立 proposal
- 不改变已有的帧计数 MetricRow 展示
- 不引入 Snackbar/Toast 基础设施（复制操作静默执行，与浏览器前端行为一致）

---

## Design

### 1. 扩展 `TunnelSessionDto`

在 `data/api/TunnelSessionDto.kt` 中补充三个字段：

```kotlin
data class TunnelSessionDto(
    val tunnelId: String,
    val wsUrl: String,
    val state: String,
    val linkPath: String,      // 新增：服务端 PTY 符号链接路径
    val slavePath: String,     // 新增：实际 PTY 设备路径（/dev/pts/N）
    val createdAt: Double      // 新增：Unix timestamp（秒，double）
)
```

在 `MottyApiParser.parseTunnelSession()` 中补充解析，缺失字段降级为合理默认值：

```kotlin
TunnelSessionDto(
    tunnelId = obj.getString("tunnel_id"),
    wsUrl    = obj.getString("ws_url"),
    state    = obj.getString("state"),
    linkPath  = obj.optString("link_path", ""),
    slavePath = obj.optString("slave_path", ""),
    createdAt = obj.optDouble("created_at", 0.0)
)
```

### 2. 新增 `TunnelEventEntry` 和扩展 `TunnelDiagnostics`

在 `UsbSerialModels.kt` 中新增事件条目类型，并修改 `TunnelDiagnostics`：

```kotlin
data class TunnelEventEntry(
    val tsMs: Long,
    val level: Level,
    val message: String
) {
    enum class Level { INFO, WARN, ERROR }
}

data class TunnelDiagnostics(
    val inboundFrames: Int = 0,
    val inboundBytes: Long = 0,
    val outboundFrames: Int = 0,
    val outboundBytes: Long = 0,
    val events: List<TunnelEventEntry> = emptyList()   // 替换 lastEvent / lastError
)
```

`lastEvent` 和 `lastError` 字段移除；现有引用点（`MonitorSessionRuntime` 中约 5 处）改为向 `events` 列表追加条目。

事件列表上限 200 条，超出时从头部丢弃（FIFO），与浏览器前端 debug channel 容量一致。

### 3. 扩展 `MonitorSessionState`

在 `MonitorSessionState` 中新增 session info 字段：

```kotlin
data class MonitorSessionState(
    // ...现有字段...
    val tunnelSession: TunnelSessionDto? = null,   // 新增：隧道建立后持有，断开后清空
    val tunnelDiagnostics: TunnelDiagnostics = TunnelDiagnostics(),
    val serialDiagnostics: SerialDiagnostics = SerialDiagnostics()
)
```

### 4. `MonitorSessionRuntime` 事件发射

**Session 生命周期事件**（在 `connectTunnelSocket` 和断连路径）：

| 触发点 | 事件 level | 消息示例 |
|--------|-----------|---------|
| `createTunnel` 成功，`activeTunnelId` 赋值 | INFO | `"Session created: abc123def456"` |
| WebSocket open（`TunnelEvent.OPEN`） | INFO | `"Tunnel connected"` |
| WebSocket close 正常 | INFO | `"Tunnel closed (↓1234B ↑567B)"` |
| WebSocket close 异常（`lastError`） | ERROR | `"Tunnel error: <message>"` |
| 进入 `ReconnectingTunnel` 状态 | WARN | `"Reconnecting tunnel..."` |
| `deleteTunnel` 调用 | INFO | `"Session released"` |

**信号事件**（解析 `TunnelEvent.SIGNAL`，即 WS `0x01` 帧）：

```kotlin
// MonitorSessionRuntime.bridgeTunnel() 中处理 TunnelEvent.Signal:
val signalMsg = "DTR=${if (dtr) 1 else 0} RTS=${if (rts) 1 else 0}"
appendTunnelEvent(TunnelEventEntry.Level.INFO, signalMsg)
```

**`appendTunnelEvent` 辅助函数**（`MonitorSessionRuntime` 私有方法）：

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

`tunnelSession` 的赋值和清空：

```kotlin
// connectTunnelSocket 成功后：
state = state.copy(tunnelSession = session)   // session: TunnelSessionDto

// tearDownActiveSession 时：
state = state.copy(tunnelSession = null)
```

### 5. UI：`TunnelInfoPanel` composable

在 `TunnelTaskPage` 的 `TunnelStatusPanel` 之前插入，仅当 `tunnelSession != null` 时显示。

面板**缺省折叠**，折叠标题行显示 PTY 路径（`slavePath`，如 `/dev/pts/5`）和一个展开箭头；展开后显示完整字段列表和 Copy All 按钮：

```
折叠状态：
┌─────────────────────────────────────────┐
│ ▶ /dev/pts/5                            │
└─────────────────────────────────────────┘

展开状态：
┌─────────────────────────────────────────┐
│ ▼ /dev/pts/5                  [Copy All] │
│                                          │
│ Tunnel ID   abc123def456                 │
│ Link Path   tunnels/abc123…/tty          │
│ Slave Path  /dev/pts/5                   │
│ Created     2026-05-07 14:23:45          │
│ State       active                       │
└─────────────────────────────────────────┘
```

折叠状态用 `rememberSaveable { mutableStateOf(false) }` 维护，初始值为 `false`（折叠）。标题行整体可点击触发折叠/展开。

**复制行为：**
- `[Copy All]` 仅在展开状态下显示，复制如下纯文本：
  ```
  Tunnel ID:   abc123def456
  Link Path:   tunnels/abc123def456/tty
  Slave Path:  /dev/pts/5
  Created:     2026-05-07 14:23:45
  State:       active
  ```
- 复制通过 `LocalClipboardManager.current.setText(AnnotatedString(...))` 实现，静默执行无 Toast
- 不提供单字段 copy icon

`TunnelTaskPage` 需要透传 `tunnelSession: TunnelSessionDto?` 参数，通过 `AppShell` 从 `runtimeState.tunnelSession` 读取注入。

### 6. UI：重建 `TunnelStatusPanel`（Event Log）

将当前两行静态文字替换为可滚动事件列表，面板顶部增加操作行：

```
┌─────────────────────────────────────────┐
│ Tunnel Status                           │
│ In: 12/1234B   Out: 8/567B             │
├─────────────────────────────────────────┤
│ Events                   [Copy] [Clear] │
│ 14:23:45  Tunnel connected              │
│ 14:23:46  DTR=1 RTS=0                  │
│ 14:23:47  DTR=0 RTS=0                  │
│ 14:24:01  ⚠ Tunnel error: timeout      │
└─────────────────────────────────────────┘
```

实现要点：
- 事件列表用 `LazyColumn`（`heightIn(max = 200.dp)`）渲染，新事件追加后自动滚动到底部（`LaunchedEffect(events.size) { listState.animateScrollToItem(events.size - 1) }`）
- 空列表时显示"No tunnel activity yet"占位文字
- 事件文字使用 `FontFamily.Monospace`、`12.sp`
- ERROR 级别条目以 `MaterialTheme.colorScheme.error` 着色；WARN 用 `onSurfaceVariant`；INFO 用默认文字色
- 时间格式：`HH:mm:ss`（本地时区，`DateTimeFormatter` 或 `SimpleDateFormat`）

**[Copy All] 行为**：将可见事件格式化为纯文本复制，每行一条：

```
[14:23:45] Tunnel connected
[14:23:46] DTR=1 RTS=0
[14:23:47] DTR=0 RTS=0
[14:24:01] ERROR Tunnel error: timeout
```

**[Clear] 行为**：通过回调 `onClearTunnelEvents()` 触发 `MonitorSessionRuntime.clearTunnelEvents()`，将 `tunnelDiagnostics.events` 清空为 `emptyList()`。

---

## 受影响文件

| 文件 | 改动内容 |
|------|---------|
| `data/api/TunnelSessionDto.kt` | 新增 `linkPath`、`slavePath`、`createdAt` 字段 |
| `data/api/MottyApiParser.kt` | `parseTunnelSession()` 补充三字段解析 |
| `usb/UsbSerialModels.kt` | 新增 `TunnelEventEntry`；`TunnelDiagnostics` 以 `events` 替换 `lastEvent`/`lastError`；`MonitorSessionState` 新增 `tunnelSession` |
| `usb/MonitorSessionRuntime.kt` | 新增 `appendTunnelEvent()`、`clearTunnelEvents()`；生命周期节点发射事件；信号帧解析追加事件；`tunnelSession` 赋值/清空 |
| `app/task/TaskPages.kt` | `TunnelTaskPage` 新增 `tunnelSession` 和 `onClearTunnelEvents` 参数；插入 `TunnelInfoPanel`；重建 `TunnelStatusPanel` |
| `app/shell/AppShell.kt` | 注入 `tunnelSession`、`onClearTunnelEvents` 到 `TunnelTaskPage` |
| 测试文件 | 见下方测试范围 |

---

## 测试范围

**单元测试（`data/api/MottyApiParserTest.kt`）：**
- `parseTunnelSession` 解析含 `link_path`/`slave_path`/`created_at` 的完整响应
- `parseTunnelSession` 在字段缺失时降级为默认值

**单元测试（`MonitorSessionRuntimeTest.kt`）：**
- 连接成功后 `tunnelSession` 填充正确
- 断开后 `tunnelSession` 清空
- 连接、断开、重连各自追加正确的 `TunnelEventEntry`（level、message 前缀）
- 信号帧（`0x01` DTR/RTS）正确追加 INFO 事件
- 超过 200 条时 FIFO 丢弃，list 大小不超过 200
- `clearTunnelEvents()` 清空 events 列表

**UI 测试（compose preview / instrumented）：**
- `TunnelInfoPanel` 在 `tunnelSession = null` 时不渲染
- `TunnelInfoPanel` 在 `tunnelSession != null` 时显示各字段值
- 事件列表在空时显示占位文字
- 事件列表在有内容时渲染条目，ERROR 条目颜色有别于 INFO

---

## Tradeoffs

### 事件列表 vs 保留 `lastEvent`/`lastError`

`lastEvent`/`lastError` 是两个最新状态的快照，当前 `TunnelStatusPanel` 对其的依赖会随本次改动消失。完全替换（而非在 list 之外保留两个字段）可以避免双重维护，任何需要"最新事件"的场景取 `events.lastOrNull()` 即可。

权衡：如果 `MonitorSessionRuntime` 外部有直接访问 `lastEvent`/`lastError` 的测试，需同步更新。当前 branch 下已确认没有公开暴露这两个字段的接口，风险可控。

### 事件列表上限 200

浏览器前端 debug channel 上限为 200，page channel 上限为 120。Android 端选 200 使两端行为一致，内存占用约 200 × ~80 bytes ≈ 16KB，在 `MonitorSessionState` 级别可接受。

### 复制格式：纯文本 vs JSON

纯文本格式（`[HH:mm:ss] message`）可读性更高，适合直接粘贴到 issue 描述或 Slack 消息中；JSON 格式虽然结构化，但实际使用场景中 90% 是人工阅读。选纯文本。

### `Created` 时间显示：服务端时间戳 vs 本地时间

`created_at` 是服务端 Unix 时间戳（秒级 double），转换为本地时区显示（`HH:mm:ss` + 日期）。跨时区场景下可能与服务端日志有偏差，但对移动端用户而言本地时区更直观。服务端原始值通过复制全部的输出保留，可供对比。

---

## Risks

**风险 1：`TunnelSessionDto` 字段扩展破坏现有测试**  
`MottyApiParserTest` 中现有的 `parseTunnelSession` 测试用例可能用了不含新字段的 JSON 样本。缓解：新字段均有 `opt*` 降级处理，旧测试用例继续有效；新增覆盖完整响应的测试用例。

**风险 2：事件滚动性能**  
200 条 `TunnelEventEntry` 的 `LazyColumn` 性能无问题。但若 DTR/RTS 信号切换非常频繁（如 esptool 复位序列），短时间内可能产生 10–20 条信号事件，超过 200 上限后正常 FIFO 丢弃。这是预期行为，调试信息仍然完整可见于时序末端。

**风险 3：`TunnelTaskPage` 参数列表增长**  
新增 `tunnelSession` 和 `onClearTunnelEvents` 两个参数，当前 `TunnelTaskPage` 已有 9 个参数，增至 11 个。参数数量仍在 Compose 函数的合理范围内，不需要引入 State 对象封装。

---

## Conclusion

本 proposal 覆盖浏览器前端已有的两块 Tunnel 信息展示，改动量集中且边界清晰：

- `TunnelSessionDto` 补充 3 个字段，约 5 行改动
- `TunnelDiagnostics` 结构调整，约 10 行改动
- `MonitorSessionRuntime` 新增事件追加逻辑，约 40 行改动
- UI 新增 `TunnelInfoPanel` + 重建 `TunnelStatusPanel`，约 120 行

不引入新的 API 端点（无需轮询），不改变 session 生命周期语义，不依赖 Lock 管理。可独立实现和 merge，是当前 branch tunnel 接入工作的自然延伸。
