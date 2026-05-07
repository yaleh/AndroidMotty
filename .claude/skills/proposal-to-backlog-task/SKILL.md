# Proposal to Backlog Task

从需求讨论到可执行 backlog task 的完整流程。Proposal 内容写入 task description，Plan 内容写入 task implementation plan，backlog task 是唯一的文档载体，不创建独立的 proposal/plan 文件。

## Usage

```
/proposal-to-backlog-task <topic>
```

其中 `<topic>` 描述需要提案的功能/变更主题，以及上下文信息（背景讨论、已达成共识的方向）。

## Process

按顺序执行以下 5 个步骤，每步启动一个独立 Task agent，前一步完成后再启动下一步。

---

### Step 1 — 创建 Backlog Task（Proposal 阶段）

启动 Task agent，执行：

> 根据以下背景，创建一个 Draft 状态的 backlog task，description 包含完整的 proposal 内容：
>
> <topic>
>
> **Proposal 内容要求（写入 description）：**
> - 背景：为什么需要这个功能/变更，现状的问题
> - Goals：主要目标（列表）+ 非目标（列表）
> - Design：方案设计（引用现有代码和文档支撑论据）
> - Tradeoffs：关键权衡分析
> - Risks：风险及缓解措施
> - 不要实现代码，仅描述方案
>
> **Task 元数据：**
> - title：功能名称（英文，简洁）
> - status：`Draft`
> - labels：feature area（如 `ui`、`tunnel`、`flash`、`monitor` 等）
>
> **执行方式（内容可能超过 10000 字节，必须用 CLI 而非 MCP）：**
> 1. 将 proposal 内容写入临时文件 `/tmp/proposal-content.md`
> 2. 执行：
> ```bash
> backlog task create "<title>" \
>   --status "Draft" \
>   -l "<label>" \
>   --description "$(cat /tmp/proposal-content.md)" \
>   --plain
> ```
>
> 完成后输出：task ID（如 `task-12`）、task 文件路径。

---

### Step 2 — 架构师审查 Proposal（更新 Description）

等待 Step 1 完成后，启动 Task agent，执行：

> 以严苛架构师视角审查 Step 1 创建的 backlog task 的 description（proposal 内容），结合当前代码、文档和网络搜索，直接更新 description。
>
> **读取 task 内容：**
> ```bash
> backlog task view <task-id>
> ```
> 或直接读取 task 文件：`backlog/tasks/<task-file>.md`
>
> **审查要求：**
> - 检查方案的完整性、一致性、可行性
> - 对比现有代码，指出遗漏或冲突
> - 在线搜索相关最佳实践，验证方案合理性
> - 若发现重大问题，在 description 末尾追加"架构师审查意见"章节记录
>
> **更新方式（必须用 CLI）：**
> 1. 将更新后的完整 description 写入 `/tmp/updated-proposal.md`
> 2. 执行：
> ```bash
> backlog task edit <task-id> \
>   --description "$(cat /tmp/updated-proposal.md)" \
>   --plain
> ```

---

### Step 3 — 创建 Plan（写入 Implementation Plan）

等待 Step 2 完成后，启动 Task agent，执行：

> 根据已审查的 task description（proposal 内容），生成 plan 内容并写入该 task 的 implementation plan 字段。
>
> **读取当前 description：**
> ```bash
> backlog task view <task-id>
> ```
>
> **Plan 内容要求（写入 implementation plan）：**
> - 概述表格：Phase | 内容摘要 | 依赖
> - 每个 Phase 的 Stage 分解
> - 每个 Stage ≤200 行代码修改，每个 Phase ≤500 行
> - 每个 Phase 的验收标准（AC checklist）
> - 各 Phase/Stage 的依赖关系
> - 测试策略（TDD，覆盖率 ≥80%）
>
> **同时设置 task 的 acceptance criteria**（每个 Phase 对应一条，格式：`Phase N 完成：<验收摘要>`）：
> ```bash
> backlog task edit <task-id> --ac "Phase 1 完成：..." --ac "Phase 2 完成：..."
> ```
>
> **写入 plan（必须用 CLI）：**
> 1. 将 plan 内容写入 `/tmp/plan-content.md`
> 2. 执行：
> ```bash
> backlog task edit <task-id> \
>   --plan "$(cat /tmp/plan-content.md)" \
>   --plain
> ```

---

### Step 4 — 架构师审查 Proposal + Plan，设为 To Do

等待 Step 3 完成后，启动 Task agent，执行：

> 以严苛架构师视角审查 task 的 description（proposal）与 implementation plan（plan）的一致性，直接更新，完成后将状态改为 To Do。
>
> **读取完整 task 内容：**
> ```bash
> backlog task view <task-id>
> ```
>
> **审查要求：**
> - 检查 proposal 目标与 plan 实现路径对齐
> - 验证 Phase/Stage 划分的合理性（粒度、依赖顺序）
> - 确认代码量限制可执行
> - 若有不一致，同时更新 description 和/或 plan
>
> **更新方式（如有修改，必须用 CLI）：**
> ```bash
> # 更新 description（如需）
> backlog task edit <task-id> --description "$(cat /tmp/final-proposal.md)" --plain
>
> # 更新 plan（如需）
> backlog task edit <task-id> --plan "$(cat /tmp/final-plan.md)" --plain
> ```
>
> **审查通过后，将状态改为 To Do：**
> ```bash
> backlog task edit <task-id> --status "To Do" --plain
> ```

---

### Step 5 — 提交 Task 文件

等待 Step 4 完成后，启动 Task agent，执行：

> 提交 backlog task 文件到版本控制：
>
> ```bash
> # 确认 task 文件路径
> git status
>
> # 只提交 task 文件
> git add "backlog/tasks/<task-file>.md"
> git commit -m "feat(<slug>): add backlog task for <title>"
> ```
>
> 要求：
> - 只提交 backlog task 文件，不提交其他文件
> - commit message 使用 `feat:` 前缀（task 是功能意图的声明）
> - 提交前用 `backlog task list --plain` 确认 task 状态为 To Do

---

## Constraints

```
require(topic != "") ∧
require(backlog/ exists ∧ backlog mcp configured) ∧
sequential(step1 → step2 → step3 → step4 → step5) ∧
each_step = Task agent (isolated) ∧
forbid(parallel_steps) ∧
forbid(skip_architect_review) ∧
forbid(creating_separate_proposal_or_plan_files) ∧
forbid(mcp_tools_for_description_or_plan)  // 内容超过 10000 字节上限，必须用 CLI
forbid(commit_other_files)
```

## Output

```
outputs = {
  backlog_task: backlog/tasks/<task-file>.md
                  status    = To Do
                  description      = proposal 全文（含架构师审查意见）
                  implementation_plan = plan 全文
                  acceptance_criteria = Phase 级验收 checklist
  git_commit:   commit hash + message
}
```
