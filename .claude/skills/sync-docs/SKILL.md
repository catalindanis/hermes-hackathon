---
name: sync-docs
description: Bring the project docs (architecture, conventions, decisions, CLAUDE.md, harness config) back in line with what was actually merged to main, so later /deliver-task runs get accurate context. Run as /sync-docs.
disable-model-invocation: true
---

# /sync-docs

Docs drift fast in a hackathon. Every `/deliver-task` run reads them, so stale docs lead to wrong
code. Keep this pass short (≤15 min).

## 1. What changed
- `git fetch origin`.
- Last sync point: the commit SHA recorded at the bottom of `docs/README.md` (`Last docs sync: <sha>`),
  or the first commit if there is none.
- `git log --oneline <sha>..origin/main` and `gh pr list --state merged --limit 30 --json number,title,mergedAt,url`.
- `git diff --stat <sha>..origin/main`, then read the diffs that matter for architecture: new modules,
  routes, schema, env vars, dependencies, scripts.

## 2. Compare with the docs
Check each of these against reality: `docs/architecture.md` (components, diagram, data model, API
contracts, directory layout, env vars), `docs/conventions.md` (patterns that actually emerged),
`docs/decisions/` (choices made in PRs with no ADR), `CLAUDE.md` (commands, project summary),
`.claude/harness.config.json` (commands still correct), `.env.example` (all variables present).

## 3. Update 🛑 GATE
Make a branch `docs/sync-<yyyymmdd-hhmm>` from `origin/main`. Make minimal, factual edits. Don't
invent plans or document code that doesn't exist. Add short ADRs for undocumented decisions. Update
`Last docs sync: <origin/main sha>` in `docs/README.md`. Commit as `docs: sync docs with main`.

Show the diff summary and ask **"Push and open a docs PR?"**. Push and run `gh pr create` only on a
yes. Never merge.
