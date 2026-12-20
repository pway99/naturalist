---
name: observability-review
description: Review a PR, a branch, the current checkout, or a path of existing code (a file, package or module) against docs/observability-standards.md by dispatching the read-only observability-reviewer agent, which runs the scripts in tooling/observability-review. Use when Pat asks to "review PR 3 for observability", "run an observability review of <branch>", "review kernels/catalog-inmem for observability", or invokes "/observability-review [PR# | branch | path...]".
---

# Observability review (on demand)

Resolve the target to a checkout, dispatch the `observability-reviewer` agent on it, and show Pat its report. You do not
review yourself and you never fix anything here.

## 1. Resolve the target

From the repo root (`git rev-parse --show-toplevel` of the main checkout):

- **No argument** → `checkout` = the current checkout's root; `base` = `main`.
- **One or more paths that exist in the main checkout** → `checkout` = the main checkout's root, with `paths:` instead of
  `base:`. If an argument could be both a path and a branch, it is a path.
- **A number** → a PR: `gh pr view <n> --json headRefName,baseRefName,state`. Branch = `headRefName`, base =
  `baseRefName`.
- **Anything else** → a branch name; base = `main`.

For a PR or branch:

1. `git worktree list --porcelain`: if a worktree already has that branch checked out, use it as `checkout` (do not touch
   its working tree).
2. Otherwise `git fetch origin <branch>` (skip if it is local-only) and
   `git worktree add temp/review/<branch with / replaced by -> <branch>`; that path is `checkout`. Never run
   `mvn install` there: it would share `~/.m2` with the main checkout.
3. Use `origin/<base branch>` as `base` if the local one is behind.

A branch cut before `tooling/observability-review/review.py` existed has no script of its own. Tell Pat, and offer to
review it after it is rebased.

## 2. Dispatch

```
checkout: <absolute path>
base: <ref>
```

or

```
checkout: <absolute path of the main checkout>
paths: <path> [<path> ...]
```

## 3. Report

Print the agent's report to Pat verbatim, preceded by one line naming the target, the checkout path and the base. Do not
post to GitHub unless Pat asks. Leave the review worktree in place (it is under `temp/`); say its path so Pat can remove
it with `git worktree remove`.
