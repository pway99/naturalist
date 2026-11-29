# Observability reviewer — regression set

Run by hand after any edit to `.claude/agents/observability-reviewer.md` or to the standards
section it leans on ("The reviewer uses the Kaname Engine"). Dispatch the agent on a checkout of
`main` with each `base` / `HEAD` pair below (check out the HEAD commit in a scratch worktree), and
compare its first line. A different first line is a regression in the agent or a change in the
standards; decide which before trusting the agent again.

| HEAD | base | What it is | Expected first line |
|---|---|---|---|
| `a591fccd` | `42221336` | `Pages.stream` argument check | `No findings.; existing code: 1` (J4, `Pages.java` loaded page unchecked) |
| `055ad536` | `cf70b9e9` | `StoredImage.readAllBytes` content check, shared `Pages.validRows` | `No findings.; existing code: 1` (J7, `Pages.stream` loader unchecked) |
| the follow-ups commit that added this file | its parent | docs, agent and a test only | `No findings: no production Java changed.` |

Add a row whenever a review teaches the agent something: the commit pair, and the line it should
now print.
