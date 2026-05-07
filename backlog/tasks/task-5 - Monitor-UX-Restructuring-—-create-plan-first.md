---
id: TASK-5
title: Monitor UX Restructuring — create plan first
status: To Do
assignee: []
created_date: '2026-05-07 06:17'
updated_date: '2026-05-07 06:45'
labels:
  - monitor-ux
  - needs-plan
dependencies: []
ordinal: 5000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
# Proposal: Task Shell UX Restructuring — Hub Navigation & Focused Task Pages

**状态：** Draft  
**日期：** 2026-05-02  
**范围：** 导航结构改造（Hub 首页替代底部 Tab）；全任务页次要面板折叠为摘要卡片；设置页扩展（串口通信默认值）；Monitor 页交互优化  
**相关文档：** `docs/proposals/proposal-interactive-monitor.md`、`docs/proposals/proposal-task-surface-density-and-interaction-repair.md`、`docs/adr/adr-task-oriented-ui-and-interaction-design.md`

---

## 背景

Monitor / Tunnel / Flash 三个任务页共享一个底部导航栏，并且各自在页面顶部常驻设备选择面板、状态区域、端点配置等次要信息。这个布局在桌面尺寸尚可，但在手机屏幕（360-390dp 宽）上，这些持续可见的 chrome 消耗了大量垂直空间，挤压了真正需要最大化的核心任务区：

| 区域 | 消耗高度（估算） |
|------|----------------|
| 底部导航栏 | ~80dp |
| Monitor DevicePanel | ~130dp（设备选择 + 波特率 + 权限状态 + 诊断行） |
| Tunnel DevicePanel + EndpointPanel + StatusPanel | ~220dp |
| Flash DevicePanel + EndpointPanel + ProjectPanel | ~300dp+ |

核心任务区（Monitor Console / Tunnel 诊断 / Flash 进度）只能获得剩余空间，在任务运行中体验尤为局促。

此外，设备选择在三个任务页各自重复，用户常常需要在多个页面重复确认同一台设备，形成认知摩擦。

**具体触发场景（Monitor 侧）：** 通过 ADB UI 驱动 Monitor 进行 JSON-RPC 调试时，还暴露了 Monitor 本身的若干交互问题：换行符每次断连重置、命令不回显、无波特率预设等。

---

## Goals

### 导航与空间

1. 将底部持续可见 Tab 替换为 **Hub 首页**（`AppDestination.Home`），包含设备选择和三个任务入口；Settings 保留独立页，通过图标入口访问
2. 任务页（Monitor / Tunnel / Flash）**不再显示底部导航栏**，顶部保留返回 Hub 和进入 Settings 的图标入口；**串口打开、连接建立、烧录或固件包下载期间，顶部所有导航入口（含返回 Hub、Settings、系统返回手势）均禁止**
3. 各任务页次要面板（设备上下文、端点配置、状态诊断、非核心设置）折叠为**可展开的摘要卡片**，折叠态包含可视化摘要，不展开也能感知关键状态
4. 设备选择（USB 设备 + 波特率）提升为 AppShell 全局状态，Hub 作为主要配置入口，任务页内折叠卡片支持内联更改

### 设置页

5. 设置页保留为独立 destination（`AppDestination.Config`），同时新增**串口通信默认值**配置卡片，包括默认波特率、默认换行符、数据位、校验位、停止位

### Monitor 交互

6. 换行符选择器改为直接可见的 `SingleChoiceSegmentedButtonRow`（替代循环 chip）
7. 换行符选择跨 session 持久化（DataStore）；全局默认值从设置页读取，per-session 持久化优先级更高
8. 发出的命令在 console 中以不同颜色回显（`"> cmd"` 前缀）
9. 支持单条命令历史回调（空输入框时显示 `↑` 按钮）
10. 波特率改为 `ExposedDropdownMenuBox`，提供常用预设

Non-goals：

- 实现完整命令历史列表或搜索
- VT100/ANSI 终端颜色渲染
- 改变 `MonitorSessionRuntime` 的任何公共接口
- 多配置档案或设备 profile 管理
- 改变 Connect/Disconnect 的状态机逻辑
- 支持多设备并发会话

---

## Design

### 1. Hub 首页（`AppDestination.Home`）

Hub 替代当前底部 Tab 成为应用的导航中心。App 启动后流程变为：

```
冷启动
  → 无 endpoint → AppDestination.Config（不变）
  → 有 endpoint → AppDestination.Home（替代原来直接进 Monitor）
```

Hub 页面布局（从上到下）：

