# Proposal to Backlog Task

从需求讨论到可执行 backlog task 的完整流程：Proposal 创建、架构师审查、Plan 创建、一致性审查、Backlog Task 创建、文档提交。每步独立由 Task agent 执行。

## Usage

```
/proposal-to-backlog-task <topic>
```

其中 `<topic>` 描述需要提案的功能/变更主题，以及上下文信息（背景讨论、已达成共识的方向）。

## Process

按顺序执行以下 6 个步骤，每步启动一个独立 Task agent，前一步完成后再启动下一步。

### Step 1 — 创建 Proposal 文档

启动 Task agent，执行：

> 根据以下背景，在 `docs/proposals/` 下创建 proposal 文档：
>
> <topic>
>
> 要求：
> - 文件命名：`proposal-<slug>.md`（slug 为主题的英文短横线形式）
> - 包含：背景、目标、方案设计、权衡分析、风险
> - 引用现有代码和文档支撑论据
> - 不要实现代码，仅输出文档
> - 完成后输出：proposal 文件路径和 slug

### Step 2 — 架构师审查 Proposal

等待 Step 1 完成后，启动 Task agent，执行：

> 以一个严苛的架构师的视角，结合当前代码、文档和网络搜索的推荐方案，检查 Step 1 创建的 proposal 文档，并在必要时更新。
>
> 要求：
> - 检查方案的完整性、一致性、可行性
> - 对比现有代码，指出遗漏或冲突
> - 在线搜索相关最佳实践，验证方案合理性
> - 直接修改文档（而非只给出建议）
> - 若发现重大问题，需明确记录在文档中

### Step 3 — 创建 Plan 文档

等待 Step 2 完成后，启动 Task agent，执行：

> 根据审查后的 proposal 文档，在 `docs/plans/` 下创建 plan 文档：
>
> 要求：
> - 文件命名：`<NNN>-<slug>.md`（NNN 为当前 docs/plans/ 下最大编号 +1，三位数补零）
> - 包含：Phase 列表、每个 Phase 的 Stage 分解、验收标准
> - 每个 Stage ≤200 行代码修改，每个 Phase ≤500 行
> - 标注各 Phase/Stage 的依赖关系
> - 包含测试策略（TDD，覆盖率 ≥80%）
> - 完成后输出：plan 文件路径、plan 编号（如 026）、plan 标题

### Step 4 — 审查 Proposal + Plan

等待 Step 3 完成后，启动 Task agent，执行：

> 以一个严苛的架构师的视角，结合当前代码、文档和网络搜索的推荐方案，检查 proposal 和 plan 文档，并在必要时更新。
>
> 要求：
> - 检查 proposal 与 plan 的一致性（目标 → 实现路径对齐）
> - 验证 Phase/Stage 划分的合理性（粒度、依赖顺序）
> - 确认代码量限制可执行
> - 若有不一致，同时修改两个文档使其对齐

### Step 5 — 创建 Backlog Task

等待 Step 4 完成后，启动 Task agent，执行：

> 根据已审查的 proposal 和 plan 文档，在 backlog 中创建一个 To Do task。
>
> 要求：
> - 读取 proposal 文件全文作为 description
> - 读取 plan 文件全文作为 implementation plan
> - task title 格式：`Plan <NNN> — <plan 标题>`（如 `Plan 026 — Monitor UX Restructuring`）
> - labels：plan 编号（如 `plan-026`）
> - documentation：proposal 文件路径 + plan 文件路径
> - 使用以下命令（用 shell 读取文件内容传入）：
>
> ```bash
> backlog task create "Plan <NNN> — <title>" \
>   --status "To Do" \
>   -l "plan-<NNN>" \
>   --description "$(cat docs/proposals/proposal-<slug>.md)" \
>   --plan "$(cat docs/plans/<NNN>-<slug>.md)" \
>   --doc "docs/proposals/proposal-<slug>.md" \
>   --doc "docs/plans/<NNN>-<slug>.md" \
>   --plain
> ```
>
> - 完成后输出：task ID（如 TASK-12）和 task 文件路径

### Step 6 — 提交文档与 Task

等待 Step 5 完成后，启动 Task agent，执行：

> 提交 proposal 文档、plan 文档和 backlog task 文件：
>
> ```bash
> git add docs/proposals/proposal-<slug>.md \
>         docs/plans/<NNN>-<slug>.md \
>         "backlog/tasks/<task-file>.md"
> git commit -m "docs(<slug>): add proposal, plan and backlog task"
> ```
>
> 要求：
> - 只提交这三个文件，不提交其他文件
> - commit message 遵循项目规范（`docs:` 前缀 + scope）
> - 若文件路径不确定，先用 `git status` 确认
> - 用 `backlog task list --plain` 确认 task 在列表中可见后再提交

## Constraints

```
require(topic != "") ∧
require(docs/proposals/ exists) ∧
require(docs/plans/ exists) ∧
require(backlog/ exists ∧ backlog mcp configured) ∧
sequential(step1 → step2 → step3 → step4 → step5 → step6) ∧
each_step = Task agent (isolated) ∧
forbid(parallel_steps) ∧
forbid(skip_architect_review) ∧
forbid(implementation_in_proposal) ∧
forbid(commit_other_files) ∧
forbid(mcp_task_edit_for_large_content)  // proposal/plan 内容超过 10000 字节，必须用 CLI
```

## Output

```
outputs = {
  proposal_doc:  docs/proposals/proposal-<slug>.md,
  plan_doc:      docs/plans/<NNN>-<slug>.md,
  backlog_task:  backlog/tasks/<task-file>.md  (TASK-NNN, status=To Do),
  git_commit:    commit hash + message
}
```
