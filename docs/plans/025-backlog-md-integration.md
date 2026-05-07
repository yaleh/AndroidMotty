# Plan 025: Backlog.md 集成

**对应 Proposal：** `docs/proposals/proposal-backlog-md-integration.md`  
**日期：** 2026-05-07  
**状态：** Draft

---

## 概述

本 plan 将 Backlog.md 集成作为 Layer 3（Execution Runtime）引入项目，分 4 个 Phase 完成安装、配置、指引文档创建和初始任务填充：

| Phase | 内容摘要 | 依赖 |
|-------|---------|------|
| Phase 1 | 安装 Backlog.md，运行 `backlog init`（MCP 路径），配置 `autoCommit: false` 和 `Blocked` 状态 | 无 |
| Phase 2 | 手动创建 `CLAUDE.md`，写入本项目特有的 agent workflow 指引 | Phase 1 |
| Phase 3 | 为 plan 023 的 4 个 phase 创建 backlog tasks，为 Monitor UX 创建占位 task，设置依赖关系 | Phase 1（与 Phase 2 并行可行） |
| Phase 4 | 提交 `backlog/` 和 `CLAUDE.md` 到版本控制 | Phase 2、Phase 3 |

**注：** 本 plan 为配置/初始化类工作，无源代码改动，不适用 TDD 策略，改用明确的验证命令替代。

---

## Phase 1：安装与初始化

### Stage 1-A：安装 Backlog.md

选择以下任一方式安装：

```bash
# 方式一：npm 全局安装
npm i -g backlog.md

# 方式二：Homebrew（macOS/Linux）
brew install backlog-md
```

安装完成后验证：

```bash
backlog --version
```

**验收：** 命令输出版本号，无报错。

---

### Stage 1-B：运行 `backlog init`（MCP 路径）

在项目根目录执行初始化：

```bash
cd /home/yale/work/AndroidMotty
backlog init
```

向导中选择 **MCP connector（推荐）** 路径，该路径将：

1. 创建 `backlog/` 目录
2. 创建 `backlog/config.yml`
3. 自动执行（或提示手动执行）`claude mcp add backlog --scope user -- backlog mcp start`

**若向导未自动注册 MCP server，手动执行：**

```bash
claude mcp add backlog --scope user -- backlog mcp start
```

**注意：** MCP 路径**不生成 CLAUDE.md**，agent workflow 指引通过 MCP resource `backlog://workflow/overview` 动态提供。CLAUDE.md 将在 Phase 2 手动创建。

---

### Stage 1-C：配置 `autoCommit` 和 `Blocked` 状态

**配置 `autoCommit: false`：**

`autoCommit: false` 是 Backlog.md 的默认值，显式写入 `backlog/config.yml` 以记录意图：

```bash
# 确认或手动编辑 backlog/config.yml，确保包含：
# autoCommit: false
```

验证当前配置：

```bash
backlog config list
```

**配置 `Blocked` 状态：**

`Blocked` 不是 Backlog.md 内置状态（默认仅有 `To Do`、`In Progress`、`Done`），需显式添加：

```bash
backlog config set statuses "To Do,In Progress,Done,Blocked"
```

验证配置已生效：

```bash
backlog config list
# 应看到 statuses 包含 Blocked
```

---

### Stage 1-D：验证 MCP 连接

在 Claude Code 会话中运行：

```
claude mcp list
```

**验收标准：**

- `backlog/` 目录存在，包含 `config.yml`
- `backlog task list` 可执行（返回空列表，无报错）
- `claude mcp list` 输出中可见 `backlog` server
- `backlog config list` 显示 `statuses` 含 `Blocked`，`autoCommit` 为 `false`

---

## Phase 2：CLAUDE.md 创建

**依赖：** Phase 1 完成

### Stage 2-A：创建 CLAUDE.md

在项目根目录手动创建 `CLAUDE.md`，写入本项目特有的 agent workflow 约定。

**文件路径：** `/home/yale/work/AndroidMotty/CLAUDE.md`

**文件内容：**

```markdown
## Backlog Workflow

在开始任何实现工作前，通过 MCP 查询当前执行状态：

1. 读取 `backlog://workflow/overview`（或调用 `backlog.get_backlog_instructions()`）了解完整 workflow
2. `backlog task list -s "In Progress"` — 检查是否有进行中的任务
3. `backlog task list -s "To Do"` — 查看待执行任务列表
4. 选择最高优先级且依赖已满足的任务，将状态改为 `In Progress`

