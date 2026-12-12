# Architecture

> _To be filled by `/plan-project`, then kept current by `/deliver-task` and `/sync-docs`._

## Overview

```mermaid
flowchart LR
  user[User] --> ui[Frontend]
  ui --> api[Backend / API]
  api --> db[(Data store)]
  api --> ext[External services / AI]
```

## Components
| Component | Responsibility | Location |
|---|---|---|
| … | … | `…/` |

## Data model
_Entities, key fields, relationships._

## API contracts
_Endpoints / events / function signatures that other tracks depend on. Change these only in a
dedicated issue, and tell the team._

## Directory layout
```
.
├── .claude/      # agent harness (skills, hooks, config)
├── .github/      # issue & PR templates
├── docs/         # this documentation
└── …
```

## Configuration & env vars
List every variable here and in `.env.example`, never real values.

| Variable | Used by | Description |
|---|---|---|

## Running locally
See `commands` in `.claude/harness.config.json`.
