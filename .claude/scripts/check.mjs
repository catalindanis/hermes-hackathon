#!/usr/bin/env node
// Run the project's quality checks as configured in .claude/harness.config.json.
//
//   node .claude/scripts/check.mjs            # runs config.checksBeforePR (format, lint, typecheck, test, build)
//   node .claude/scripts/check.mjs lint test  # runs only the named checks
//   node .claude/scripts/check.mjs --quiet    # capture output, print only failures (used by the PR gate hook)
//
// Exit code 0 = everything configured passed (unconfigured checks are skipped with a warning).
import { spawnSync } from 'node:child_process';
import { loadConfig } from '../hooks/lib.mjs';

const argv = process.argv.slice(2);
const quiet = argv.includes('--quiet');
const names = argv.filter((a) => !a.startsWith('--'));

const config = loadConfig(process.cwd());
const root = config._root;
const toRun = names.length ? names : config.checksBeforePR;

const results = [];
for (const name of toRun) {
  const command = config.commands?.[name];
  if (!command) {
    results.push({ name, status: 'skipped' });
    continue;
  }
  if (!quiet) console.log(`\n▶ ${name}: ${command}`);
  const started = Date.now();
  const res = spawnSync(command, { cwd: root, shell: true, encoding: 'utf8', stdio: quiet ? 'pipe' : 'inherit' });
  const secs = ((Date.now() - started) / 1000).toFixed(1);
  const ok = res.status === 0;
  results.push({ name, status: ok ? 'passed' : 'FAILED', secs, output: quiet ? `${res.stdout ?? ''}${res.stderr ?? ''}` : '' });
  if (!ok) break; // fail fast
}

const failed = results.find((r) => r.status === 'FAILED');
const skipped = results.filter((r) => r.status === 'skipped').map((r) => r.name);

if (failed && quiet) {
  console.log(`✖ ${failed.name} failed (${config.commands[failed.name]}):`);
  console.log(failed.output.trim().split(/\r?\n/).slice(-50).join('\n'));
}
console.log('\nCheck summary:');
for (const r of results) console.log(`  ${r.status === 'passed' ? '✔' : r.status === 'skipped' ? '–' : '✖'} ${r.name} ${r.status}${r.secs ? ` (${r.secs}s)` : ''}`);
if (skipped.length) console.log(`\n⚠ Not configured (skipped): ${skipped.join(', ')} — set them in .claude/harness.config.json`);

process.exit(failed ? 1 : 0);