```
┌─────────────────────────────────────┐
│  Field Console            [⚙ Settings→]│  ← 标题行；Settings 图标导航至独立设置页
├─────────────────────────────────────┤
│  [设备选择下拉]     [波特率下拉]  [↻]│  ← 全局设备选择区
│  ○ Permission required              │  ← 权限状态行
├─────────────────────────────────────┤
│  ┌──────────────────────────────┐   │
│  │ 📡 Monitor                   │   │  ← 任务入口卡片
│  │ Serial console & JSON-RPC    │   │
│  │ Idle                    [→]  │   │
│  └──────────────────────────────┘   │
│  ┌──────────────────────────────┐   │
│  │ 🔒 Tunnel                    │   │
│  │ Bridge device to server      │   │
│  │ Idle                    [→]  │   │
│  └──────────────────────────────┘   │
│  ┌──────────────────────────────┐   │
│  │ ⚡ Flash                     │   │
│  │ Write firmware to device     │   │
│  │ Idle                    [→]  │   │
│  └──────────────────────────────┘   │
└─────────────────────────────────────┘
```

**任务卡片的会话状态感知：**

- 当 `sessionOwner == SessionOwner.None`：三个卡片全部可点击
- 当某任务正在运行（如 `SessionOwner.Monitor`）：Monitor 卡片显示 active 状态（高亮边框/颜色），其余卡片显示 locked 状态（dimmed + 锁图标），点击提示当前持有者信息
- 卡片内状态行动态显示：`Idle` / `Monitoring` / `Tunneling` / `Flashing XX%`

**全局设备状态提升：**

当前设备 ID 和波特率选择分散在各 task page 的 `rememberSaveable` 中。Hub 引入后，将其提升至 `AppShell` 层：

```kotlin
// AppShell 中新增
var globalSelectedDeviceId by rememberSaveable { mutableStateOf<String?>(null) }
var globalBaudRateDraft by rememberSaveable { mutableStateOf("2000000") }
```

Hub 页读写这两个状态。各任务页通过参数接收，折叠卡片内可内联修改（修改时回调同步到 AppShell）。

---

### 2. 任务页导航结构

进入任务页后，`TaskDestinationScaffold` 的 `bottomBar` 不再渲染导航栏；改为页面顶部一个返回到 Hub 的入口（配合系统返回手势）：

```kotlin
// TaskDestinationScaffold 新增参数
internal fun TaskDestinationScaffold(
    currentRoute: String?,
    sessionOwner: SessionOwner,
    isPackageDownloading: Boolean,      // Flash 包下载中（不反映在 sessionOwner 中）
    pageTitle: String,
    baseUrl: String?,
    onNavigateToHome: () -> Unit,
    onOpenSettings: () -> Unit,
    trailingActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    // 导航锁定条件：串口打开 / 连接建立 / 烧录中 / 固件包下载中
    val navigationLocked = sessionOwner != SessionOwner.None || isPackageDownloading
    val lockedMessage = when {
        isPackageDownloading -> "Package download in progress."
        else -> "${sessionOwner.displayName} session is active. Disconnect before leaving."
    }

    // 系统返回手势拦截
    BackHandler(enabled = navigationLocked) { /* 不响应，安静忽略 */ }

    Scaffold(...) {
        // 顶部导航栏
        Row(...) {
            IconButton(
                onClick = { if (!navigationLocked) onNavigateToHome() },
                enabled = !navigationLocked
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to hub")
            }
            Text(text = pageTitle, modifier = Modifier.weight(1f), ...)
            trailingActions?.invoke(this)
            IconButton(
                onClick = { if (!navigationLocked) onOpenSettings() },
                enabled = !navigationLocked
            ) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings")
            }
        }
        // 锁定状态提示行（navigationLocked 时显示）
        AnimatedVisibility(visible = navigationLocked) {
            Text(
                text = lockedMessage,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, bottom = 4.dp)
            )
        }
        content()
    }
}
```

**锁定触发条件：**

| 场景 | `sessionOwner` | `isPackageDownloading` | 锁定 |
|------|---------------|----------------------|------|
| 串口打开 / 连接建立（Monitor Monitoring） | `Monitor` | false | ✓ |
| Tunnel 连接中 | `Tunnel` | false | ✓ |
| 烧录进行中 | `Flash` | false | ✓ |
| 固件包下载中（网络下载，串口未开） | `None` | true | ✓ |
| 空闲 | `None` | false | — |

锁定时两个图标按钮视觉 disabled（`alpha = 0.38f`），同时在顶部栏下方显示一行提示文字说明原因；系统返回手势被 `BackHandler` 静默拦截（不弹对话框，不给操作通道）。

Settings 图标在三个任务页的顶部栏右侧均常驻显示，点击导航至 `AppDestination.Config`，返回后回到当前任务页（back stack 自然保留）。

