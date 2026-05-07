# Human Attention Scheduling: A Workflow Analysis

This document analyzes the development workflow of this project from the perspective of human attention scheduling — the idea that the key scarce resource in human-AI collaborative development is not coding capacity but human attention and decision-making bandwidth.

The analysis is based on session data from 2026-05-01 to 2026-05-07 (11 sessions, 5,427 conversation turns, ~22 hours of active engagement across 140 hours of wall-clock time).

---

## Core Framing

Traditional software development treats the human as a continuous participant:

```
human continuously explains → AI codes → human reviews → repeat
```

The more useful framing is:

```
human makes high-value decisions (low frequency)
AI executes continuously (high frequency)
```

The proposal/plan system exists not primarily as documentation, but as a **decision freeze layer** — a mechanism that allows the human to leave.

---

## The Five-Layer Model

### Layer 1 — Human Intent (proposals/)

Captures why, what constraints apply, what tradeoffs were accepted, and what the acceptance boundary is. Modified infrequently. The human's highest-value contribution.

### Layer 2 — Operational Plan (plans/)

Translates a proposal into executable phases with checkpoints, validation criteria, rollback points, and explicit dependencies. Generated from Layer 1, often with AI assistance.

### Layer 3 — Execution Runtime (Backlog.md via MCP)

Tracks task decomposition, claiming, dependency ordering, retries, and status. Persists across sessions so agents can resume without human re-explanation.

