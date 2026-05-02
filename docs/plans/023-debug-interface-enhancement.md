# Plan: Debug Interface Enhancement

## Overview

在不改变已有接口合约的前提下，为 debug 语义接口补充三项缺失能力：`clear` action 支持 broadcast 清除 monitor 日志、`connect_and_send` action 在单次 broadcast 中完成连接等待与命令发送、以及 `DUMP_STATE` 中附加最近 N 行 monitor 日志输出。同时补充 `debug_nonce` 使用约定文档和新增单元测试覆盖。

| Phase | 名称 | 依赖 | 预估 diff 行数 |
|---|---|---|---|
| P1 | `DebugLaunchRequest` 扩展 | 无 | ~28 行（含测试） |
| P2 | `AppShell` LaunchedEffect 扩展 | P1、P3 均完成 | ~30 行 |
| P3 | `DebugDiagnostics` logs push 与 dump 扩展 | 无 | ~46 行（含测试） |
| P4 | Nonce 文档补充 | 无 | ~25 行（文档） |

> **注：** P1 和 P3 可并行执行（无互依赖）。P2 同时依赖 P1（需 `monitorAction` 合法值已含 `"clear"` / `"connect_and_send"`）和 P3（需 `DebugDiagnostics.updateMonitorLogs()` 已存在，Stage P2-S2 才可合并）。推荐执行顺序：P1 + P3 并行 → P2 → P4。不得在 P1 或 P3 任意一项未完成时合并 P2。

---

## Phase 列表

---

### Phase P1 — `DebugLaunchRequest` 扩展

**目标**

在 `DebugLaunchRequest.parse()` 中将 `monitorAction` 的合法值从 `"connect"` / `"send"` 扩展为 `"connect"` / `"send"` / `"clear"` / `"connect_and_send"`，并新增对应的解析单元测试。

**前置依赖**

无。可独立执行。

**Stage P1-S1 — 修改 `DebugLaunchRequest.parse()` 合法值过滤**

- 文件：`app/src/main/java/com/example/androidmotty/app/debug/DebugLaunchRequest.kt`（1 个文件）
- 操作：将第 146 行的 `takeIf` 判断从：
  ```kotlin
  monitorAction = rawMonitorAction?.lowercase()?.takeIf { it == "connect" || it == "send" },
  ```
  修改为：
  ```kotlin
  monitorAction = rawMonitorAction?.lowercase()
      ?.takeIf { it == "connect" || it == "send" || it == "clear" || it == "connect_and_send" },
  ```
- 估算：+2 行，-1 行，净 +1 行
- 验收标准：`DebugLaunchRequest.parse(rawMonitorAction = "clear").monitorAction == "clear"` 成立；`parse(rawMonitorAction = "connect_and_send").monitorAction == "connect_and_send"` 成立；`parse(rawMonitorAction = "CLEAR").monitorAction == "clear"` 成立（大小写折叠）；`parse(rawMonitorAction = "unknown").monitorAction == null` 成立

**Stage P1-S2 — 新增解析单元测试**

- 文件：`app/src/test/java/com/example/androidmotty/app/DebugLaunchRequestTest.kt`（1 个文件）
- 操作：新增以下测试方法：
  1. `` `parse accepts clear as valid monitor action` ``：验证 `"clear"` 被接受，`"CLEAR"` 经 lowercase 后也被接受，`"unknown"` 被拒绝（返回 null）
  2. `` `parse accepts connect_and_send as valid monitor action` ``：验证 `"connect_and_send"` 被接受；同时验证 `monitorCommand`、`monitorBaudRate`、`monitorLineEnding` 字段在同一次 `parse()` 中正常保留（不被 action 过滤逻辑截断）
  3. `` `parse rejects unknown monitor action` ``：验证任意非合法值（如 `"fire"`）返回 null
- 估算：~25 行新增（3 个测试方法，每个约 8 行）
- 验收标准：`./gradlew test` 全部通过