返回 Hub 时保留 back stack（系统 back 手势可用）；Hub 不再是 startDestination，改为 `Monitor` → 保持现有冷启动路径，Hub 作为独立 destination 并以 `popUpTo` 控制 back stack 清理。

---

### 3. 各任务页核心场景与布局原则

每个任务页由**两个区域**构成，职责严格分离：

| 区域 | 内容 | 高度 |
|------|------|------|
| **顶部设置栏** | 设备选择、波特率、任务配置、连接状态；Connect/Disconnect 图标永远可见 | 折叠态 ~52dp，展开态按内容 |
| **核心任务区** | 完成任务所需的全部交互内容 | `weight(1f)`，占据剩余所有空间 |

页面中不出现其他常驻 UI 块（无底部操作按钮区域）。

---

#### Monitor

**核心场景：** 实时串口终端调试 — 读取设备输出、发送指令、迭代 JSON-RPC 命令

**布局（从上到下）：**

```
┌─────────────────────────────────────────┐
│  ← Monitor                      [⚙]    │  ← 导航栏（返回 Hub + Settings）
├──────────────────────────────  [🔌/✕]  ┤  ← 顶部设置栏 header（始终可见）
│  （展开：设备 · 波特率 · 换行符 · 诊断行） │
├─────────────────────────────────────────┤
│                                         │
│                                         │
│         终端日志区域（weight 1f）         │
│                                         │
│                                         │
├─────────────────────────────────────────┤
│  [输入框                    ] [发送 ↵]  │  ← 固定底部，键盘弹出时上移
└─────────────────────────────────────────┘
                   ▲ 键盘弹出时终端缩短，输入行保持可见
```

**布局与交互原则：**

1. **终端日志区 `weight(1f)`**：填满顶部设置栏与底部输入行之间的全部空间
2. **IME 响应**：整个 Column 使用 `Modifier.imePadding()`，键盘弹出时终端自动缩短，输入行始终贴键盘上方可见；不使用全屏滚动（终端本身已 scrollable）
3. **底部输入行固定**：不随终端内容滚动，始终钉在视口底部
4. **Connect/Disconnect 图标嵌入设置栏 header 最右侧**，取代现有底部大按钮；折叠态和展开态均可见

**顶部设置栏 header 内容（折叠态）：**
```
[⌄]  CP2102 Port 1  ·  Monitoring                    [✕]
```
- 连接图标：未连接 → `Icons.Filled.Link`（onSurfaceVariant）；已连接 → `Icons.Filled.LinkOff`（error 色）

**顶部设置栏展开态内容：** 设备下拉选择、波特率 ExposedDropdown、换行符 SegmentedButton、权限状态行、刷新按钮、串口诊断行

---

#### Tunnel

**核心场景：** WebSocket 隧道运行中 — 监控实时上下行数据流与连接事件

**布局：**

```
┌─────────────────────────────────────────┐
│  ← Tunnel                       [⚙]    │  导航栏
├──────────────────────────────  [▶/■]   ┤  设置栏 header（始终可见）
│ （展开：设备 · 波特率 · 端点 URL + Edit）  │
├─────────────────────────────────────────┤
│  Tunneling  ·  In 12f / 4KB  ·  Out 5f / 1KB  │  ← 状态 + 累计流量摘要行（固定行，不滚动）
├╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌┤
│  13:42:06  ←  512B                      │  ┐
│  13:42:05  →   64B                      │  │  日志卡片
│  13:42:03  ←  256B                      │  │  weight(1f)，内部 LazyColumn
│  13:42:01  connected                    │  │  新条目追加底部，auto-scroll
│  13:42:00  connecting to api.local…    │  ┘
└─────────────────────────────────────────┘
```

**布局与交互原则：**

1. **状态摘要行（固定）**：独立于日志，不参与滚动；显示当前连接状态（颜色随状态）+ 本次会话累计 In/Out 帧数与字节数。状态颜色：`Idle` → onSurfaceVariant，`Tunneling` → primary，`Reconnecting` → tertiary，`Error` → error
2. **日志卡片 `weight(1f)`**：外部高度由设置栏展开/折叠后的剩余空间决定；内部 `LazyColumn`，新条目追加到底部并 auto-scroll。用户上滚浏览历史时暂停 auto-scroll，出现「↓ 最新」浮动按钮，点击恢复
3. **日志条目格式**：`HH:mm:ss  [←/→]  内容`，monospace。`←`（设备→服务器）tertiary 色；`→`（服务器→设备）primary 色；事件行（connected / reconnecting / error）onSurfaceVariant，error 行 error 色
4. 无 IME 交互
5. **Start/Stop 图标嵌入设置栏 header 最右侧**，取代现有底部 TaskPrimaryButton；就绪条件不满足（无设备 / 无端点）时 disabled，状态摘要行说明原因

