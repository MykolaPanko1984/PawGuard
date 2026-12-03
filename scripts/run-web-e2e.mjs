import { spawn } from 'node:child_process';

const isWindows = process.platform === 'win32';
const command = isWindows ? process.env.ComSpec ?? 'cmd.exe' : 'npm';
const args = isWindows
  ? ['/d', '/s', '/c', 'npm --prefix pwa run test:e2e']
  : ['--prefix', 'pwa', 'run', 'test:e2e'];
const child = spawn(
  command,
  args,
  {
    env: {
      ...process.env,
      VITE_FIREBASE_PROJECT_ID: 'demo-pawguard'
    },
    stdio: 'inherit'
  }
);

child.on('error', (error) => {
  console.error('Failed to launch PWA E2E tests:', error);
  process.exitCode = 1;
});

child.on('exit', (code, signal) => {
  if (signal) {
    console.error(`PWA E2E tests exited after signal ${signal}.`);
    process.exitCode = 1;
    return;
  }
  process.exitCode = code ?? 1;
});
