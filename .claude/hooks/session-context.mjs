#!/usr/bin/env node
// SessionStart hook: orient every session — branch, linked issue, PR, worktrees, config status, golden rules.
import { readStdinJson, git, gh, loadConfig, currentBranch, hasCommits, repoRoot, mainRepoRoot } from './lib.mjs';

try {
  const input = await readStdinJson();
  const cwd = input?.cwd || process.cwd();
  const root = repoRoot(cwd);
  if (!root) process.exit(0);

  const config = loadConfig(cwd);
  const lines = ['## Harness session context (auto-generated)'];

  const branch = hasCommits(cwd) ? currentBranch(cwd) : `${currentBranch(cwd) ?? 'main'} (no commits yet)`;
  const isWorktree = mainRepoRoot(cwd) !== root;
  const dirty = (git(cwd, ['status', '--porcelain']) ?? '').split('\n').filter(Boolean).length;
  lines.push(`- Branch: \`${branch}\`${isWorktree ? ` (linked worktree at ${root})` : ''} — ${dirty} uncommitted change(s)`);

  const ahead = git(cwd, ['rev-list', '--left-right', '--count', `${config.remote}/${config.baseBranch}...HEAD`]);
  if (ahead) {
    const [behind, aheadN] = ahead.split(/\s+/);
    lines.push(`- vs ${config.remote}/${config.baseBranch}: ${aheadN} ahead, ${behind} behind`);
  }

  const issueNum = /(?:^|\/)(\d+)-/.exec(branch ?? '')?.[1];
  if (issueNum) {
    const issue = gh(cwd, ['issue', 'view', issueNum, '--json', 'number,title,state,url', '--template', '#{{.number}} {{.title}} [{{.state}}] {{.url}}']);
    lines.push(`- Linked issue: ${issue ?? `#${issueNum} (could not fetch)`}`);
    const pr = gh(cwd, ['pr', 'view', '--json', 'number,state,url,reviewDecision', '--template', '#{{.number}} [{{.state}}] review={{.reviewDecision}} {{.url}}']);
    if (pr) lines.push(`- PR for this branch: ${pr}`);
    lines.push(`- Local task notes (if any): .claude/tasks/${issueNum}-*/`);
  }

  const wts = (git(cwd, ['worktree', 'list']) ?? '').split('\n').filter(Boolean);
  if (wts.length > 1) lines.push(`- Worktrees:\n${wts.map((w) => `    ${w}`).join('\n')}`);

  const missing = (config.checksBeforePR ?? []).filter((k) => !config.commands?.[k]);
  if (missing.length === (config.checksBeforePR ?? []).length) {
    lines.push('- ⚠ Stack not configured: `.claude/harness.config.json` has no check commands yet. Run /plan-project or fill them in.');
  } else if (missing.length) {
    lines.push(`- Check commands not configured (skipped): ${missing.join(', ')}`);
  }

  lines.push(
    '',
    'Golden rules: never `git push` without explicit human approval in this session; never merge PRs; never commit to',
    `${config.protectedBranches.join('/')}; never touch secrets. Read CLAUDE.md and docs/README.md before working.`,
  );

  process.stdout.write(JSON.stringify({ hookSpecificOutput: { hookEventName: 'SessionStart', additionalContext: lines.join('\n') } }));
  process.exit(0);
} catch (err) {
  process.stderr.write(`[harness] session-context error: ${err?.message ?? err}\n`);
  process.exit(0);
}
