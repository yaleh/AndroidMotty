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