**展开/折叠行为：**

- 初始：**展开**（用户需确认设备 + 端点后方可启动）
- 首次 `Idle → Tunneling`：自动折叠，日志卡片获得最大高度
- 断开或出错后：保持折叠，日志保留最终状态；用户可手动展开重新配置

**顶部设置栏 header（折叠态，各状态）：**
```
[⌄]  CP2102 Port 1  ·  api.local:8443  ·  Idle             [▶]
[⌄]  CP2102 Port 1  ·  api.local:8443  ·  Tunneling         [■]
[⌄]  CP2102 Port 1  ·  api.local:8443  ·  Reconnecting…     [■]
[⌄]  CP2102 Port 1  ·  api.local:8443  ·  Error             [▶]   error 色
[⌄]  CP2102 Port 1  ·  No endpoint configured               [▶ disabled]
[⌄]  No device  ·  api.local:8443                           [▶ disabled]
```

**图标约定：** Start → `Icons.Filled.PlayArrow`；Stop → `Icons.Filled.Stop`

**设置栏展开态内容：** 设备下拉 + 波特率 ExposedDropdown + 刷新按钮、权限状态行、端点完整 URL + Edit 图标按钮

---

#### Flash

**核心场景：** 固件烧录进行中 — 实时观察分段进度与操作状态日志；烧录完成后可回顾完整日志

**布局（分阶段）：**

```
── 就绪态（固件已选，未开始）─────────────────

┌─────────────────────────────────────────┐
│  ← Flash                        [⚙]    │  导航栏
├──────────────────────────────  [⚡]    ┤  设置栏 header（初始展开）
│ ┌──────────────────────────────────┐    │
│ │ 设备下拉 · 波特率                  │    │
│ │ 权限状态行                         │    │  展开态
│ │ 端点 URL          [Edit]          │    │
│ │ 固件列表（文件名 / 大小，仅供参考）  │    │
│ └──────────────────────────────────┘    │
├─────────────────────────────────────────┤
│  ░░░░░░░░░░░░░░░░░░░░░░░░  0%           │  ← 进度条（初始为空，固定行）
│  Ready                                  │  ← 当前操作行（固定行）
├╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌┤
│  (empty — no previous flash)            │  ┐  日志区（weight 1f，LazyColumn）
│                                         │  ┘
└─────────────────────────────────────────┘

── 烧录中（forceCollapsed，导航锁定）────────

├──────────  CP2102 · firmware-v1.2.3 · 68%  [■]  ┤  设置栏 header（锁定）
├─────────────────────────────────────────┤
│  ████████████████░░░░░░░░  68%           │  ← 进度条（固定行）
│  Writing segment 2 / 3…                 │  ← 当前操作行（固定行）
├╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌┤
│  13:42:05  Writing 0x00001000…           │  ┐
│  13:42:03  Segment 2/3 starting          │  │  日志（weight 1f）
│  13:42:01  Erasing sector 1 ✓           │  ┘
└─────────────────────────────────────────┘

── 烧录完成（成功或失败）──────────────────────

├──────────  CP2102 · firmware-v1.2.3 · 2.4 MB  [⚡]  ┤  设置栏 header（恢复可展开）
├─────────────────────────────────────────┤
│  ░░░░░░░░░░░░░░░░░░░░░░░░  0%           │  ← 进度条重置为空（固定行）
│  Ready                                  │  ← 当前操作行重置（固定行）
├╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌┤
│  13:42:11  Flash complete ✓  (14.2s)    │  ┐
│  13:42:09  Verified segment 3/3 ✓       │  │  日志保留完整烧录过程
│  13:42:07  Writing segment 3/3…         │  │  weight(1f)，可回顾
│  …                                      │  │
│                            [Clear  ✕]  │  ┘  ← Clear 按钮悬浮在日志右下角
└─────────────────────────────────────────┘
```

**布局与交互原则：**

