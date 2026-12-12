---
name: plan-project
description: After brainstorming, turn the chosen hackathon idea into project docs (vision, architecture, stack decisions, conventions), configure the harness commands, and create a parallelizable backlog of GitHub issues for a 4-person team. Run as /plan-project <idea or path to notes>.
argument-hint: <idea summary, or path to brainstorm notes>
disable-model-invocation: true
---

# /plan-project $ARGUMENTS

Goal: in about 30–45 minutes of wall time, go from "we picked an idea" to "4 people can each run
`/deliver-task` on separate issues without stepping on each other". The time limit is **10 hours**,
so scope ruthlessly: a polished, demoable core beats broad and half-working.

Input: **$ARGUMENTS**. It can be an idea summary or a path to notes. If it's a path, read the file.
If it's empty, ask for the idea.

## 1. Clarify the product 🛑 GATE
Ask the team (AskUserQuestion, at most 2 rounds of ≤4 questions) about whatever isn't already clear:
- Target user, and the problem in one sentence
- **The demo**: the 3–5 step story shown to the judges. This defines the MVP.
- Judging criteria or hackathon constraints (required tech, sponsor APIs, deployment)
- Stack preferences and skills of the 4 teammates (frontend/backend/AI/design)
- Must-haves vs. nice-to-haves

## 2. Propose architecture and stack 🛑 GATE
Propose the simplest architecture that supports the demo: components, data model, key APIs and
integrations, directory layout, and how it runs locally and where it's deployed (if at all). Prefer
boring, well-known tools that fit the team's skills and allow fast iteration. Name the specific
frameworks, test runner, linter and formatter. Call out the top 3 risks (e.g. an unknown API) and
add a time-boxed spike for each.
Ask: **Approve / Change**.

## 3. Write the docs (on a branch)
Create branch `docs/project-plan` from main (never commit to main). Then fill in:
- `docs/vision.md`: problem, users, demo script, MVP scope, non-goals, success criteria
- `docs/architecture.md`: components (with a mermaid diagram), data model, API contracts,
  directory layout, env vars, how to run
- `docs/conventions.md`: fill the stack-specific section (naming, folder rules, error handling,
  testing approach, UI kit)
- `docs/decisions/0001-*.md`, … : one short ADR per major choice (stack, database, hosting, AI provider)
- `CLAUDE.md`: replace the "Project" placeholder section with a 5–10 line summary and the key commands
- `.claude/harness.config.json`: set `commands.install/format/lint/typecheck/test/build/dev` to the
  real commands. Use commands that work on Windows, macOS and Linux (e.g. `npm run lint`). Leave a
  command empty if it doesn't apply, and remove it from `checksBeforePR` if appropriate.
- `.env.example`: every variable the app needs, with placeholder values.
- `docs/README.md`: keep the index accurate.

Commit with `docs: add project plan and architecture`.

## 4. Build the backlog 🛑 GATE
Break the MVP into issues following the `/new-task` rules (S/M sized, testable acceptance criteria,
explicit dependencies). Shape the backlog for **4 parallel tracks**:
1. **#1 Scaffold**: repo skeleton, tooling, lint/test/format working, a hello-world running, CI
   optional. Everything else depends on it, so keep it small (≤45 min) and do it first.
2. Then group the work into about 4 tracks with minimal file overlap (e.g. frontend shell & UI,
   backend/API & data, AI/integration, demo polish & deploy). Define shared contracts (API types,
   DB schema) as early, small issues so the tracks can mock each other.
3. Milestones by time: **M1 (h0–3) skeleton end-to-end**, **M2 (h3–7) core demo flow**,
   **M3 (h7–9.5) polish & demo prep**. Leave the final 30 min for rehearsal, with no new features.

Show the backlog as a table: `# | title | track | size | depends on | milestone`, plus a suggested
owner per track. Ask: **Create issues / Edit**.

## 5. Create on GitHub (after approval)
- Create any missing `area:*` labels for the tracks (`gh label create "area:frontend" --color 1d76db --force`).
- Create the issues in dependency order with `gh issue create ... --body-file`, then fill in the real
  `#numbers` in "Depends on".
- Ask **"Push `docs/project-plan` and open a PR?"**. Push and run `gh pr create` only on a yes. A
  human merges it.

Finish with a summary: the PR link, the created issues by track, and "next: someone merges the plan
PR and runs `/deliver-task <scaffold#>`; others review the plan meanwhile."
