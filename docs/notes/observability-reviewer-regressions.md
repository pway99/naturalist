# Checking the observability review after a change to it

After an edit to a script in `tooling/observability-review`, run it before and after on the same checkout and compare: the
findings are the same for the same code, so any difference is the edit's.

```bash
python3 tooling/observability-review/review.py . > before.json
```

The tests of how the scripts read `entries(...)` need no engine: `python3 tooling/observability-review/test_entries.py`.

Read in the source every finding that appeared or went. A count that moved for a reason nobody can name is a bug.

After an edit to `.claude/agents/observability-reviewer.md`, dispatch the agent on a small change and on a path, and check
that every finding of the script is in its report: as a row, under *Existing code*, or under *Passed*.