**Phase P1 完成标准**

- `./gradlew test` 全部通过
- `./gradlew assembleDebug` 成功编译
- 新增 3 个测试均通过，原有 `DebugLaunchRequestTest` 无退步

---

### Phase P2 — `AppShell` LaunchedEffect 扩展

**目标**

在 `AppShell.kt` 的 Monitor LaunchedEffect 中新增 `"clear"` 和 `"connect_and_send"` 分支，同时在现有 `DebugDiagnostics` push LaunchedEffect 组附近新增 `LaunchedEffect(runtimeState.logs)` 推送 monitor logs。

**前置依赖**

- P1 完成（`DebugLaunchRequest.monitorAction` 合法值已含 `"clear"` / `"connect_and_send"`）
- P3 完成（`DebugDiagnostics.updateMonitorLogs()` 方法已存在）

> P2 整体须在 P1 和 P3 均完成后才可合并。在 P2 内部，P2-S1 仅依赖 P1（可在 P3 完成前本地编写），P2-S2 依赖 P3（`updateMonitorLogs()` 须已存在才可编译通过）。两个 Stage 可并行编写，但合并须等 P1 + P3 均已合入主干。

**Stage P2-S1 — 在 Monitor LaunchedEffect 中新增 `clear` 和 `connect_and_send` 分支**

- 文件：`app/src/main/java/com/example/androidmotty/app/shell/AppShell.kt`（1 个文件）
- 操作：在第 515 行的 `when (debugLaunchRequest.monitorAction)` 块中，紧接 `"send" -> { ... }` 之后新增两个分支：

  ```kotlin
  "clear" -> {
      runtime.clearMonitorHistory()
  }

  "connect_and_send" -> {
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
          val connected = withTimeoutOrNull(5_000) {
              runtime.stateFlow.first { it.canSendMonitorInput }
          } != null
          if (!connected) return@LaunchedEffect
      }
      debugLaunchRequest.monitorLineEnding
          ?.toMonitorLineEndingOrNull()
          ?.let(runtime::setMonitorLineEnding)
      val command = debugLaunchRequest.monitorCommand ?: return@LaunchedEffect
      runtime.sendMonitorInput(command)
  }
  ```

- 需同步检查 import：`withTimeoutOrNull` 来自 `kotlinx.coroutines`，`stateFlow.first` 来自 `kotlinx.coroutines.flow`，确认 AppShell.kt import 区域已有 `import kotlinx.coroutines.flow.first` 和 `import kotlinx.coroutines.withTimeoutOrNull`；若缺失则补充。
- 估算：+25 行（两个 when 分支 + 可能 2 行 import），0 行删除
- 验收标准：`./gradlew assembleDebug` 成功编译；AppShell 的 `when` 块覆盖 `"connect"`、`"send"`、`"clear"`、`"connect_and_send"` 四个分支

**Stage P2-S2 — 新增 `LaunchedEffect(runtimeState.logs)` push logs**

- 文件：`app/src/main/java/com/example/androidmotty/app/shell/AppShell.kt`（1 个文件）
- 操作：紧接第 410–420 行现有 `LaunchedEffect(runtimeState.tunnelDiagnostics)` 块之后（第 421 行前），新增：

  ```kotlin
  LaunchedEffect(runtimeState.logs) {
      DebugDiagnostics.updateMonitorLogs(runtimeState.logs)
  }
  ```

- 估算：+3 行
- 验收标准：`./gradlew assembleDebug` 成功编译；`DebugDiagnostics.snapshot().monitorLogs` 在 AppShell 运行时随 `runtimeState.logs` 变化而更新

**Phase P2 完成标准**

- `./gradlew test` 全部通过
- `./gradlew assembleDebug` 成功编译
- Monitor LaunchedEffect 中 `"clear"` 和 `"connect_and_send"` 分支均存在
- `LaunchedEffect(runtimeState.logs)` 存在于 `DebugDiagnostics` push 块附近

