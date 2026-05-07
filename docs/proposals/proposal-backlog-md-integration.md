# Proposal: Backlog.md 集成

**状态：** Draft  
**日期：** 2026-05-07  
**范围：** 在本项目引入 Backlog.md 作为 Layer 3（Execution Runtime），将 plan 执行状态从会话内隐式 context 迁移到跨会话持久化的 MCP-native 任务系统  
**相关文档：** `docs/human-attention-scheduling-analysis.md`

---

## 背景

本项目已建立完整的两层决策文档体系：

- **Layer 1（proposals/）**：捕获 why、约束、tradeoff、验收边界
- **Layer 2（plans/）**：将 proposal 拆解为 phase、checkpoint、TDD 策略、回滚点

但 **Layer 3（执行运行时）** 目前不存在。执行状态活在会话 context 里：

```
plan 批准
  ↓
Claude Code 会话内执行
  ↓
会话结束
  ↓
状态消失 → 下次会话需人类重新同步 context
```

后果：

1. **过夜/离线期间 agent 无法自主推进**：没有持久化的"下一步是什么"，agent 无法在新会话中独立判断当前执行状态
2. **approved plan 积压**：`proposal-monitor-ux-improvements`（Task Shell UX Restructuring）等 proposal 已批准但无对应执行状态层，需要人类主动记忆并触发
3. **执行证据只在 git log 里**：要了解某个 phase 的执行进度，必须读 commit history，而不能查询运行时状态

Backlog.md 是一个专为 human-AI 协作设计的 git-native 任务系统，通过 MCP 将执行状态直接暴露给 Claude Code，正好填补 Layer 3 的空缺。

---

## Goals

主要目标：

1. 安装并初始化 Backlog.md，建立 `backlog/` 目录作为 Layer 3 的持久化存储
2. 将 MCP server 连接到 Claude Code（user scope），使 Claude 能通过 MCP 工具查询和更新任务状态
3. 建立 plan → backlog task 的映射约定：每个 plan phase 对应一个或多个 backlog task，携带 acceptance criteria
4. 在 CLAUDE.md 中记录 agent workflow：如何从 backlog 读取当前状态、如何在执行过程中更新任务、如何标记 phase 完成
5. 将已批准但未执行的 plan（如 plan 023 剩余部分、`proposal-monitor-ux-improvements`）补录为 backlog tasks

非目标：

- 不用 Backlog.md 管理 proposal 或 plan 文档——proposals/ 和 plans/ 保持独立，不塞进 task description
- 不替换现有的 git commit 纪律——backlog task 是执行状态层，git commit 仍是最终 audit trail
- 不引入 web UI 或 kanban 作为主要工作界面——MCP 和 CLI 是 agent 的 protocol layer
- 不强制"one task per session"——本项目使用并行 Task agent 模式，单 session 可完成多个 task
- 不将 backlog task 作为 human 的主要注意力管理工具——它是 agent-facing 的运行时状态

---

## Design

### 1. 安装与初始化

```bash
# 安装（选其一）
npm i -g backlog.md
brew install backlog-md

# 在项目根目录初始化
cd /home/yale/work/AndroidMotty
backlog init
```

`backlog init` 时选择 MCP 集成模式，它会：

- 创建 `backlog/` 目录（任务文件存放位置）
- 创建 `backlog/config.yml`（项目配置）
- **自动运行 `claude mcp add backlog --scope user -- backlog mcp start`**，完成 MCP server 注册

> **重要：** MCP 集成路径**不生成 CLAUDE.md**。agent 的 workflow 指引通过 MCP resource `backlog://workflow/overview`（或调用 `backlog.get_backlog_instructions()`）在运行时动态读取，而非写入本地文件。只有在 `backlog init` 中选择 **"CLI commands（legacy）"** 路径时，才会生成 CLAUDE.md / AGENTS.md 等指令文件。本 proposal 选择 MCP 路径，因此**需要单独手动创建 CLAUDE.md**，注入本项目特有约定（详见第 5 节）。

如需手动注册（跳过 `backlog init` 向导中的自动配置步骤）：

```bash
claude mcp add backlog --scope user -- backlog mcp start
```

`--scope user` 使 MCP server 对该用户的所有项目均可用，不限于本仓库。

### 2. 文件结构

