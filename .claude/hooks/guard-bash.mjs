#!/usr/bin/env node
// PreToolUse guard for Bash / PowerShell commands.
//
//  DENY  (never allowed for the agent):
//    - merging PRs (gh pr merge, merge via gh api), approving PRs
//    - force pushes, --mirror, --no-verify
//    - committing / merging / rebasing directly on a protected branch (main)
//    - rm -rf on dangerous targets, deleting/renaming the GitHub repo
//    - writing to .env / secret files through the shell
//    - `gh pr create` while the configured checks fail
//  ASK   (a human must approve in the permission prompt):
//    - every `git push`
//    - anything that writes to GitHub (issues, comments, reviews, labels, api writes)
//    - destructive local git ops (reset --hard, clean -f, branch -D, stash drop, ...)
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  readStdinJson, decide, loadConfig, currentBranch, hasCommits, repoRoot, splitSegments, tokenize,
} from './lib.mjs';

const HERE = path.dirname(fileURLToPath(import.meta.url));

try {
  const input = await readStdinJson();
  const cmd = String(input?.tool_input?.command ?? '');
  const cwd = input?.cwd || process.cwd();
  if (!cmd.trim()) process.exit(0);

  const config = loadConfig(cwd);
  const protectedBranches = config.protectedBranches ?? ['main', 'master'];
  const asks = [];
  const prCreateDirs = [];

  // Whole-command checks (before splitting, since redirects/quotes matter less here).
  if (/--no-verify\b/.test(cmd)) decide('deny', 'Skipping git hooks (--no-verify) is not allowed.');
  if (/(>>?|\btee\b(\s+-a)?|Set-Content|Add-Content|Out-File)\s*(-Path\s+)?["']?[^\s"'|;&]*\.env(\.(?!example\b|sample\b|template\b)[\w.-]+)?["']?(\s|$)/i.test(cmd)) {
    decide('deny', 'Writing to .env / secret files is not allowed for the agent. Ask a human to edit it, or update .env.example instead.');
  }

  for (const seg of splitSegments(cmd)) {
    const tokens = stripPrefix(tokenize(seg));
    if (!tokens.length) continue;
    const bin = path.basename(tokens[0]).toLowerCase().replace(/\.exe$/, '');

    if (bin === 'git') checkGit(tokens, cwd);
    else if (bin === 'gh') checkGh(tokens, cwd);
    else if (bin === 'rm' || bin === 'remove-item' || bin === 'rmdir' || bin === 'del' || bin === 'ri') checkRm(tokens);
  }

  // Quality gate: run configured checks before a PR is opened.
  for (const dir of prCreateDirs) runChecksOrDeny(dir);

  if (asks.length) decide('ask', [...new Set(asks)].join(' | '));
  process.exit(0);

  // ---------------------------------------------------------------------------

  function stripPrefix(tokens) {
    let i = 0;
    while (i < tokens.length && (/^[A-Za-z_][A-Za-z0-9_]*=/.test(tokens[i]) || ['sudo', 'command', 'time', 'env', 'exec', '&'].includes(tokens[i]))) i++;
    return tokens.slice(i);
  }

  function checkGit(tokens, baseDir) {
    let dir = baseDir;
    let j = 1;
    while (j < tokens.length && tokens[j].startsWith('-')) {
      if (tokens[j] === '-C') { dir = path.resolve(dir, tokens[j + 1] ?? '.'); j += 2; }
      else if (['-c', '--git-dir', '--work-tree', '--namespace'].includes(tokens[j])) j += 2;
      else j++;
    }
    const sub = tokens[j];
    const args = tokens.slice(j + 1);
    const flags = args.filter((a) => a.startsWith('-'));
    const branch = currentBranch(dir);
    const onProtected = hasCommits(dir) && protectedBranches.includes(branch);

    switch (sub) {
      case 'push': {
        if (flags.some((f) => /^(--force|--force-with-lease|--force-if-includes|-f|--mirror)(=|$)/.test(f) || /^-[a-zA-Z]*f/.test(f) && !f.startsWith('--'))
            || args.some((a) => /^\+/.test(a))) {
          decide('deny', 'Force pushes / --mirror are never allowed for the agent.');
        }
        const targetsProtected = args.some((a) => protectedBranches.some((b) => a === b || a.endsWith(`:${b}`) || a.endsWith(`/${b}`)))
          || (onProtected && !args.some((a) => !a.startsWith('-') && a !== config.remote));
        asks.push(targetsProtected
          ? `PUSH TO PROTECTED BRANCH (${protectedBranches.join('/')}) — only approve for the initial harness bootstrap or an agreed exception.`
          : 'git push requires explicit human approval.');
        return;
      }
      case 'commit':
        if (onProtected) decide('deny', `Do not commit directly to '${branch}'. Create a task branch first (e.g. feat/<issue>-<slug>) or use /deliver-task.`);
        return;
      case 'merge':
        if (onProtected) decide('deny', `Merging into '${branch}' is done by humans through a reviewed PR, never by the agent.`);
        return;
      case 'rebase':
      case 'cherry-pick':
      case 'revert':
        if (onProtected) decide('deny', `Do not rewrite or add history on '${branch}'. Work on a task branch.`);
        return;
      case 'reset':
        if (flags.includes('--hard') || flags.includes('--merge')) asks.push('git reset --hard discards local work — confirm.');
        return;
      case 'clean':
        if (flags.some((f) => /^-[a-zA-Z]*f/.test(f) || f === '--force')) asks.push('git clean -f deletes untracked files — confirm.');
        return;
      case 'checkout':
      case 'restore':
        if (args.includes('.') || args.includes('--') && args.at(-1) === '.') asks.push('This discards uncommitted changes — confirm.');
        return;
      case 'branch':
        if (flags.some((f) => f === '-D' || f === '--delete' && flags.includes('--force'))) asks.push('Force-deleting a branch — confirm.');
        return;
      case 'stash':
        if (['drop', 'clear'].includes(args[0])) asks.push('Dropping stashed work — confirm.');
        return;
      case 'worktree':
        if (args[0] === 'remove' && flags.some((f) => f === '--force' || f === '-f')) asks.push('Force-removing a worktree (may lose work) — confirm.');
        return;
      case 'tag':
        if (flags.includes('-d') || flags.includes('--delete')) asks.push('Deleting a tag — confirm.');
        return;
      default:
    }
  }

  function checkGh(tokens, baseDir) {
    const [, group, action, ...rest] = tokens;
    const all = tokens.slice(1);
    if (group === 'pr' && action === 'merge') decide('deny', 'The agent never merges PRs. A human merges after review.');
    if (group === 'pr' && action === 'review' && rest.some((a) => a === '--approve' || a === '-a')) {
      decide('deny', 'Approving PRs is a human decision. Use --comment or --request-changes.');
    }
    if (group === 'repo' && ['delete', 'archive', 'rename', 'edit'].includes(action)) decide('deny', `gh repo ${action} changes the repository itself — a human must do this.`);
    if (group === 'api') {
      const joined = all.join(' ');
      if (/\/merges?\b|\/merge\b|automerge|enablePullRequestAutoMerge|mergePullRequest/i.test(joined)) decide('deny', 'Merging via the API is never allowed for the agent.');
      if (/\/reviews\b/.test(joined) && /APPROVE/.test(joined)) decide('deny', 'Approving PRs is a human decision.');
      const method = (all.find((a, i) => (all[i - 1] === '-X' || all[i - 1] === '--method')) || (/-X\s*(\w+)|--method[= ](\w+)/.exec(joined)?.slice(1).find(Boolean)) || '').toUpperCase();
      const hasFields = all.some((a) => /^(-f|-F|--field|--raw-field|--input)$/.test(a));
      if (['POST', 'PUT', 'PATCH', 'DELETE'].includes(method) || (hasFields && method !== 'GET')) asks.push('gh api write call to GitHub — confirm.');
      return;
    }
    if (group === 'pr' && action === 'create') {
      prCreateDirs.push(baseDir);
      asks.push('Opening a pull request on GitHub — confirm.');
      return;
    }
    const writes = {
      issue: ['create', 'edit', 'close', 'reopen', 'comment', 'delete', 'transfer', 'pin', 'unpin', 'lock', 'unlock', 'develop'],
      pr: ['edit', 'close', 'reopen', 'comment', 'review', 'ready', 'lock', 'unlock', 'update-branch'],
      label: ['create', 'edit', 'delete', 'clone'],
      release: ['create', 'edit', 'delete', 'upload'],
      repo: ['create', 'fork', 'sync'],
      workflow: ['run', 'enable', 'disable'],
      run: ['rerun', 'cancel', 'delete'],
      secret: ['set', 'delete'],
      variable: ['set', 'delete'],
    };
    if (writes[group]?.includes(action)) asks.push(`gh ${group} ${action} writes to GitHub — confirm.`);
  }

  function checkRm(tokens) {
    const args = tokens.slice(1);
    const flags = args.filter((a) => a.startsWith('-')).join(' ').toLowerCase();
    const recursive = /(^|\s)-[a-z]*r|--recursive|-recurse/.test(flags);
    if (!recursive) return;
    const targets = args.filter((a) => !a.startsWith('-'));
    const dangerous = /^(\/|\/\*|~|~\/|~\/\*|\$home|\$env:userprofile|\.|\.\/|\.\.|\.\.\/.*|\*|[a-z]:\\?|[a-z]:\/|\.git|\.git\/.*|\.claude|\.claude\/?)$/i;
    if (targets.length === 0 || targets.some((t) => dangerous.test(t.replace(/["']/g, '')))) {
      decide('deny', `Refusing recursive delete of a dangerous target (${targets.join(' ') || 'none given'}).`);
    }
  }

  function runChecksOrDeny(dir) {
    const root = repoRoot(dir) ?? dir;
    let script = path.join(root, '.claude', 'scripts', 'check.mjs');
    if (!fs.existsSync(script)) script = path.resolve(HERE, '..', 'scripts', 'check.mjs');
    const res = spawnSync(process.execPath, [script, '--quiet'], { cwd: root, encoding: 'utf8', timeout: 14 * 60 * 1000 });
    if (res.status !== 0) {
      const out = `${res.stdout ?? ''}\n${res.stderr ?? ''}`.trim().split(/\r?\n/).slice(-60).join('\n');
      decide('deny', `Checks failed — fix them before opening a PR (run: node .claude/scripts/check.mjs).\n${out}`);
    }
  }
} catch (err) {
  // Never brick the session on a hook bug; permission rules in settings.json still apply.
  process.stderr.write(`[harness] guard-bash error: ${err?.message ?? err}\n`);
  process.exit(0);
}
