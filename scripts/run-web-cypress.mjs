import { spawn } from 'node:child_process';

const PORT = process.env.CYPRESS_VITE_PORT ?? '4174';
const BASE_URL = process.env.CYPRESS_BASE_URL ?? `http://127.0.0.1:${PORT}`;
const AUTH_HOST = process.env.VITE_FIREBASE_AUTH_EMULATOR_HOST ?? '127.0.0.1:9099';
const FIRESTORE_HOST = process.env.VITE_FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085';
const PROJECT_ID = process.env.VITE_FIREBASE_PROJECT_ID ?? 'demo-pawguard';
const DATABASE_ID =
  process.env.VITE_FIRESTORE_DATABASE_ID ??
  'ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e';

const isWindows = process.platform === 'win32';
const npmCmd = isWindows ? process.env.ComSpec ?? 'cmd.exe' : 'npm';

function spawnNpm(npmArgs, extraEnv, { detached = false } = {}) {
  const args = isWindows ? ['/d', '/s', '/c', `npm ${npmArgs.join(' ')}`] : npmArgs;
  return spawn(npmCmd, args, {
    env: {
      ...process.env,
      ...extraEnv
    },
    stdio: 'inherit',
    detached: !isWindows && detached
  });
}

async function waitForServer(url, timeoutMs = 60_000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const res = await fetch(url);
      if (res.ok || res.status < 500) {
        return;
      }
    } catch {
      // Dev server still booting
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
  }
  throw new Error(`Vite dev server at ${url} did not become ready within ${timeoutMs}ms`);
}

const sharedEnv = {
  CYPRESS_BASE_URL: BASE_URL,
  VITE_FIREBASE_USE_EMULATOR: 'true',
  VITE_FIREBASE_AUTH_EMULATOR_HOST: AUTH_HOST,
  VITE_FIRESTORE_EMULATOR_HOST: FIRESTORE_HOST,
  VITE_FIREBASE_PROJECT_ID: PROJECT_ID,
  VITE_FIRESTORE_DATABASE_ID: DATABASE_ID
};

const viteServer = spawnNpm(
  ['--prefix', 'pwa', 'run', 'dev', '--', '--host', '127.0.0.1', '--port', PORT, '--strictPort'],
  sharedEnv,
  { detached: true }
);

function cleanupServer() {
  if (viteServer.killed || !viteServer.pid) return;
  try {
    if (!isWindows) {
      process.kill(-viteServer.pid, 'SIGTERM');
    } else {
      viteServer.kill('SIGTERM');
    }
  } catch {
    try {
      viteServer.kill('SIGTERM');
    } catch {
      // Process already exited
    }
  }
}

process.on('SIGINT', () => {
  cleanupServer();
  process.exit(130);
});
process.on('SIGTERM', () => {
  cleanupServer();
  process.exit(143);
});

try {
  await waitForServer(BASE_URL);
  const cypressChild = spawnNpm(['--prefix', 'pwa', 'run', 'cy:run'], sharedEnv);
  const exitCode = await new Promise((resolve, reject) => {
    cypressChild.on('error', reject);
    cypressChild.on('exit', (code, signal) => {
      if (signal) {
        reject(new Error(`Cypress exited after signal ${signal}`));
      } else {
        resolve(code ?? 1);
      }
    });
  });
  process.exitCode = Number(exitCode);
} catch (err) {
  console.error('[run-web-cypress] Failed:', err);
  process.exitCode = 1;
} finally {
  cleanupServer();
}