```
AndroidMotty/
├── backlog/
│   ├── config.yml
│   ├── task-1 - Plan 023 Phase 1: DebugLaunchRequest extension.md
│   ├── task-2 - Plan 023 Phase 2: AppShell LaunchedEffect extension.md
│   ├── task-3 - Plan 023 Phase 3: DebugDiagnostics logs push and dump.md
│   ├── task-4 - Plan 023 Phase 4: Nonce documentation.md
│   └── task-5 - Monitor UX Restructuring: create plan first.md
├── docs/
│   ├── proposals/     ← Layer 1：不变
│   └── plans/         ← Layer 2：不变
├── CLAUDE.md          ← 手动创建，包含本项目特有的 agent workflow 约定
└── ...
```

> **注：** `backlog/docs/` 子目录不是 `backlog init` 的默认生成物，而是通过 `backlog doc create` 命令按需创建的文档目录。初始化时不会自动生成。

**关键约定：** task 文件只通过 CLI 或 MCP 工具操作，不直接 vim/Edit。原因是 YAML frontmatter 有结构化约束，手动编辑容易导致状态不一致。

### 3. Task 文件格式

每个 task 是一个 Markdown 文件，YAML frontmatter 管理结构化元数据：

```yaml
---
id: task-1
title: Plan 023 Phase 1 — MonitorActivity debug entrypoints
status: To Do
assignee: []
created_date: '2026-05-07 15:00'
labels: [plan-023, phase-1]
dependencies: []
---

## Description

实现 MonitorActivity 的 semantic debug entrypoints（§1–§2 of plan 023）。

对应 plan 文档：`docs/plans/023-debug-interface-enhancement.md` Phase 1。

## Acceptance Criteria

- [ ] `DebugEntrypoint` sealed interface 定义完整
- [ ] `MonitorActivity` 暴露 `debugEntrypoints()` 方法
- [ ] 单元测试全部通过
- [ ] 不破坏现有 instrumented tests

## Implementation Notes

<!-- agent 在执行过程中追加笔记 -->
```

**Status 状态机：**

```
To Do → In Progress → Done
         ↓
       Blocked（人类介入）
```

- `To Do`：已创建，等待执行
- `In Progress`：agent 正在执行
- `Done`：acceptance criteria 全部满足，git commit 已创建
- `Blocked`：遇到 proposal/plan 未覆盖的歧义，需要人类决策

> **重要：** `Blocked` **不是** Backlog.md 的内置状态。默认 `statuses: [To Do, In Progress, Done]`。要使用 `Blocked`，需在初始化后执行：
> ```bash
> backlog config set statuses "To Do,In Progress,Done,Blocked"
> ```
> 或在 `backlog/config.yml` 中手动添加 `statuses: [To Do, In Progress, Done, Blocked]`。若不配置直接将 task status 改为 `Blocked`，该 status 值仍会被保存到 frontmatter，但 `backlog board` 上不会显示对应列（任务会被归入"未知状态"或不显示）。

### 4. Plan → Backlog Task 映射约定

Plan phase 到 backlog task 的映射是 **1 phase → 1 task**（简单情况）或 **1 phase → N tasks**（phase 内有明显独立子任务时）。

映射原则：

| Plan 中的概念 | Backlog Task 中的对应 |
|---|---|
| Phase 标题 | task title（含 plan 编号） |
| Phase 的 TDD 策略和 Stage | description（简述），AC 覆盖关键验收点 |
| Phase 的验收标准 | acceptance criteria checklist |
| Phase 的依赖关系 | `dependencies: [task-N]` |
| Plan 文档路径 | description 中的 `对应 plan 文档：` 引用 |

**不要把整个 plan 内容复制进 task**——task description 只需足够让 agent 找到 plan 并理解当前 phase 的范围。完整的 TDD 策略、受影响文件表格、Tradeoffs 都在 plan 文档里，agent 通过引用路径读取。

### 5. Agent Workflow（CLAUDE.md 指引内容）

选择 MCP 集成路径时，`backlog init` **不生成 CLAUDE.md**，通用 agent 指引通过 MCP resource `backlog://workflow/overview` 在运行时提供。因此需要**手动创建 CLAUDE.md**，仅包含本项目特有的约定（不需要重复 Backlog.md 的通用指引，agent 通过 MCP 读取即可）：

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

### 6. 初始 Backlog 填充

初始化后，需要将已批准但未执行的工作录入 backlog：

**立即录入：**

| Task | 来源 | 状态 |
|---|---|---|
| Plan 023 Phase 1 — DebugLaunchRequest 扩展 | `plans/023` P1 | To Do |
| Plan 023 Phase 2 — AppShell LaunchedEffect 扩展 | `plans/023` P2 | To Do（依赖 P1、P3） |
| Plan 023 Phase 3 — DebugDiagnostics logs push 与 dump 扩展 | `plans/023` P3 | To Do（与 P1 并行） |
| Plan 023 Phase 4 — Nonce 使用约定文档 | `plans/023` P4 | To Do（独立） |
| Monitor UX Restructuring — 创建 plan | `proposals/proposal-monitor-ux-improvements` 需先出 plan | To Do（需人类介入创建 plan 后再拆 tasks） |