1. **进度条（固定行）**：始终存在于核心区顶部，不参与滚动。烧录前：空（0%）；烧录中：实时更新；**烧录完成后：重置为空（0%）**，不保留完成状态。进度状态由日志最后一条条目表达，不由进度条保留
2. **当前操作行（固定行）**：进度条下方一行文字，显示当前操作描述（`Erasing…` / `Writing…` / `Verifying…` / `Ready`）；烧录完成后重置为 `Ready`
3. **日志区 `weight(1f)`**：LazyColumn，内部可滚动；烧录条目追加到底部并 auto-scroll。烧录完成后日志**保留**，显示完整烧录过程供回顾。用户上滚时出现「↓ 最新」浮动按钮
4. **Clear 按钮**：悬浮在日志区右下角（`Alignment.BottomEnd`），仅当日志非空时显示；点击清空日志，不影响进度条或其他状态
5. **Flash/Stop 图标嵌入设置栏 header 最右侧**，取代现有底部 TaskPrimaryButton
6. **烧录中 `forceCollapsed = true`**：设置栏锁定折叠，header 显示当前设备 + 固件名 + 百分比；导航按钮 disabled
7. **固件文件列表（设置栏展开态）**：仅作说明用途，列出当前 package 中包含的文件（文件名、大小、起始地址等 meta 信息）。**不添加 checkbox、勾选状态或任何表示烧录进度的视觉元素**，烧录进度由日志区表达

**展开/折叠行为：**

- 初始：**展开**（选固件是第一步操作）
- 开始下载 / 开始烧录：自动折叠 + `forceCollapsed = true`
- 烧录完成（成功或失败）：`forceCollapsed = false`，维持折叠；⚡ 恢复可点击（可重新烧录）
- 烧录失败时日志末尾条目以 error 色标注；header 摘要仍显示固件名，不专门标注失败（失败信息在日志中）

**顶部设置栏 header（折叠态，各阶段）：**

```
[⌄]  CP2102 Port 1  ·  No firmware selected                [⚡ disabled]
[⌄]  CP2102 Port 1  ·  firmware-v1.2.3  ·  2.4 MB          [⚡]
[—]  CP2102 Port 1  ·  Downloading…  ·  34%                [■]   forceCollapsed
[—]  CP2102 Port 1  ·  firmware-v1.2.3  ·  68%             [■]   forceCollapsed
[⌄]  CP2102 Port 1  ·  firmware-v1.2.3  ·  2.4 MB          [⚡]   烧录完成后恢复就绪态
```

**图标约定：** 就绪 → `Icons.Filled.FlashOn`（primary）；烧录/下载中 → `Icons.Filled.Stop`（取消）；disabled → 同图标 alpha 0.38f

**设置栏展开态内容（从上到下）：**
1. 设备下拉 + 波特率 ExposedDropdown + 刷新按钮
2. 权限状态行
3. 端点完整 URL + Edit 图标按钮
4. 固件来源区：服务器项目列表（可刷新）/ 本地文件导入入口
5. 已选 package 的文件列表（文件名、大小、起始地址，**仅供参考，无 checkbox 或进度状态**）

---

### 4. 顶部设置栏（TaskSettingsBar）

每个任务页有且仅有**一个** `TaskSettingsBar`，位于导航栏之下、核心任务区之上。它的职责是：将所有非核心 chrome（设备、配置、状态）收纳为折叠态一行，并将 Connect/Disconnect/Start/Flash 等主操作以**图标按钮**锚定在 header 行最右侧，折叠态和展开态均可见。

```kotlin
@Composable
internal fun TaskSettingsBar(
    summary: @Composable RowScope.() -> Unit,   // 折叠态摘要内容（图标 + 文字）
    action: @Composable () -> Unit,              // 主操作图标按钮（始终可见）
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    forceCollapsed: Boolean = false,             // 烧录中强制折叠
    content: @Composable ColumnScope.() -> Unit  // 展开态完整设置内容
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val effectiveExpanded = expanded && !forceCollapsed

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !forceCollapsed) { expanded = !expanded }
                    .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (effectiveExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = if (forceCollapsed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                           else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                summary()               // 摘要行：文字 + 状态 chip 等
                Spacer(Modifier.weight(1f))
                action()                // 主操作图标：始终渲染，不受展开状态影响
            }
            AnimatedVisibility(visible = effectiveExpanded) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider()
                    content()
                }
            }
        }
    }
}
```

与旧 §3 的 `CollapsibleContextCard` 方案的关键差别：

| | 旧方案（多 CollapsibleContextCard） | 新方案（单 TaskSettingsBar） |
|-|-----------------------------------|-----------------------------|
| 结构 | 页面中堆叠多个独立卡片 | 每页一个，紧贴导航栏下方 |
| 主操作按钮 | 独立 TaskPrimaryButton 在页面底部 | 嵌入 header 行最右侧，始终可见 |
| 形状 | 每卡各自圆角 | 顶部直角（贴导航栏）、底部圆角 |
| 跨卡展开状态 | 独立控制 | 单一展开状态，一次展开/折叠全部 |

---

### 5. Monitor：换行符选择器改为 SegmentedButton

