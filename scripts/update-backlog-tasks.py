#!/usr/bin/env python3
"""Update backlog tasks: copy proposal → description, plan → implementation plan."""

import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).parent.parent

TASKS = [
    {
        "id": "task-5",
        "proposal": "docs/proposals/proposal-monitor-ux-improvements.md",
        "plan": None,
    },
    {
        "id": "task-6",
        "proposal": "docs/proposals/proposal-debug-interface-enhancement.md",
        "plan": "docs/plans/023-debug-interface-enhancement.md",
    },
    {
        "id": "task-7",
        "proposal": "docs/proposals/proposal-task-surface-density-and-interaction-repair.md",
        "plan": "docs/plans/015-task-surface-density-and-interaction-repair.md",
    },
    {
        "id": "task-8",
        "proposal": "docs/proposals/proposal-task-page-ui-interaction-fixes.md",
        "plan": "docs/plans/016-task-page-ui-interaction-fixes.md",
    },
    {
        "id": "task-9",
        "proposal": "docs/proposals/proposal-project-metadata-and-flash-cache-alignment.md",
        "plan": "docs/plans/017-project-metadata-and-flash-cache-alignment.md",
    },
    {
        "id": "task-10",
        "proposal": "docs/proposals/proposal-usb-multi-acm-port-selection.md",
        "plan": "docs/plans/018-usb-multi-acm-port-selection.md",
    },
    {
        "id": "task-11",
        "proposal": "docs/proposals/proposal-task-page-layout-roles-and-monitor-workbench.md",
        "plan": "docs/plans/019-task-page-layout-roles-and-monitor-workbench.md",
    },
]


def run(task_id: str, args: list[str]) -> None:
    cmd = ["backlog", "task", "edit", task_id, "--plain"] + args
    result = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True)
    if result.returncode != 0:
        print(f"  ERROR: {result.stderr.strip()}", file=sys.stderr)
        sys.exit(1)


def main() -> None:
    for task in TASKS:
        task_id = task["id"]
        proposal_path = ROOT / task["proposal"]
        plan_path = ROOT / task["plan"] if task["plan"] else None

        print(f"{task_id}: updating description from {task['proposal']}")
        proposal_text = proposal_path.read_text(encoding="utf-8", errors="replace")
        run(task_id, ["--description", proposal_text])

        if plan_path:
            print(f"{task_id}: updating plan from {task['plan']}")
            plan_text = plan_path.read_text(encoding="utf-8", errors="replace")
            run(task_id, ["--plan", plan_text])

        print(f"{task_id}: done")

    print("\nAll tasks updated.")


if __name__ == "__main__":
    main()