执行过程中：

- 在 task 的 Implementation Notes 追加关键决策和发现
- 每完成一个 acceptance criteria 条目，用 MCP 更新 checklist
- 遇到 plan 文档未覆盖的歧义，将任务改为 `Blocked` 并描述阻塞原因，不要自行决策

完成时：

- 确认所有 AC 已满足
- 将状态改为 `Done`
- 注明对应的 git commit hash

Layer 1/2 文档（proposals/ 和 plans/）只读，不修改。
如果执行过程中发现 plan 有误，记录在 task notes 中，向人类报告，等待 plan 修订。
```

**注：** 此文件只包含本项目特有约定（Layer 1/2 只读规则、Blocked 状态处理）。通用 Backlog.md 指引通过 MCP resource `backlog://workflow/overview` 动态提供，不写入此文件以避免重复维护。

**验收标准：**

- `CLAUDE.md` 文件存在于项目根目录
- 文件包含 `## Backlog Workflow` 章节
- 文件包含对 `Blocked` 状态的处理说明
- 文件包含"Layer 1/2 文档只读"约定

---

## Phase 3：初始 Backlog 填充

**依赖：** Phase 1 完成（与 Phase 2 可并行）

### Stage 3-A：创建 plan 023 的 4 个 phase tasks

以下命令在项目根目录执行。每个 `backlog task create` 调用创建一个 task 文件。

**Task 1 — Plan 023 Phase 1（DebugLaunchRequest 扩展）：**

```bash
backlog task create \
  --title "Plan 023 Phase 1 — DebugLaunchRequest extension" \
  --status "To Do" \
  --labels "plan-023,phase-1" \
  --description "实现 DebugLaunchRequest 的扩展。对应 plan 文档：docs/plans/023-debug-interface-enhancement.md Phase 1。" \
  --ac "DebugLaunchRequest 扩展完整实现" \
  --ac "单元测试全部通过" \
  --ac "不破坏现有 instrumented tests"
```

**Task 2 — Plan 023 Phase 2（AppShell LaunchedEffect 扩展）：**

```bash
backlog task create \
  --title "Plan 023 Phase 2 — AppShell LaunchedEffect extension" \
  --status "To Do" \
  --labels "plan-023,phase-2" \
  --description "扩展 AppShell 的 LaunchedEffect。对应 plan 文档：docs/plans/023-debug-interface-enhancement.md Phase 2。依赖 Phase 1 和 Phase 3 完成后执行。" \
  --ac "AppShell LaunchedEffect 扩展完整实现" \
  --ac "单元测试全部通过" \
  --ac "不破坏现有 instrumented tests"
```

**Task 3 — Plan 023 Phase 3（DebugDiagnostics logs push 与 dump 扩展）：**

```bash
backlog task create \
  --title "Plan 023 Phase 3 — DebugDiagnostics logs push and dump extension" \
  --status "To Do" \
  --labels "plan-023,phase-3" \
  --description "扩展 DebugDiagnostics 的 logs push 和 dump 功能。对应 plan 文档：docs/plans/023-debug-interface-enhancement.md Phase 3。可与 Phase 1 并行执行。" \
  --ac "DebugDiagnostics logs push 和 dump 扩展完整实现" \
  --ac "单元测试全部通过" \
  --ac "不破坏现有 instrumented tests"
```

**Task 4 — Plan 023 Phase 4（Nonce 文档）：**

```bash
backlog task create \
  --title "Plan 023 Phase 4 — Nonce usage documentation" \
  --status "To Do" \
  --labels "plan-023,phase-4" \
  --description "撰写 Nonce 使用约定文档。对应 plan 文档：docs/plans/023-debug-interface-enhancement.md Phase 4。完全独立，可随时执行。" \
  --ac "Nonce 使用约定文档已创建" \
  --ac "文档内容涵盖 proposal 中规定的所有约定"
```

---

### Stage 3-B：创建 Monitor UX 占位 task

