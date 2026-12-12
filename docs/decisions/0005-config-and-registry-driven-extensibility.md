# 0005. Config- and registry-driven extensibility

- Status: accepted
- Date: 2026-12-12
- Issue/PR: plan PR

## Context
The product will keep growing: more goal templates, other group sizes, new interventions, new feed
messages and new suggestion packs. Timings need tuning after user testing, without code changes.

## Decision
- Every tunable value lives in `AppConfig`: defaults in `assets/config/defaults.json`, overridden
  remotely through the Supabase `app_config` table. Server-side rules such as `group.maxMembers`
  read the same table.
- Goal templates are rows (`goal_templates`) that point at a `metric_type`.
- Metrics, interventions, insight rules and feed renderers are classes behind an interface,
  registered in one registry each.
- Content (prompts, suggestions, quests, categories) lives in JSON catalogs.

## Alternatives considered
- Hard-coded constants and `when` branches: faster on day one, slower for every change after.
- A full remote-config service (Firebase Remote Config): another dependency for little gain.

## Consequences
Adding a goal template is one SQL row, and changing the group cap is one config value. The
contracts in `architecture.md` must stay stable, and new kinds go through the registries.
