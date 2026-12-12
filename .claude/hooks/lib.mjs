// Shared helpers for harness hooks and scripts. Node >= 18, no dependencies.
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';

export const DEFAULT_CONFIG = {
  baseBranch: 'main',
  remote: 'origin',
  worktreeDir: '.claude/worktrees',
  protectedBranches: ['main', 'master'],
  commands: { install: '', format: '', lint: '', typecheck: '', test: '', build: '', dev: '' },
  checksBeforePR: ['format', 'lint', 'typecheck', 'test', 'build'],
};

export async function readStdinJson() {
  const chunks = [];
  for await (const chunk of process.stdin) chunks.push(chunk);
  const raw = Buffer.concat(chunks).toString('utf8').trim();
  if (!raw) return {};
  try {
    return JSON.parse(raw);
  } catch {
    return {};
  }
}

/** Run git and return trimmed stdout, or null on any failure. */
export function git(dir, args) {
  try {
    return execFileSync('git', args, { cwd: dir, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'], timeout: 10000 }).trim();
  } catch {
    return null;
  }
}

/** Run gh and return trimmed stdout, or null on any failure. */
export function gh(dir, args, timeout = 5000) {
  try {
    return execFileSync('gh', args, { cwd: dir, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'], timeout }).trim();
  } catch {
    return null;
  }
}

export function repoRoot(dir) {
  return git(dir, ['rev-parse', '--show-toplevel']);
}

/** Root of the main checkout (not a linked worktree). */
export function mainRepoRoot(dir) {
  const common = git(dir, ['rev-parse', '--path-format=absolute', '--git-common-dir']);
  return common ? path.dirname(common) : repoRoot(dir);
}

export function currentBranch(dir) {
  return git(dir, ['symbolic-ref', '--quiet', '--short', 'HEAD']) ?? git(dir, ['rev-parse', '--abbrev-ref', 'HEAD']);
}

export function hasCommits(dir) {
  return git(dir, ['rev-parse', '--verify', '--quiet', 'HEAD']) !== null;
}

export function loadConfig(dir) {
  const root = repoRoot(dir) ?? dir;
  const file = path.join(root, '.claude', 'harness.config.json');
  let user = {};
  try {
    user = JSON.parse(fs.readFileSync(file, 'utf8'));
  } catch {
    /* use defaults */
  }
  return {
    ...DEFAULT_CONFIG,
    ...user,
    commands: { ...DEFAULT_CONFIG.commands, ...(user.commands ?? {}) },
    _root: root,
  };
}

/** Emit a PreToolUse permission decision and exit. decision: 'deny' | 'ask'. */
export function decide(decision, reason) {
  process.stdout.write(
    JSON.stringify({
      hookSpecificOutput: {
        hookEventName: 'PreToolUse',
        permissionDecision: decision,
        permissionDecisionReason: `[harness] ${reason}`,
      },
    }),
  );
  process.exit(0);
}

/** Split a shell command line into simple segments (rough, quote-unaware for separators). */
export function splitSegments(cmd) {
  return cmd
    .split(/&&|\|\||;|\||\r?\n/)
    .map((s) => s.trim())
    .filter(Boolean);
}

/** Tokenize a segment, honouring simple single/double quotes. */
export function tokenize(segment) {
  const out = [];
  const re = /"([^"]*)"|'([^']*)'|(\S+)/g;
  let m;
  while ((m = re.exec(segment))) out.push(m[1] ?? m[2] ?? m[3]);
  return out;
}

export function slugify(text, max = 40) {
  return String(text)
    .toLowerCase()
    .normalize('NFKD')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, max)
    .replace(/-+$/g, '');
}