**现状：** 单 chip 循环切换（`MonitorConsolePanel.kt`）。

**改动：** 改为 `SingleChoiceSegmentedButtonRow`，4 个选项同时可见，直接点选。

```kotlin
SingleChoiceSegmentedButtonRow(
    modifier = Modifier
        .weight(1f)
        .testTag("monitor_line_ending_selector")
) {
    MonitorLineEnding.entries.forEachIndexed { index, lineEnding ->
        SegmentedButton(
            selected = state.monitorLineEnding == lineEnding,
            onClick = { onSetLineEnding(lineEnding) },
            shape = SegmentedButtonDefaults.itemShape(index, MonitorLineEnding.entries.size),
            label = { Text(lineEnding.name, style = MaterialTheme.typography.labelSmall) }
        )
    }
}
```

`nextMonitorLineEnding()` 函数及其测试可同步删除。

---

### 6. Monitor：换行符偏好持久化

复用现有 `DataStore<Preferences>` 基础设施，添加新 key `"monitor_line_ending"`。

- 写入时机：`onSetLineEnding` 回调内启动协程写入
- 读取时机：AppShell 初始化时从 DataStore 读取，作为初始值传入 Monitor 页

---

### 7. Monitor：命令回显

`MonitorSessionRuntime.sendMonitorInput()` 成功后追加 `"> $text"` 到 `state.logs`。

UI 层：以 `"> "` 开头的行用 `MaterialTheme.colorScheme.primary` 颜色渲染，其余行保持 `onSurface`。

---

### 8. Monitor：单条命令历史回调

AppShell 中维护 `lastSentCommand: String?`，input 为空时在 Send 按钮左侧显示 `↑` 图标按钮，点击后填入上一条命令。

---

### 9. Monitor：波特率改为 ExposedDropdownMenuBox（TaskSettingsBar 展开态）

**注：** 波特率选择器在 Hub、Settings 默认值和 Monitor 设备卡片展开态中均出现，统一为同一组件实现，预设值：

```
2000000, 921600, 460800, 230400, 115200, 57600, 9600
```

---

### 10. 设置页扩展（`AppDestination.Config`）

设置页保留为独立 destination，扩展内容而非折入 Hub。

#### 访问入口

- Hub 页标题栏右侧 `[⚙]` 图标按钮
- 任务页顶部栏右侧 `[⚙]` 图标按钮（三个任务页均有）
- 冷启动无 endpoint 时的全屏 onboarding 流程（不变）

保存 endpoint 后导航目标由原来的 `AppDestination.Monitor` 改为 `AppDestination.Home`。

#### 串口通信默认值卡片（新增）

Settings 页现有的 "Service endpoint" 卡片之后，新增 "Serial defaults" 卡片：

```
┌──────────────────────────────────────┐
│ Serial defaults                      │
├──────────────────────────────────────┤
│ Default baud rate                    │
│ [2000000                          ▼] │  ← ExposedDropdownMenuBox（同预设列表）
│                                      │
│ Default line ending                  │
│ [None] [LF] [CR] [CRLF]             │  ← SingleChoiceSegmentedButtonRow
│                                      │
│ Data bits    Parity      Stop bits   │
│ [7] [8]      [N][O][E]   [1] [2]    │  ← 各自 SegmentedButtonRow
└──────────────────────────────────────┘
```

**字段说明：**

| 字段 | 类型 | 默认值 | 选项 |
|------|------|--------|------|
| Default baud rate | Int | 2000000 | 同波特率预设列表 + 自由输入 |
| Default line ending | `MonitorLineEnding` | LF | None / LF / CR / CRLF |
| Data bits | Int | 8 | 7 / 8 |
| Parity | `SerialParity` | None | None / Odd / Even |
| Stop bits | `SerialStopBits` | 1 | 1 / 2 |

**与 per-session 设置的优先级关系：**

- `globalBaudRateDraft` 初始值：从 Settings 读取 `defaultBaudRate`，用户在 Hub / 任务页设备卡片内联修改时**不**写回 Settings（只改当前 session）
- Monitor 换行符：Settings 的 `defaultLineEnding` 作为 DataStore 的初始填充值；用户在 Monitor 内修改后写入 DataStore（per-session 持久化），DataStore 值优先级高于 Settings 全局默认
- 数据位 / 校验位 / 停止位：每次 `MonitorSessionRuntime.connect()` 时从 Settings 读取，无 per-session 覆盖（不常改）

**持久化：** 扩展 `ServiceConfigStore` 接口，或新增同级的 `SerialDefaultsStore`，复用同一个 `DataStore<Preferences>`，key 前缀 `"serial_default_"`。