> **Plan 024 状态说明：** plan 024（Tunnel Session Info and Event Log）已于 2026-05-07 **全部执行完毕**（Phase 1: commit `490d518`、Phase 2: commit `ce2d86b`、Phase 3: commit `0405c52`）。无需录入 backlog 任务，可直接归档或在初始化后作为 Done 任务存档以供参考。
>
> **Plan 023 task 粒度说明：** plan 023 有 4 个相对独立的 phase（P1/P3 可并行，P4 完全独立），且都是短小的单次会话可完成的工作量，因此按 phase 粒度（4 个 task）录入。不按 stage 粒度拆分（避免 task 数量过多）。

**每次批准新 plan 后：** 立即为每个 phase 创建对应 backlog task，然后人类离开，agent 可自主推进。

### 7. 与 Parallel Task Agent 模式的兼容

Backlog.md 官方建议"one task per session"，是为了避免多 agent 并发修改同一任务文件产生冲突。本项目的并行 Task agent 模式与此不冲突，前提是：

- **并行 agents 处理不同 task**：每个 Task agent 认领并持有一个独立的 backlog task
- **同一 task 内的并行**：task 内的代码实现可以并行（如 TDD 的 test/impl 并行），但状态更新（In Progress → Done）只由主 agent 执行
- **依赖顺序**：有 `dependencies` 的 task 严格串行，无依赖的 task 可并行执行

### 8. 自主触发方向（设计约束）

当前 plan 执行需要人类触发，这是一个过渡性约束（计算资源有限、价值优先级需判断）。Backlog.md 集成后，task 状态可查询，为未来自主触发机制提供基础：

评估机制所需的信息（应在 task 创建时填入）：

- **labels**：标注 plan 编号、feature area、risk level（`risk:low/medium/high`）
- **priority**（Backlog.md 支持）：反映相对执行优先级
- **dependencies**：已满足的依赖列表

未来的触发机制可以查询 `status=To Do && dependencies=satisfied && risk=low` 的任务集合，在合适条件下自主启动执行。**这一机制不是本 proposal 的范围**，但 task 创建约定应为其预留字段。

---

## 受影响文件

| 文件/目录 | 改动内容 |
|---|---|
| `backlog/`（新建） | Backlog.md 任务文件目录，由 `backlog init` 创建 |
| `backlog/config.yml`（新建） | 项目配置：`autoCommit: false`，关闭自动 commit，保持与现有 git 工作流一致 |
| `CLAUDE.md`（新建） | 手动创建；仅包含本项目特有约定（Layer 1/2 只读规则、Blocked 状态处理）；通用 Backlog.md 指引通过 MCP resource 动态提供，不写入此文件 |
| `.gitignore` | 确认 `backlog/` 被纳入版本控制（不忽略）；`backlog/config.yml` 需提交 |
| `docs/proposals/` | 不变 |
| `docs/plans/` | 不变 |

---

## 测试范围

Backlog.md 本身无需应用层测试。验证点：

- `backlog task list` 返回预期任务列表
- `claude mcp add backlog --scope user -- backlog mcp start` 连接成功，Claude Code 可通过 MCP 查询任务
- 在一次 Claude Code 会话中创建任务、更新状态、追加 notes，下次会话通过 MCP 查询状态一致
- 任务文件提交到 git 后，在新 clone 的环境中 `backlog task list` 仍可读取（验证 git-native 特性）

---

## Tradeoffs

### Backlog.md MCP vs 原生 Claude Code Task tools

Claude Code 内置了 `TaskCreate`/`TaskUpdate` 工具，本项目已在使用（64 次）。二者的根本区别：

| 维度 | Claude Code 内置 Tasks | Backlog.md MCP |
|---|---|---|
| 持久化 | 会话内，不跨 session | git-native，永久持久 |
| 可查询性 | 仅当前会话可见 | 任何 Claude Code 会话均可通过 MCP 查询 |
| Human 可见性 | 不可见 | `backlog board` 或直接读 markdown |
| Agent protocol | Claude Code 专有 | MCP，跨 agent（Claude/Codex/Gemini）兼容 |
| 与 git 的集成 | 无 | 任务文件是 git 对象，有 history |

