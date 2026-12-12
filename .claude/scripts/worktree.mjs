#!/usr/bin/env node
// Create (or reuse) an isolated git worktree for a task.
//
//   node .claude/scripts/worktree.mjs --issue 42 --type feat --slug login-page
//
// Fetches, fast-forwards local main to origin/main ("pull" without touching your working folder),
// then creates branch `<type>/<issue>-<slug>` from that fresh main in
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

const warnings = [];
if (git(root, ['fetch', config.remote, '--prune']) === null) warnings.push(`git fetch ${config.remote} failed. The base may be stale.`);

// "Pull" the base branch: fast-forward local main to origin/main (never merge or reset).
const baseBranch = config.baseBranch;
const remoteBase = `${config.remote}/${baseBranch}`;
const hasRemoteBase = git(root, ['rev-parse', '--verify', '--quiet', remoteBase]) !== null;
const hasLocalBase = git(root, ['rev-parse', '--verify', '--quiet', `refs/heads/${baseBranch}`]) !== null;
if (hasRemoteBase) {
  const checkedOutAt = (git(root, ['worktree', 'list', '--porcelain']) ?? '')
    .split(/\r?\n\r?\n/)
    .find((block) => block.includes(`branch refs/heads/${baseBranch}`))
    ?.match(/^worktree (.+)$/m)?.[1];
  if (!hasLocalBase) {
    git(root, ['branch', '--track', baseBranch, remoteBase]);
  } else if (checkedOutAt) {
    if (git(checkedOutAt, ['merge', '--ff-only', remoteBase]) === null) {
      warnings.push(`Could not fast-forward local '${baseBranch}' in ${checkedOutAt} (diverged or conflicting local changes). Branched from ${remoteBase} instead.`);
    }
  } else if (git(root, ['merge-base', '--is-ancestor', baseBranch, remoteBase]) !== null) {
    git(root, ['update-ref', `refs/heads/${baseBranch}`, remoteBase]);
  } else {
    warnings.push(`Local '${baseBranch}' has diverged from ${remoteBase}. Left it untouched and branched from ${remoteBase}.`);
  }
}
// Branch from the freshly updated main (identical to origin/main when the fast-forward worked).
const base = hasRemoteBase ? remoteBase : hasLocalBase ? baseBranch : null;
if (!base) {
  console.error(`No base branch found (${remoteBase} or ${baseBranch}). Make the initial commit first.`);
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

if (branchExists) warnings.push(`Branch ${branch} already existed. Reused it as is (it may be behind ${baseBranch}).`);
const baseCommit = git(root, ['log', '-1', '--format=%h %s', base]);
console.log(JSON.stringify({ path: dir, branch, base, baseCommit, created: true, ...(warnings.length ? { warning: warnings.join(' ') } : {}) }));