---

### Phase P3 — `DebugDiagnostics` logs push 与 dump 扩展

**目标**

在 `DebugDiagnosticsSnapshot` 新增 `monitorLogs` 字段，在 `DebugDiagnostics` 新增 `updateMonitorLogs()` push 方法，并在 `dumpState()` 末尾附加 logs 行数汇总及最近 20 行内容输出，同时扩展现有 `DebugDiagnosticsTest` 覆盖新能力。

**前置依赖**

无。可独立执行（与 P1 并行）。P3 完成后 P2 方可合并。

**Stage P3-S1 — 扩展 `DebugDiagnosticsSnapshot` 和 `DebugDiagnostics`**

- 文件：`app/src/main/java/com/example/androidmotty/app/debug/DebugDiagnostics.kt`（1 个文件）

  1. 在 `DebugDiagnosticsSnapshot`（第 87 行）末尾新增字段：
     ```kotlin
     val monitorLogs: List<String> = emptyList()
     ```
     现有 `data class` 的其余字段保持不变（`copy()` 调用链不受影响，新字段默认值为空列表）。

  2. 在 `DebugDiagnostics` object 中，紧接 `updateTunnelState()` 之后新增方法：
     ```kotlin
     fun updateMonitorLogs(logs: List<String>) {
         currentSnapshot = currentSnapshot.copy(monitorLogs = logs)
     }
     ```

  3. 在 `dumpState()` 方法中，`debugLog(dump)` 调用之前，在 `buildString` 块末尾追加 logs 行数：
     ```kotlin
     if (snapshot.monitorLogs.isNotEmpty()) {
         append(" monitorLogLines=").append(snapshot.monitorLogs.size)
     }
     ```
     在 `debugLog(dump)` 之后、`return dump` 之前，追加逐行输出：
     ```kotlin
     snapshot.monitorLogs.takeLast(20).forEachIndexed { i, line ->
         debugLog("monitor_log[$i] $line")
     }
     ```
     `dumpState()` 签名（`fun dumpState(reason: String): String`）和返回值（`dump`）均不变。

- 估算：+1 行（snapshot 字段）+ 4 行（updateMonitorLogs 方法）+ 6 行（dumpState 扩展）= ~11 行新增，0 行删除
- 验收标准：
  - `DebugDiagnostics.updateMonitorLogs(listOf("line1", "line2"))` 后 `DebugDiagnostics.snapshot().monitorLogs == listOf("line1", "line2")`
  - `DebugDiagnostics.dumpState("test")` 返回的 dump 字符串包含 `monitorLogLines=2`
  - 空 logs 时 dump 字符串**不含** `monitorLogLines` 字段（保持与现有格式一致）

**Stage P3-S2 — 扩展 `DebugDiagnosticsTest`**

- 文件：`app/src/test/java/com/example/androidmotty/app/DebugDiagnosticsTest.kt`（1 个文件）
- 操作：新增以下测试方法：
  1. `` `updateMonitorLogs stores logs in snapshot` ``：调用 `updateMonitorLogs(listOf("rx: ok", "rx: pong"))`，断言 `snapshot().monitorLogs == listOf("rx: ok", "rx: pong")`
  2. `` `dump state includes monitor log count when logs present` ``：在 `updateMonitorLogs(...)` 后调用 `dumpState("test")`，断言返回值包含 `"monitorLogLines=2"`
  3. `` `dump state omits monitor log count when logs empty` ``：在 `reset()` 后调用 `dumpState("test")`，断言返回值不包含 `"monitorLogLines"`
  4. `` `dump state includes at most 20 monitor log lines` ``：传入 25 行 logs，断言 `dumpState()` 的 logcat 调用中出现 `monitor_log[19]` 但不出现 `monitor_log[20]`（可通过验证 dump 本身仅含 `monitorLogLines=25` 而将详细行写入 logcat 来间接断言，或通过 `snapshot().monitorLogs.takeLast(20).size == 20` 验证截取逻辑）