Claude Code 内置 Tasks 继续用于**当前会话内的临时步骤拆分**（不需要跨 session 的短任务），Backlog.md 用于**跨 session 的 plan phase 执行状态**。二者共存，不替换。

### `autoCommit: false` vs `autoCommit: true`

Backlog.md 支持在任务状态变更时自动 commit。本项目关闭此选项（`autoCommit: false`），原因：

- 现有工作流要求 commit message 有明确语义（`feat:`、`fix:` 等 conventional commit 格式）
- 自动 commit 会产生大量"update task status"类型的 noise commits
- git history 作为 audit trail 的价值会下降

状态变更只在 markdown 文件中更新，由 agent 在 phase 完成时一起提交到有语义的 commit 中，或作为独立的 `chore(backlog): update task status` commit。

### task 粒度：phase 级 vs stage 级

本项目的 plan 通常分 2–3 个 phase，每个 phase 再分 2–4 个 stage（如 plan 024 的 Phase 1 有 Stage 1-A、1-B、1-C）。

选择 **phase 级**（而非 stage 级）作为 task 粒度，理由：

- Stage 是 phase 内的实现细节，已在 plan 文档中详细描述，不需要在 backlog 中重复
- Phase 级 task 的 acceptance criteria 对应 phase checkpoint，是人类真正关心的验收边界
- Stage 级会产生 6–12 个 task（对于一个三 phase plan），管理开销超过收益

例外：如果某个 phase 内的 stage 之间有跨天执行的可能（即 agent 执行 stage 1-A 后停止，下次会话继续 stage 1-B），则拆为 stage 级 task。

---

## Risks

**风险 1：`backlog init` 覆盖现有 CLAUDE.md**

MCP 集成路径**不生成 CLAUDE.md**，因此本风险在该路径下不存在。

如果将来切换到 CLI 路径（legacy）或重新运行 `backlog init` 并选择 CLI 路径，可能覆盖已手动创建的 CLAUDE.md。缓解：将 CLAUDE.md 提交到 git，任何覆盖都可以通过 `git diff` 和 `git checkout` 恢复。

**风险 2：并行 Task agent 对同一 backlog task 文件的并发写入**

Backlog.md 不提供文件级锁。若两个并行 agent 同时更新同一 task 文件，会产生 git merge conflict（YAML frontmatter 的 `status` 字段冲突）。缓解：并行 agent 处理不同 task（每个 agent 认领一个独立 task），状态更新只在 phase 完成时发生（低频），冲突概率极低。

**风险 3：task 文件积累导致 `backlog/` 目录膨胀**

随着项目进行，completed task 会留在 `backlog/` 目录。Backlog.md 提供 `backlog task archive` 将完成的任务归档。约定：每次 plan 完成后将对应 tasks archive，保持活跃 task 列表干净。

**风险 4：Backlog.md 的"无原生依赖系统"限制**

调研确认 Backlog.md 的 `dependencies` 字段存在于 YAML frontmatter，但没有自动阻止执行有未满足依赖的 task 的机制——这是 agent 的职责（读取依赖字段，检查依赖 task 是否 Done，再决定是否开始）。缓解：在 CLAUDE.md 的 agent 指引中明确要求 agent 在开始 task 前检查 `dependencies` 字段。

---

## Conclusion

Backlog.md 填补了本项目 Layer 3 的空缺，以最小的引入成本（安装 + `backlog init` + MCP 连接 + CLAUDE.md 补充）实现了执行状态的跨 session 持久化。

核心价值：

- **Agent 在新 session 开始时不再需要人类重新同步 context**——通过 MCP 查询即可知道"当前待执行 Plan 023 Phase 1，Phase 2 依赖 Phase 1/3"
- **Approved plan 不再需要人类主动记忆和触发**——backlog task 的存在本身就是执行意图的持久化声明
- **为未来自主触发机制提供数据基础**——task 的 status、labels、dependencies、priority 字段构成了评估机制所需的结构化输入

与现有 proposal/plan 体系的关系保持清晰：proposals/ 和 plans/ 是 Layer 1/2（决策冻结层），Backlog.md 是 Layer 3（执行运行时），二者职责不重叠。

---

## 架构师审查意见

**审查日期：** 2026-05-07

---

### 问题 1（已修正）：`backlog init` MCP 路径不生成 CLAUDE.md

**原文：** "生成或更新 `CLAUDE.md`，注入 agent workflow 指引"

