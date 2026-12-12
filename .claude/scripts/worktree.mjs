#!/usr/bin/env node
// Create (or reuse) an isolated git worktree for a task.
//
//   node .claude/scripts/worktree.mjs --issue 42 --type feat --slug login-page
//
// Creates branch `<type>/<issue>-<slug>` from the freshest base (origin/main, else main) in
// `<repo>/.claude/worktrees/<issue>-<slug>`, copies local env files (.env, .env.local, ...),
// runs the configured install command, and prints JSON: {"path": "...", "branch": "...", "created": true}.
// Then enter it from Claude Code with the EnterWorktree tool: EnterWorktree({ path: "<path>" }).
import { execFileSync, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { git, loadConfig, mainRepoRoot, slugify } from '../hooks/lib.mjs';

function arg(name, fallback) {
  const i = process.argv.indexOf(`--${name}`);
  return i >= 0 ? process.argv[i + 1] : fallback;
}

const issue = arg('issue');
const type = arg('type', 'feat');
const slug = slugify(arg('slug', 'task'));
if (!issue || !/^\d+$/.test(issue)) {
  console.error('Usage: node .claude/scripts/worktree.mjs --issue <number> [--type feat|fix|chore|docs|refactor|test] --slug <short-slug>');
  process.exit(2);
}

const root = mainRepoRoot(process.cwd());
const config = loadConfig(root);
const branch = `${type}/${issue}-${slug}`;
const dir = path.join(root, config.worktreeDir, `${issue}-${slug}`);

if (fs.existsSync(dir)) {
  console.log(JSON.stringify({ path: dir, branch: git(dir, ['rev-parse', '--abbrev-ref', 'HEAD']) ?? branch, created: false }));
  process.exit(0);
}

git(root, ['fetch', config.remote, '--prune']);
const remoteBase = `${config.remote}/${config.baseBranch}`;
const base = git(root, ['rev-parse', '--verify', '--quiet', remoteBase]) ? remoteBase
  : git(root, ['rev-parse', '--verify', '--quiet', config.baseBranch]) ? config.baseBranch : null;
if (!base) {
  console.error(`No base branch found (${remoteBase} or ${config.baseBranch}). Make the initial commit first.`);
  process.exit(1);
}

const branchExists = git(root, ['rev-parse', '--verify', '--quiet', `refs/heads/${branch}`]) !== null;
const addArgs = branchExists ? ['worktree', 'add', dir, branch] : ['worktree', 'add', '--no-track', '-b', branch, dir, base];
try {
  execFileSync('git', addArgs, { cwd: root, stdio: ['ignore', 'ignore', 'inherit'] });
} catch {
  console.error(`git ${addArgs.join(' ')} failed.`);
  process.exit(1);
}

// Copy untracked local env files so the app runs in the worktree too.
for (const name of fs.readdirSync(root)) {
  if (/^\.env(\..+)?$/.test(name) && !fs.existsSync(path.join(dir, name))) {
    fs.copyFileSync(path.join(root, name), path.join(dir, name));
  }
}

const install = config.commands?.install;
if (install) {
  const res = spawnSync(install, { cwd: dir, shell: true, stdio: ['ignore', 'ignore', 'inherit'] });
  if (res.status !== 0) console.error(`⚠ install command failed in worktree: ${install}`);
}

console.log(JSON.stringify({ path: dir, branch, base, created: true }));
