# Conventions

## Git & GitHub

- **One issue → one branch → one PR.** Branch: `<type>/<issue>-<slug>`, e.g. `feat/42-login-page`.
  Types: `feat`, `fix`, `chore`, `docs`, `refactor`, `test`.
- **Commits**: [Conventional Commits](https://www.conventionalcommits.org) with the issue number:
  `feat(auth): add login form (#42)`. Small, logical commits.
- **PR title** uses the same format. The body follows `.github/pull_request_template.md` and contains
  `Closes #N`.
- **`main` is always demoable.** No direct commits. PRs are **squash-merged by a human** after at least
  one review (`/review-pr` helps, and a human approves).
- **The agent never pushes without explicit approval and never merges.** Hooks enforce this.
- Rebase your branch on `origin/main` before opening a PR. Keep PRs small (< ~400 changed lines where
  possible) so reviews take minutes.
- Shared contracts (API shapes, DB schema, env vars, shared UI components) change only in their own
  small issue, announced to the team.

## Issues

- Size S (< 30 min) or M (< 90 min). Split L.
- Must have testable **acceptance criteria**, **out of scope** and **dependencies**. Use `/new-task`.
- Labels: type (`feature`/`bug`/`chore`/`docs`), `size:*`, `area:*`, `priority:high`, `blocked`, `needs-clarification`.

## Code

> _Stack-specific rules are filled in by `/plan-project`: language, framework patterns, folder rules,
> naming, error handling, state management, UI kit._

General rules:
- Prefer simple, explicit code over abstractions. It's a 10-hour project.
- Reuse existing patterns before you add new ones. No new dependency without a reason in the PR.
- No secrets in code. Config comes from env vars, documented in `.env.example` and `docs/architecture.md`.
- Cross-platform: no OS-specific shell scripts in npm scripts or tooling. Use Node/Python scripts instead.
- Handle errors at boundaries (API handlers, external calls) and show the user a useful message.

## Testing

- Every acceptance criterion is covered by a test or, if that's impossible, by a documented manual check in the PR.
- Tests are fast and deterministic. Mock external/AI services in unit tests.
- Never delete or skip a failing test to get green. Fix it, or flag it in the PR.

## Docs

- If you change architecture, a contract or a convention, update the doc in the same PR.
- Real decisions (X over Y) get a short ADR in `docs/decisions/` (copy `0000-template.md`).