```bash
backlog task create \
  --title "Monitor UX Restructuring — create plan first" \
  --status "To Do" \
  --labels "monitor-ux,needs-plan" \
  --description "proposal-monitor-ux-improvements 已审查通过，但尚无对应 plan。此 task 为占位记录，需人类介入创建 plan 后才能拆分执行任务。对应 proposal：docs/proposals/proposal-monitor-ux-improvements.md。" \
  --ac "docs/plans/ 下存在对应的 plan 文档" \
  --ac "plan 的各 phase 已拆分为独立 backlog tasks"
```

---

### Stage 3-C：设置 task 依赖关系

创建完成后，通过 `backlog task list` 查看 task ID，然后设置依赖：

```bash
# 查看所有 task 及其 ID
backlog task list

# Phase 2 依赖 Phase 1 和 Phase 3（假设 ID 分别为 task-1、task-2、task-3）
# --depends-on 支持逗号分隔的多个 ID，一条命令即可设置所有依赖
backlog task edit task-2 --depends-on task-1,task-3

# Phase 3 与 Phase 1 并行（无需设置依赖，两者均无前置要求）
# Phase 4 完全独立（无需设置依赖）
```

**注：** 实际执行时以 `backlog task list` 输出的真实 task ID 为准。`--dep` 是 `--depends-on` 的简写，二者等价。

---

**验收标准：**

- `backlog task list` 返回 5 个 task，状态均为 `To Do`
- `backlog board` 的 `To Do` 列显示 5 个 task
- task-2（Phase 2）的 `dependencies` 字段包含 task-1 和 task-3 的 ID
- task-3（Phase 3）无 `dependencies`（与 task-1 并行）
- task-4（Phase 4）无 `dependencies`（完全独立）
- Monitor UX 占位 task 的 `label` 含 `needs-plan`

---

## Phase 4：提交

**依赖：** Phase 2、Phase 3 全部完成

### Stage 4-A：确认文件状态并提交

**提交前确认：**

```bash
# 确认 backlog/ 目录不在 .gitignore 中
grep -n "backlog" /home/yale/work/AndroidMotty/.gitignore
# 若存在忽略规则，需移除

# 确认待提交文件
git status
# 应看到：backlog/、CLAUDE.md 为未跟踪文件
```

**暂存并提交：**

```bash
git add backlog/ CLAUDE.md
git commit -m "chore(backlog): initialize Backlog.md as Layer 3 execution runtime"
```

**验收标准：**

- commit 存在（`git log --oneline -1` 显示该 commit）
- `git show --name-only HEAD` 显示 `backlog/` 目录下的文件和 `CLAUDE.md` 均已纳入
- `backlog/config.yml` 在 commit 中（验证 git-native 特性：config 随仓库可追溯）
- 5 个 task 文件（`backlog/task-*.md`）在 commit 中

---

## 文件变更汇总

| 文件/目录 | Phase | 改动类型 |
|----------|-------|---------|
| `backlog/`（新建） | Phase 1 | `backlog init` 创建，包含 `config.yml` 和 task 文件 |
| `backlog/config.yml`（新建） | Phase 1 | `autoCommit: false`（显式记录意图）；`statuses` 含 `Blocked` |
| `CLAUDE.md`（新建） | Phase 2 | 手动创建，包含本项目特有 agent workflow 约定 |
| `backlog/task-*.md`（新建，5 个） | Phase 3 | plan 023 四个 phase + Monitor UX 占位 task |
| `.gitignore` | Phase 4（检查） | 确认 `backlog/` 未被忽略（只读确认，通常无需修改） |

---

## 验证步骤汇总

| 步骤 | 命令 | 预期结果 |
|------|------|---------|
| Backlog.md 已安装 | `backlog --version` | 输出版本号 |
| MCP server 已注册 | `claude mcp list` | 列表中含 `backlog` |
| `Blocked` 状态已配置 | `backlog config list` | `statuses` 含 `Blocked` |
| `autoCommit` 已关闭 | `backlog config list` | `autoCommit: false` |
| task list 可用 | `backlog task list` | 返回 5 个 `To Do` tasks |
| board 可用 | `backlog board` | `To Do` 列显示 5 个 tasks |
| CLAUDE.md 存在 | `ls CLAUDE.md` | 文件存在 |
| 已提交版本控制 | `git show --name-only HEAD` | 含 `backlog/` 和 `CLAUDE.md` |