This layer is already implemented by [Backlog.md](https://github.com/MrLesk/Backlog.md), which exposes task state, workflow instructions, dependencies, and decisions as MCP resources. The important architectural distinction: markdown files are the *persistence layer*, while the CLI and MCP server are the *protocol layer*. Agents interact through MCP tools (`backlog task list`, `backlog search`, status updates), not by editing markdown directly. This enforces lifecycle consistency that free-form markdown editing cannot.

### Layer 4 — Agent Runtime (Claude Code / Codex)

Executes tasks, writes tests, iterates on failures, repairs, and updates the backlog. Operates autonomously within the window defined by Layers 1–3.

### Layer 5 — Persistence (Git)

Provides history, synchronization, audit trail, rollback, and branch isolation. The ground truth when session context is lost.

---

## What the Data Shows

### Session volume and human availability

| Metric | Value |
|---|---|
| Sessions (May 1–7) | 11 |
| Wall-clock span | ~140 hours |
| Human active engagement | ~22 hours |
| Human offline rate | **84%** |

The human was not available for 84% of the elapsed time. Whether agents could productively use that time depended entirely on how well the decision freeze layer had been established before the human left.

### Tool distribution

```
Bash        1050  ███████████████████████████████████████
Read         317  ████████████
Edit         271  ██████████
TaskUpdate    43  █
TaskCreate    21  ▌
Agent         21  ▌
```

Agent-side tool use (Bash, Read, Edit) vastly dominates human-side coordination tools (TaskCreate, TaskUpdate). This reflects a system that is agent-dense in execution but light on persistent state management. Backlog.md's MCP interface was not yet in use during this period; adopting it would shift execution state out of ephemeral session context entirely.

### Peak activity

Peak hour: UTC 05:00 (CST 13:00) — 765 conversation turns in a single hour. Activity clusters in the CST afternoon window (UTC 04–11). The overnight hours show low or zero activity, confirming the human is not present and agents are not running autonomously.

### Context switches

28 context switches across 11 sessions — roughly 4 per day. This is moderate. High context switch rates indicate the human is frequently re-orienting agents rather than entering focused autonomous execution windows.

---

## Three Development Phases Observed

### Phase 1 — Exploratory (May 1, session `34d54f4a`)

Duration: 17.7 hours wall-clock, ~4.5 hours active.

No pre-existing proposal or plan. The human started by asking whether local Android build tools were available and remained online throughout, continuously clarifying goals, handling MIUI-specific edge cases, and verifying firmware path behavior. The human carried most of the architectural context in their head.

This is the high-cost mode: the human cannot leave because there is no decision freeze layer.

### Phase 2 — Systematic (May 2, multiple short sessions)

May 2 produced five sessions of 2–10 minutes each, all following the same pattern:

```
create branch at commit X → build → install → verify on device
```

These sessions required near-zero human cognitive load. The decision had already been made (which commit to test); the agent simply executed. This is the target mode.

The longer May 2 sessions (`401e6bf2`, `cb2df544`) each followed the mature flow: proposal → plan → parallel agent execution (TDD) → device install → commit. Human involvement was gated at phase boundaries, not at individual file operations.

### Phase 3 — Tooled (May 7, session `0bac78d0`)

The `/proposal-to-plan` skill was invoked directly, making plan generation itself an automated step. The human's role reduced to:

1. Reviewing the generated proposal and adjusting specifics (panel defaults collapsed, copy button placement).
2. Approving the plan.
3. Verifying the installed build on device.

The agent handled research, proposal drafting, plan generation, three TDD implementation phases, and four commits. Human active time: roughly 20–30 minutes for a feature that took ~2 hours of agent execution.

---

## Gaps and Weak Points

### Plan execution still requires human triggering

Plans in this project are sufficiently detailed to execute directly — there is no "translation" step between a plan and agent execution. The plans already specify phases, acceptance criteria, TDD checkpoints, and rollback conditions. An agent can read a plan and begin immediately.

What remains human-gated is the decision to execute: which plan, when, and with what priority. This is a deliberate synchronization boundary, not a missing capability. The reason it exists today is not technical but economic: compute resources are not unlimited, and value prioritization (which plan is worth executing now, given current project state) still benefits from human judgment.

This constraint is transitional. The long-term direction is an evaluation mechanism — one that assesses the cost, expected benefit, risk profile, and dependency state of each approved plan, and triggers execution autonomously when conditions are favorable. The synchronization boundary does not disappear; it moves from "human decides every time" to "human defines the evaluation criteria, mechanism triggers execution."

`proposal-monitor-ux-improvements` (the Task Shell UX Restructuring proposal from May 3) is a concrete case: the proposal is approved and detailed, but no agent has been triggered to execute it. With an autonomous triggering mechanism, this would not require a human to remember it exists.

### Confirmation gates set too deep in the execution stack

The phrase "等我确认再修改文件" (wait for my confirmation before modifying files) appears repeatedly in sessions. This means the human is approving individual file modifications after having already approved the plan. The appropriate confirmation boundary is the phase, not the file. Setting gates at file level converts an autonomous execution window into an interactive one.

### Early-phase cost is highest when process is least mature

The longest active session (May 1, ~4.5 hours) is the one with the least process maturity. This is not coincidental. The proposal/plan system's primary value is reducing human re-explanation cost. The earlier in a project's lifecycle that these structures are established, the more of the available execution time agents can use without human presence.

---

## The Correct Synchronization Boundary

The human should be present at:

- Proposal review and approval (architecture, constraints, acceptance criteria)
- Plan review and approval (phase structure, validation checkpoints)
- Plan execution triggering — *currently*, given compute constraints and value prioritization; *eventually*, delegated to an evaluation mechanism
- Failure escalation (when the agent hits a blocker it cannot resolve)
- Final device/integration validation before merge

The human should not be present at:

- Individual file modifications within an approved plan
- Test iterations within a phase
- Build and install steps
- Backlog task claiming and ordering within an active execution window

The distinction between "currently" and "eventually" on plan triggering is important. It is not a permanent human responsibility — it is the last remaining synchronization boundary that has a credible path to automation.

---

## Recommendations

**1. Adopt Backlog.md as Layer 3.**
Connect it to Claude Code via `claude mcp add backlog --scope user -- backlog mcp start`. Keep proposals and plans in their existing locations (`docs/proposals/`, `docs/plans/`) — do not fold them into task descriptions. Backlog.md manages execution state; proposals and plans remain the upstream decision layer that Backlog.md does not replace.

**2. Set confirmation gates at phase boundaries, not file boundaries.**
Once a plan phase is approved, the agent should execute the entire phase autonomously and report at the phase checkpoint. Reserve human confirmation for phase transitions, not individual edits.

**3. Convert pending proposals to plans before they become active work.**
`proposal-monitor-ux-improvements` needs a corresponding plan. A proposal without a plan cannot enter the execution pipeline, regardless of how good Backlog.md's runtime is.

**4. Design toward an autonomous plan-triggering mechanism.**
The current human role in deciding when to execute an approved plan is the last synchronization boundary with a clear path to automation. The mechanism would evaluate: dependency state, estimated cost, expected benefit, risk profile, and current execution load. When conditions meet defined thresholds, execution starts without waiting for the human to remember the plan exists. This is not an immediate priority, but it is the correct long-term direction — and its design constraints should inform how plans are written today (explicit cost signals, risk categories, dependency declarations).

---

## What This Workflow Already Does Well

The proposal/plan cadence is established and practiced. Six documents were produced in seven days, each correctly capturing intent before implementation. The `/proposal-to-plan` skill has been adopted, reducing the manual cost of transitioning from decision to execution. Git discipline is strong — nearly every session closes with one or more clean commits. Real-device validation is a hard gate before merge.

The workflow has organically evolved toward the target model. The execution state persistence problem is solved by Backlog.md. The remaining synchronization boundary — human triggering of plan execution — is transitional: it exists today because value prioritization benefits from human judgment given finite compute, not because it is technically necessary. The long-term direction is an evaluation mechanism that automates this last gate, making the human's role in the execution loop truly event-driven rather than habitual.
