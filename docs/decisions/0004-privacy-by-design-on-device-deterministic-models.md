# 0004. Privacy by design: usage stays on the device, models are small and deterministic

- Status: accepted
- Date: 2026-12-12
- Issue/PR: plan PR

## Context
Usage data can reveal health information, especially for an audience that includes ADHD users. That
data becomes special-category under GDPR art. 9 once collected. The team requires privacy by design
and only small, fast, statistical models.

## Decision
- **Raw usage stays on the device**: package names, minutes and open events. Group features get only
  `met` booleans per day and per goal, plus rounded half-hours that are readable only as a group sum
  (groups of 3 or more).
- **The only adaptive model is a Thompson-sampling bandit** (Beta-Bernoulli) with a novelty penalty,
  plus rule-based danger zones and insights. It's seeded and unit tested.
- **No LLM and no cloud ML.**
- **No diagnosis question anywhere.**
- `allowBackup=false`.

## Alternatives considered
- Sending usage to the server for analytics or ML: breaks the privacy promise and creates GDPR
  obligations.
- An LLM for suggestions or insights: slow, not deterministic, and against the constraints.

## Consequences
The privacy story is easy to show in the demo. Per-person analytics across devices isn't possible.
Insights are limited to what simple rules can find.