- 估算：~35 行新增（4 个测试方法）
- 验收标准：`./gradlew test` 新增 4 个测试全部通过，原有 3 个测试无退步

**Phase P3 完成标准**

- `./gradlew test` 全部通过
- `./gradlew assembleDebug` 成功编译
- `DebugDiagnosticsSnapshot` 含 `monitorLogs` 字段
- `DebugDiagnostics.updateMonitorLogs()` 方法存在
- `dumpState()` 签名不变，返回类型仍为 `String`

---

### Phase P4 — Nonce 使用约定文档补充

**目标**

在 `docs/debug-and-test-strategy.md` 中补充 `debug_nonce` 标准约定和标准 shell 片段，消除缺口 4（nonce 使用不便）。

**前置依赖**

无。可随时执行，与 P1–P3 完全并行。

**Stage P4-S1 — 补充 nonce 使用约定**

- 文件：`docs/debug-and-test-strategy.md`（1 个文件）
- 操作：在文档中找到 `debug_nonce` 的相关章节（或在 broadcast 用法章节末尾），新增以下内容：

  **约定说明段落：**
  > `debug_nonce`（`String`）是 `LaunchedEffect` 的重触发机制。当 `debugNonce` 字段值发生变化时，对应的 `LaunchedEffect` 会被取消并重新执行。若省略 `debug_nonce` 则该字段值不变，效果与上次调用相同的 broadcast 完全一致，`LaunchedEffect` 不会重新触发，命令会被静默忽略。  
  > **约定：每次期望触发的 broadcast 调用都必须传入唯一 nonce。** 推荐使用 `$(date +%s%N)` 自动生成纳秒级时间戳。

  **标准 shell 片段（覆盖四种 action）：**
  ```bash
  # clear：清除 monitor 日志
  adb shell am broadcast \
    -a com.example.androidmotty.debug.SET_ROUTE \
    -n com.example.androidmotty/.app.debug.DebugCommandReceiver \
    --es debug_route monitor \
    --es debug_monitor_action clear \
    --es debug_nonce "$(date +%s%N)"

  # connect：连接指定串口
  adb shell am broadcast \
    -a com.example.androidmotty.debug.SET_ROUTE \
    -n com.example.androidmotty/.app.debug.DebugCommandReceiver \
    --es debug_route monitor \
    --es debug_monitor_action connect \
    --ei debug_monitor_baud_rate 115200 \
    --es debug_nonce "$(date +%s%N)"

  # send：向已连接串口发送命令（需已连接）
  adb shell am broadcast \
    -a com.example.androidmotty.debug.SET_ROUTE \
    -n com.example.androidmotty/.app.debug.DebugCommandReceiver \
    --es debug_route monitor \
    --es debug_monitor_action send \
    --es debug_monitor_command '{"jsonrpc":"2.0","method":"status","id":2}' \
    --es debug_monitor_line_ending CRLF \
    --es debug_nonce "$(date +%s%N)"

  # connect_and_send：单次 broadcast 完成连接等待 + 发送（5 秒超时）
  adb shell am broadcast \
    -a com.example.androidmotty.debug.SET_ROUTE \
    -n com.example.androidmotty/.app.debug.DebugCommandReceiver \
    --es debug_route monitor \
    --es debug_monitor_action connect_and_send \
    --ei debug_monitor_baud_rate 115200 \
    --es debug_monitor_command '{"jsonrpc":"2.0","method":"ping","id":1}' \
    --es debug_monitor_line_ending CRLF \
    --es debug_nonce "$(date +%s%N)"

  # DUMP_STATE：读取诊断状态（含最近 20 行 monitor 日志）
  adb shell am broadcast \
    -a com.example.androidmotty.debug.DUMP_STATE \
    -n com.example.androidmotty/.app.debug.DebugCommandReceiver
  adb logcat -d -s AndroidMottyDebug
  ```