```kotlin
interface SerialDefaultsStore {
    fun loadDefaultBaudRate(): Int           // default: 2000000
    fun loadDefaultLineEnding(): MonitorLineEnding  // default: LF
    fun loadDefaultDataBits(): Int           // default: 8
    fun loadDefaultParity(): SerialParity    // default: None
    fun loadDefaultStopBits(): SerialStopBits // default: 1
    fun saveSerialDefaults(defaults: SerialDefaults)
}
```

`SerialParity` 和 `SerialStopBits` 为新增枚举（不影响现有 `MonitorSessionRuntime` 接口，connect 参数新增可选 `serialParams: SerialConnectionParams = SerialConnectionParams.default()`）。

---

## Tradeoffs

### 任务间导航步数（方案 A 的核心代价）

**现状：** 底部 Tab 一步跨任务切换（Monitor → Tunnel 1 tap）。

**改后：** Monitor → Hub → Tunnel，2 tap。

缓解：
- 会话未激活时（`SessionOwner.None`），这 2 tap 成本低，用户在 Hub 也能获得配置收益
- 会话激活中，任务已被锁定（Tunnel 不能在 Monitor 连接中启动），多一步 Hub 不改变实际操作路径
- Hub 的任务卡片显示实时状态，用户在 Hub 就可判断是否需要切换，不会有信息缺失

### 设备上下文卡片：内联更改 vs 返回 Hub

如果用户在 Monitor 内需要换设备（不常见，但合理），当前折叠卡片展开后包含完整的设备选择器，可以内联更改，不必返回 Hub。这两个选择器（Hub 和任务页内）同步到同一个 `globalSelectedDeviceId`，不产生不一致。

代价：需要保证两处选择器的回调都更新 AppShell 全局状态，否则出现 Hub 和任务页显示不一致。在 proposal 中明确要求：任务页内的设备选择变更通过回调提升至 AppShell，Hub 不另存副本。

### 导航锁定：静默拦截 vs 提示反馈

BackHandler 静默拦截（不弹对话框）、按钮仅 disabled，而非给用户"断开后离开"的操作路径。

理由：串口操作中途离开几乎都是误触。给出对话框反而增加"我是否应该断开"的决策负担；一行静态提示文字已足够告知原因，不需要打断用户注意力。如果用户确实需要离开，正确路径是先在当前页面断开会话，再导航。

### 设备卡片展开/折叠自动行为

"首次连接成功后自动折叠" 需要监听 `connectionState` 变化，由 `LaunchedEffect` 驱动。边界条件：如果 Monitor 连接后用户手动展开了卡片，下次断开重连是否再次自动折叠？

建议：只在 `Idle → Monitoring` 的首次转换时触发一次自动折叠，之后尊重用户手动状态。用 `var hasAutoCollapsed by rememberSaveable` 记录是否已触发过。

---

## Risks

**风险 1：Hub startDestination 变更影响现有导航逻辑和测试**

当前 `AppShell.startDestination()` 直接返回 Monitor route（或基于 `debugLaunchRequest`）。引入 Hub 后，`startDestination` 需要根据是否有 `debugLaunchRequest` 决定跳过 Hub 直接进入特定页（原型 review 场景保持不变）。

缓解：`AppShell.startDestination()` 增加重载，review 场景路径不变。

**风险 2：全局设备 ID / 波特率提升后与现有 rememberSaveable 的冲突**

各任务页目前各有独立的 `rememberSaveable` 保存设备 ID 和波特率，提升后需要删除这些局部状态，改为接收参数。如果有测试直接依赖局部 state 的初始值，需要更新测试的入参。

**风险 3：CollapsibleContextCard 的 `AnimatedVisibility` 与父级 `weight(1f)` 布局冲突**

Monitor ConsolePanel 使用 `weight(1f)` 占满剩余空间。设备卡片展开/折叠时触发动画，可能引起 Console 高度跳变。

缓解：将设备卡片置于 Console 之上（当前已如此），展开动画方向向下推动 Console，Console 本身 `weight(1f)` 自适应。实际体验需要在设备上验证是否流畅。

**风险 4：SegmentedButton 在小屏幕上 4 段布局过紧**

`None` / `LF` / `CR` / `CRLF` 共 4 段，最长 4 字符，`labelSmall`（11sp）在 360dp 屏幕下不会截断。

**风险 5：固件包下载状态（`isPackageDownloading`）不在 `SessionOwner` 中，需要额外传入**

`PackageDownloadUiState.isDownloading` 当前只在 `AppShell` Flash composable 内使用，不经过 `MonitorSessionRuntime` / `SessionOwner`。`TaskDestinationScaffold` 需要新增 `isPackageDownloading: Boolean` 参数，由 AppShell 在 Flash 页的 composable 调用处传入（Monitor / Tunnel 页传 `false`）。

