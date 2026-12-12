# Team workflow with the agent harness

A guide for the 4 of us. The short version: **every piece of work is a GitHub issue, delivered with
`/deliver-task <N>`, merged by a human.**

## One-time setup (5 min per person)

1. Install: Git, Node ≥ 20, [GitHub CLI](https://cli.github.com), Claude Code, JDK 17 and Android
   Studio (SDK platform 35).
2. `gh auth login` (HTTPS) and confirm with `gh auth status`.
3. `git clone https://github.com/catalindanis/hermes-hackathon.git && cd hermes-hackathon`
4. Start `claude` in the repo. The first time, accept the project settings/hooks when asked.
   You should see the "Harness session context" at the start of the session.
5. Ask a teammate for the Supabase values and put them in `local.properties` (git-ignored, never
   commit them). See [Configuration](architecture.md#configuration--env-vars).

## The flow

```
idea ──/plan-project──▶ docs + backlog (issues) ──/deliver-task N──▶ PR ──/review-pr──▶ human merges
                                    ▲                                   │
                       /new-task ───┘                       /fix-pr ◀───┘ (review comments)
                                                 /sync-docs every ~2–3h
```

### `/deliver-task <N>` step by step
| Phase | What the agent does | You |
|---|---|---|
| 0 Load | Reads issue #N, checks for an existing branch/PR | — |
| 1 Workspace | Asks: **current folder** or **new worktree**; branches from an up-to-date `main` | choose |
| 2 Context | Reads CLAUDE.md, docs, related issues and code; writes `.claude/tasks/<N>-*/context.md` | skim the summary |
| 3 Clarify | Asks only the questions that change the code, states its assumptions | answer ✋ |
| 4 Plan | Writes `plan.md`: files, approach, tests, risks | **approve** ✋ |
| 5 Implement | Codes on the task branch, small commits, tests | — |
| 6 Verify | Runs all checks, runs the app, self-review by the `reviewer` subagent | **approve** ✋ |
| 7 Ship | Rebases on main, drafts the PR, asks to push | **approve push** ✋ |

Nothing reaches GitHub before phase 7. The agent stops after opening the PR. **Only a human merges.**

### Parallel work
- Choose **worktree** in phase 1 to run several tasks at once: open a separate Claude session per task.
  Worktrees live in `.claude/worktrees/<N>-<slug>` (git-ignored). Remove one after merge:
  `git worktree remove .claude/worktrees/<N>-<slug>`.
- Each person owns a **track** (see the backlog from `/plan-project`) to keep file overlap low.
- Pull `main` often. Shared contracts (API types, schema, env) change only in their own small issue.

## Guardrails (enforced by hooks in `.claude/settings.json`)

| Action by the agent | Result |
|---|---|
| `git push` | **asks you** every time |
| force push, `--no-verify`, `gh pr merge`, approving a PR, merge via the API | **blocked** |
| commit, merge or rebase on `main` | **blocked** (use a task branch) |
| `gh pr create` | runs `check.mjs` first; **blocked** if checks fail; then asks you |
| gh writes (issues, comments, labels, reviews) | **asks you** |
| `reset --hard`, `clean -f`, `branch -D`, discard changes | **asks you** |
| `rm -rf /`, `~`, `.`, `.git`, … | **blocked** |
| editing `.env*` / keys / credentials, `.claude/settings*.json`, `.claude/hooks/` | **blocked** |

The guardrails are human-edited only. Change them in a normal PR that the team reviews.

## Stack commands

The commands live in `.claude/harness.config.json`. All run through `node scripts/gradle.mjs`:

| Command | Gradle tasks |
|---|---|
| `install` | `--version` |
| `format` | `spotlessApply` |
| `lint` | `spotlessCheck lintDebug` |
| `typecheck` | `:engine:compileKotlin :app:compileDebugKotlin` |
| `test` | `:engine:test :app:testDebugUnitTest` |
| `build` | `assembleDebug` |
| `dev` | `installDebug` |

`checksBeforePR` lists the commands that gate PR creation. `format` is one of them and rewrites
files, so commit any changes it makes.

## Tips for the 10 hours
- Keep issues small (S/M). A PR that takes 2 minutes to review gets merged; a 1,000-line PR blocks everyone.
- Run `/sync-docs` after each milestone so the agent's context stays true.
- Stop adding features about 30 minutes before the end. Rehearse the demo on `main`.

## Troubleshooting
- **A hook blocked something that should be allowed.** Read the `[harness]` reason. If the rule is
  wrong, fix it in a PR (humans only).
- **Hooks don't run.** Check `node --version` (≥ 20) and that you accepted the project settings. In
  Claude Code, `/hooks` shows the loaded hooks.
- **`gh` errors.** Check `gh auth status`.