**实际行为（官方文档确认）：** `backlog init` 有三条路径：
1. **MCP connector（推荐）**：通过 `claude mcp add` 注册 MCP server，agent 指引通过 `backlog://workflow/overview` resource 动态提供，**不生成 CLAUDE.md**。
2. **CLI commands（legacy）**：生成 CLAUDE.md / AGENTS.md 等指令文件。
3. **Skip**：不做 AI 集成。

本 proposal 选择 MCP 路径，因此 CLAUDE.md **必须手动创建**，不由 `backlog init` 生成。

**修正影响：** Design 第 1 节（初始化描述）、第 2 节（文件结构注释）、第 5 节（章节导语）、受影响文件表格、Risks 风险 1，均已更新。

---

### 问题 2（已修正）：`Blocked` 不是 Backlog.md 内置状态

**原文：** Task 文件格式示例和状态机图示均将 `Blocked` 作为可用状态，未说明需要配置。

**实际行为（官方文档确认）：** 默认 `statuses: [To Do, In Progress, Done]`，不含 `Blocked`。如果不显式配置而直接写入 `status: Blocked`，frontmatter 会保存该值，但 `backlog board` 上不会显示对应列。

**修正：** 在 Status 状态机段落后追加配置说明：需通过 `backlog config set statuses "To Do,In Progress,Done,Blocked"` 或直接编辑 `backlog/config.yml` 添加。

---

### 问题 3（已修正）：初始 Backlog 填充的任务列表不准确

**原文：** 仅列出 "Plan 023 Phase 1" 和 "Plan 023 Phase 2" 两个任务，与 plan 023 的实际 phase 结构不符（plan 023 共 4 个 phase：P1、P2、P3、P4，其中 P1/P3 可并行，P4 独立）。

**实际 plan 023 结构：** P1（DebugLaunchRequest 扩展）、P2（AppShell LaunchedEffect，依赖 P1+P3）、P3（DebugDiagnostics 扩展，与 P1 并行）、P4（Nonce 文档，完全独立）。

**修正：** 初始 Backlog 填充表格改为 4 个任务，与 plan 023 的 phase 结构对齐；补充 plan 024 已全部执行完毕的说明（commits `490d518`、`ce2d86b`、`0405c52`），无需录入任务。

---

### 问题 4（已修正）：文件结构中的 `backlog/docs/` 注释错误

**原文：** `└── docs/ ← backlog 内部 workflow 文档（backlog init 生成）`

**实际行为：** `backlog/docs/` 是通过 `backlog doc create` 命令按需创建的目录，不是 `backlog init` 的默认生成物。

**修正：** 从文件结构图中移除 `docs/` 条目，并在下方添加注释说明。

---

### 验证通过的关键点

| 主张 | 验证结论 |
|---|---|
| MCP 安装命令 `claude mcp add backlog --scope user -- backlog mcp start` | **正确**，与官方文档完全吻合 |
| `autoCommit: false` 是有效配置项 | **正确**，且 `false` 是默认值，无需显式设置（设置后等于重申默认行为，可在受影响文件表格中注明这一点） |
| `dependencies` 字段存在但无自动阻断机制 | **正确**，需 agent 自行检查 |
| `backlog task archive` 用于归档完成任务 | **正确** |
| plan 023 未执行 | **确认**，git log 中无相关 commits |
| plan 024 已全部执行 | **确认**，三个 phase 对应 commits 均已合入当前分支 |
| `backlog task list -s "In Progress"` 和 `-s "To Do"` 语法 | **正确**，与 CLI-INSTRUCTIONS.md 一致 |

---

### 遗留问题（需要人类决策）

1. **`autoCommit: false` 是否需要显式写入 config.yml？** 默认值即为 `false`，显式配置是为了让人类一眼看到"这是故意关闭的"意图记录。建议保留（文档价值），但需要决定是否在受影响文件表格中更新描述（从"关闭自动 commit"改为"重申默认值以明确意图"）。

2. **MCP 路径下 `backlog init` 是否自动执行 `claude mcp add` 还是仅提示用户手动执行？** 官方文档表述为"auto-configures Claude Code"，但具体实现（自动写入 MCP 配置文件 vs 打印命令让用户执行）在 backlog.md 尚未安装的情况下无法通过实际运行验证。建议在执行 `backlog init` 时仔细观察向导行为，确认是否需要额外手动步骤。

3. **`proposal-monitor-ux-improvements` 对应的 task 粒度：** 该 proposal 尚无 plan，当前录入为"需要先创建 plan"的元任务。这个 task 本身无法被 agent 执行（因为创建 plan 是人类决策），只是一个占位记录。是否值得创建这样的占位 task，还是等 plan 创建后再录入实际执行任务？
