# Docs index

Every `/deliver-task` run reads this index to decide which docs matter for a task. Keep it accurate.

| Doc | What it holds | Read it when |
|---|---|---|
| [vision.md](vision.md) | Problem, users, demo script, MVP scope, non-goals | Always, for scope questions |
| [demo.md](demo.md) | Build and install steps, demo setup and script, fallbacks | Building the app or preparing the demo |
| [architecture.md](architecture.md) | Components, data model, API contracts, layout, env vars | Any code change |
| [conventions.md](conventions.md) | Git/PR rules, code style, testing, patterns | Any code change |
| [decisions/](decisions/) | ADRs: 0001 Kotlin+Compose+engine module · 0002 UsageStats+overlay, no AccessibilityService · 0003 Supabase, no FCM · 0004 privacy by design, on-device models · 0005 config/registry extensibility · 0006 Plus entitlements, no real payment (gift parts superseded) · 0007 4 weeks free, then Plus; referrals | Touching an area with a decision |
| [workflow.md](workflow.md) | How the team uses the agent harness (human guide) | Onboarding |

Last docs sync: 2ba382e
