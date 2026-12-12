#!/usr/bin/env node
// PreToolUse guard for Edit / Write / MultiEdit / NotebookEdit.
//  - Secrets (.env, keys, credentials) are never edited by the agent.
//  - The harness guardrails themselves (settings.json, hooks) are human-edited only,
//    so the agent cannot weaken its own safety rails.
//  - Git internals are off limits.
import path from 'node:path';
import { readStdinJson, decide } from './lib.mjs';

try {
  const input = await readStdinJson();
  const ti = input?.tool_input ?? {};
  const file = String(ti.file_path ?? ti.notebook_path ?? ti.path ?? '');
  if (!file) process.exit(0);

  const norm = file.replace(/\\/g, '/');
  const base = path.posix.basename(norm).toLowerCase();

  const isEnv = /^\.env(\..+)?$/.test(base) && !/^\.env\.(example|sample|template)$/.test(base);
  const isSecret = isEnv
    || /\.(pem|key|p12|pfx|keystore|jks)$/.test(base)
    || /^(id_rsa|id_ed25519|id_ecdsa)(\.pub)?$/.test(base)
    || /^(credentials|secrets?|service-account)(\..+)?\.(json|ya?ml|toml)$/.test(base);
  if (isSecret) {
    decide('deny', `'${base}' looks like a secrets file. The agent never edits secrets — ask a human, or update .env.example with placeholder values.`);
  }

  if (/(^|\/)\.git\//.test(norm)) decide('deny', 'Editing git internals (.git/) is not allowed.');

  if (/(^|\/)\.claude\/(settings\.json|settings\.local\.json|hooks\/)/.test(norm)) {
    decide('deny', 'Harness guardrails (.claude/settings*.json, .claude/hooks/) are edited by humans only. Propose the change in chat instead.');
  }

  process.exit(0);
} catch (err) {
  process.stderr.write(`[harness] guard-files error: ${err?.message ?? err}\n`);
  process.exit(0);
}