如果将来有其他异步操作（如本地包导入）也需要锁定导航，同样需要显式传参。建议统一为一个 `navigationLocked: Boolean` 参数，由各页 composable 自行计算并传入，而非在 `TaskDestinationScaffold` 内部推导。

**风险 6：命令回显前缀 `"> "` 与板子 prompt 视觉冲突**

如果板子返回内容恰好以 `> ` 开头（如 shell prompt），颜色会误用 primary。缓解：使用更具唯一性的前缀（如 `"→ "`）或改为专用颜色 + 无前缀标记（依赖条目元数据而非字符串匹配，Option B 方案）。可实测后调整。

---

## 实现范围

| 文件 | 改动内容 |
|------|---------|
| `AppDestination.kt` | 新增 `Home` destination |
| `SerialDefaultsStore.kt`（新增） | `SerialDefaultsStore` 接口 + `DataStoreSerialDefaultsStore` 实现 |
| `UsbSerialModels.kt` | 新增 `SerialParity`、`SerialStopBits` 枚举；新增 `SerialConnectionParams` data class |
| `AppShell.kt` | 新增 Hub composable；`globalSelectedDeviceId` / `globalBaudRateDraft` 状态提升（初始值从 Settings 读取）；`startDestination` 逻辑调整（保存后跳 Home）；`lastSentCommand` 状态；换行符 DataStore 读写；`onRecallLastCommand` 回调；Settings 导航回调传入 `TaskDestinationScaffold` |
| `TaskDestinationScaffold` | 移除底部 `TaskNavigationPill` 行；新增顶部返回按钮 + 页面标题行 + Settings 图标按钮；新增 `navigationLocked: Boolean` 参数驱动按钮禁用、锁定提示行和 `BackHandler` 拦截 |
| `TaskPages.kt` | 新增 `TaskSettingsBar` 组件（单栏 + 嵌入式主操作图标）；`CompactDevicePanel` / `EndpointContextPanel` / `TunnelStatusPanel` / `FlashProjectPanel` 改为 `TaskSettingsBar` content；移除 `TaskPrimaryButton` 底部按钮调用点 |
| `UsbMonitorScreen.kt` | `MonitorDevicePanel` 改为 `TaskSettingsBar` 展开内容；整体 Column 加 `Modifier.imePadding()`；移除 `MonitorPrimaryAction`；接收 `lastCommand` / `onRecallLastCommand` 参数 |
| `MonitorConsolePanel.kt` | SegmentedButton 换行符选择；命令回显颜色渲染；历史回调按钮 |
| `MonitorDevicePanel.kt` | 波特率改为 `ExposedDropdownMenuBox`（与 Hub、Settings 复用同一组件） |
| `MonitorSessionRuntime.kt` | `sendMonitorInput()` 追加 echo 行到 logs；`connect()` 接受可选 `SerialConnectionParams` |
| `ServiceConfigRoute.kt` / `AppShell.kt` | Settings 页新增 "Serial defaults" 卡片（波特率、换行符、数据位、校验位、停止位） |
| `MonitorInputChromeTest.kt` | 删除（`nextMonitorLineEnding` 不再需要） |
| `MonitorSessionRuntimeTest.kt` | 更新 send 断言加入 echo 行期望 |
| `FlashTaskPageTest.kt` 等 UI 测试 | 适配新的折叠卡片 testTag 结构 |

---

## 优先级建议

分批可独立交付：

1. **Monitor 交互改进**（Goal 6–10）：范围最小，收益最即时，不依赖导航改造。约 6h。
2. **设置页串口扩展**（Goal 5）：独立改动，不依赖其他批次；`SerialDefaultsStore` + Settings UI。约 3h。
3. **折叠卡片模式**（Goal 3）：引入 `CollapsibleContextCard`，先在三个任务页落地，不改导航。约 4h。
4. **Hub 首页 + 导航重构**（Goal 1–2 + 设备状态提升 Goal 4）：最大改动，依赖前两批不引入回退；Settings 访问入口随本批次落地。约 8h。

---

## Conclusion

当前任务页 chrome 过重的问题在移动端调试场景中会持续积累摩擦。本 proposal 通过三层改造解决：Hub 首页将设备配置从重复变为一次；折叠卡片将次要信息从常驻变为按需；Monitor 具体改进消除最高频的操作摩擦。三层改动可独立分批交付，风险可控。
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 docs/plans/ 下存在对应的 plan 文档
- [ ] #2 plan 的各 phase 已拆分为独立 backlog tasks
<!-- AC:END -->
