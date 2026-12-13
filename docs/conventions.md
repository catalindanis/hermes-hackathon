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

### Stack-specific (Kotlin / Android / Supabase)
- **Language:** Kotlin 2.x, JDK 17. The base package is `app.unscroll` (app) and `app.unscroll.engine`
  (engine). Formatting is ktlint (`android_studio` style, 120 columns, see `.editorconfig`) through
  Spotless. Run `format` before committing.
- **Versions:** every library, plugin and SDK version goes in `gradle/libs.versions.toml`. Build
  scripts only use catalog entries.
- **Module rule:** `engine` has **no Android imports**. Anything that is logic (math, rules,
  selection, evaluation) goes in `engine` with unit tests. `app` only adapts Android APIs and
  renders.
- **Time:** never call `System.currentTimeMillis()`, `Instant.now()` or `LocalDate.now()` directly.
  Use the injected `Clock` (demo mode depends on this).
- **Randomness:** only through an injected, seedable `Random`. Tests use a fixed seed.
- **Config over constants:** every threshold, duration and limit comes from `AppConfig`, which is
  backed by `assets/config/defaults.json`. Hard-coded magic numbers are review findings.
- **Registries:** goal metrics, interventions, insight rules and feed renderers are registered in
  one place per kind. Add new kinds there and don't scatter `when` branches across the code.
- **Folders:** in `app` the code goes by feature (`sensing/`, `overlay/`, `ui/groups/` …). Each
  screen gets `XScreen.kt` (stateless composable), `XViewModel.kt` and an optional `XUiState`.
- **State:** ViewModels expose `StateFlow<UiState>`, use coroutines plus Flow, and do no work on the
  main thread. Dependency injection is manual through `AppContainer` (no Hilt or Koin).
- **UI kit:**
  - Material 3 with our theme in `ui/theme/`. Warm, calm palette. **No red for warnings.**
  - Touch targets ≥ 48 dp, TalkBack content descriptions, and support for the reduce-motion setting.
  - Countdowns can always be skipped.
- **Copy:**
  - All user-facing text lives in `strings.xml`.
  - Tone is neutral or warm: no guilt, no "wasted", no failure wording about people.
  - Literal language without idioms.
  - No medical claims ("treats", "ADHD therapy", "reduces symptoms").
- **Privacy:**
  - Package names, minutes and opens never go into remote calls, logs sent off the device or
    analytics.
  - The only things sent are `met` booleans and rounded `half_hours`, plus the Plus and referral
    data in ADR 0007. Anything new that reaches the server needs the team's approval, an ADR and a line
    in the Settings privacy text.
  - `Log` calls must not print package names in release builds.
- **Plus, free period and payments:**
  - No card, billing or payment fields anywhere. Every button that grants Plus says it's a demo.
  - Access is decided in one place: the engine's `Access.state`, read through `AccessGate`. Never re-implement the
    rule. A new screen, service, worker or receiver that does work for the person must check the gate (ADR 0007).
  - Prices, the free days and the bonus days are config values, never literals.
  - Locked copy is neutral and warm: what Plus keeps going, never what the person "lost".
  - The clementine never shows a smaller stage than one already shown, and no copy mentions losing progress.
- **Errors:** catch at boundaries (Supabase calls, system services, permission checks) and show a
  friendly message or a degraded mode (for example, no overlay permission means no cards but the app
  keeps working). Never crash the foreground service. Catch and log instead.
- **Supabase:**
  - Schema changes are new numbered files in `supabase/migrations/`; never edit one that's merged.
  - Every table has RLS turned on with explicit policies, and explicit `grant`s to `authenticated`
    for what those policies allow (new Supabase projects grant the API roles nothing by default).
  - Logic that must not be spoofed (feed, caps, progress) lives in SQL triggers or
    `security definer` RPCs.

### Testing
- **Engine:** JUnit 4 + `kotlin.test`, fast and deterministic, with a fake `Clock` and a seeded
  `Random`. Every acceptance criterion about logic gets a unit test here.
- **App:** JVM unit tests for ViewModels and mappers (`kotlinx-coroutines-test`, Turbine). Room tests run on
  Robolectric with an in-memory database; DataStore tests use a file in a `TemporaryFolder`. Code
  that depends on overlays, services or permissions is checked manually; write the steps in the PR.
- **SQL:** check it manually in the Supabase SQL editor; paste the queries you ran into the PR.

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
