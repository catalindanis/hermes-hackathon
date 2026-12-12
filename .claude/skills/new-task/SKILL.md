---
name: new-task
description: Turn a rough idea, bug or request into one or more well-formed GitHub issues (context, acceptance criteria, size, labels, dependencies) that /deliver-task can pick up. Run as /new-task <rough description>.
argument-hint: <rough description of the task or bug>
disable-model-invocation: true
---

# /new-task $ARGUMENTS

Turn the request below into GitHub issue(s) that are clear enough for `/deliver-task` to implement
without guessing.

Request: **$ARGUMENTS**. If it's empty, ask what the task is.

## 1. Understand
- Read `CLAUDE.md`, `docs/vision.md`, `docs/architecture.md` and skim the code areas involved, so
  the issue uses the project's real names for things (modules, routes, components).
- Look for duplicates: `gh issue list --state open --search "<keywords>"`. If one looks the same,
  show it and ask whether to continue.
- Ask the user ≤4 short questions (AskUserQuestion), only for what you can't infer: expected behaviour,
  priority, and what "done" looks like for the demo.

## 2. Size and split
- Target size **S (<30 min) or M (<90 min)** of agent-assisted work. Split anything bigger into
  several issues that can be delivered independently, ideally by different people in parallel.
  Note the dependencies between them ("Depends on #X").
- Each issue should leave `main` in a working state on its own.

## 3. Draft
Use the structure of `.github/ISSUE_TEMPLATE/task.yml` (or `bug.yml` for bugs):

```
## Context
Why this matters / where it fits (link the docs section).

## Goal
One sentence.

## Acceptance criteria
- [ ] Observable, testable outcome 1
- [ ] ...

## Technical notes
Relevant files, patterns to follow, APIs, constraints. (Hints, not a full design.)

## Out of scope
- ...

## Dependencies
Depends on #X / none.
```

Labels: one type (`feature` | `bug` | `chore` | `docs`), one size (`size:S` | `size:M` | `size:L`), plus
any `area:*` labels that exist (`gh label list`) and `priority:high` if it blocks others.

## 4. Confirm, then create 🛑 GATE
Show every draft (title, labels, body) and ask: **Create these issues / Edit / Cancel**.
Only after an explicit yes, create each one:

```
gh issue create --title "<title>" --body-file <tmpfile> --label "feature,size:S"
```

Write bodies to temp files under `.claude/tasks/_drafts/` (git-ignored) rather than inline strings.
If you split one request into several issues, create them in dependency order and fill in the real
`#numbers` in "Depends on". Finally list the created issue numbers with their URLs and suggest
`/deliver-task <N>`.