- 估算：~25 行新增（说明段落 + 5 个 shell 片段）
- 验收标准：文档中包含所有四种 `monitorAction` 的 ADB 示例；`debug_nonce` 约定有明确文字描述

**Phase P4 完成标准**

- `docs/debug-and-test-strategy.md` 包含 nonce 约定说明和四种 action 的标准 shell 片段
- 文档格式与现有文档风格一致

---

## 测试策略

### TDD 原则

- P1 采用 TDD：先在 `DebugLaunchRequestTest.kt` 中新增 3 个失败测试（`parse` 拒绝 `"clear"` / `"connect_and_send"`），再修改 `DebugLaunchRequest.parse()` 使测试通过。
- P3 采用 TDD：先在 `DebugDiagnosticsTest.kt` 中新增 4 个失败测试（`updateMonitorLogs`、`dumpState` 行为），再修改 `DebugDiagnostics.kt` 使测试通过。
- P2 为 AppShell Composable 逻辑，无法直接单元测试；验收依赖 `./gradlew assembleDebug` 编译通过，以及现有 `MonitorSessionRuntimeTest` 中 fake infrastructure 确认 `clearMonitorHistory()`、`connectMonitor()`、`sendMonitorInput()` 接口已存在。
- `connect_and_send` 的等待逻辑（`withTimeoutOrNull + stateFlow.first`）通过 `MonitorSessionRuntimeTest` 现有 fake `FakeSerialConnection` 可在未来 androidTest 中端到端验证；当前 plan 范围内仅验证编译正确性。

### 覆盖率目标

| 指标 | 当前值 | 目标值 | 达成方式 |
|---|---|---|---|
| `DebugLaunchRequest` 解析 action 覆盖率 | 覆盖 `connect` / `send`；缺 `clear` / `connect_and_send` | 四个 action 均有正向测试 | P1-S2 新增 3 个测试 |
| `DebugDiagnostics` logs 方法覆盖率 | `updateMonitorLogs` 不存在 | `updateMonitorLogs` + `dumpState` logs 分支有 4 个测试 | P3-S2 新增 4 个测试 |
| 现有测试通过率 | 100% | 100% | 所有 Phase 验收标准均含 `./gradlew test` 通过 |

---

## 风险与回滚

| 风险 | 概率 | 影响 | 缓解措施 |
|---|---|---|---|
| `withTimeoutOrNull` / `flow.first` import 在 AppShell 缺失 | 低 | 编译失败 | P2-S1 明确要求检查并补充 import；`./gradlew assembleDebug` 即时验证 |
| `connect_and_send` 在设备未插入时永远等待 | 低 | 无（5 秒超时后静默退出） | `withTimeoutOrNull(5_000)` 兜底，不会 crash |
| `DUMP_STATE` 到达时 AppShell 未组合，logs 为空 | 中 | `monitorLogs` 字段为空列表，dump 不含 `monitorLogLines` | 与 Option C 架构预期一致；host 脚本可据此判断是否重试 |
| P3 的 `data class` 新增字段破坏 `DebugDiagnosticsTest` 中现有 copy 调用 | 低 | 测试编译失败 | 新字段有默认值 `= emptyList()`，现有 `copy()` 调用无需修改 |
| P2-S2 的 `LaunchedEffect(runtimeState.logs)` 在大量日志时频繁触发 | 低 | 轻微性能开销 | `updateMonitorLogs` 仅做 `currentSnapshot.copy()`，无 IO；可接受 |

### 回滚策略

- 各 Phase 在独立 git 分支上执行，Phase 完成并经 `./gradlew test` 验证后合并。
- P1 和 P3 可在各自分支上独立回滚，不互相影响。
- P2 依赖 P1 和 P3，若 P2 出现问题直接丢弃分支，P1 和 P3 的主源修改已独立合并不受影响。
- P4 为纯文档修改，可随时回滚，不影响任何编译或测试结果。
