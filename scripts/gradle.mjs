#!/usr/bin/env node
// Cross-platform Gradle wrapper launcher: node scripts/gradle.mjs <tasks and flags>
import { spawnSync } from 'node:child_process';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const args = process.argv.slice(2);
const options = { cwd: root, stdio: 'inherit' };

// Node cannot spawn a .bat file directly, so Windows goes through cmd.exe with quoted arguments.
const quote = (arg) => (/^[\w:.=\/\\-]+$/.test(arg) ? arg : `"${arg.replace(/"/g, '""')}"`);

const result =
  process.platform === 'win32'
    ? spawnSync(['.\\gradlew.bat', ...args.map(quote)].join(' '), { ...options, shell: true })
    : spawnSync('./gradlew', args, options);

if (result.error) console.error(`Could not start Gradle: ${result.error.message}`);
process.exit(result.status ?? 1);
