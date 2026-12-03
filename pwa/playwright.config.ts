import { defineConfig, devices } from '@playwright/test';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

export const AUTH_STORAGE_STATE = path.join(__dirname, 'playwright/.auth/web-user.json');

const baseURL = process.env.PLAYWRIGHT_BASE_URL ?? 'http://127.0.0.1:4173';
const authEmulatorHost = process.env.VITE_FIREBASE_AUTH_EMULATOR_HOST ?? '127.0.0.1:9099';
const firestoreEmulatorHost = process.env.VITE_FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085';

export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 2 : 0,
  workers: process.env.CI ? 2 : undefined,
  timeout: 45_000,
  expect: {
    timeout: 12_000
  },
  reporter: [
    ['list'],
    ['html', { outputFolder: 'playwright-report', open: 'never' }],
    ['junit', { outputFile: 'test-results/playwright-junit.xml' }]
  ],
  use: {
    baseURL,
    trace: 'on-first-retry',
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
    serviceWorkers: 'allow',
    locale: 'en-US'
  },
  projects: [
    {
      name: 'setup',
      testMatch: /auth\.setup\.ts/,
      use: {
        ...devices['Pixel 7']
      }
    },
    {
      name: 'Pixel 7 (Chromium)',
      testMatch: /tests\/.*\.spec\.ts/,
      dependencies: ['setup'],
      use: {
        ...devices['Pixel 7'],
        storageState: AUTH_STORAGE_STATE
      }
    },
    {
      name: 'iPhone 14 (WebKit)',
      testMatch: /tests\/.*\.spec\.ts/,
      dependencies: ['setup'],
      use: {
        ...devices['iPhone 14'],
        storageState: AUTH_STORAGE_STATE
      }
    }
  ],
  webServer: process.env.PLAYWRIGHT_BASE_URL
    ? undefined
    : {
        command: 'npm run dev -- --host 127.0.0.1 --port 4173 --strictPort',
        url: baseURL,
        reuseExistingServer: !process.env.CI,
        timeout: 60_000,
        env: {
          ...process.env,
          VITE_FIREBASE_USE_EMULATOR: 'true',
          VITE_FIREBASE_AUTH_EMULATOR_HOST: authEmulatorHost,
          VITE_FIRESTORE_EMULATOR_HOST: firestoreEmulatorHost,
          VITE_FIREBASE_PROJECT_ID:
            process.env.VITE_FIREBASE_PROJECT_ID ?? 'demo-pawguard',
          VITE_FIRESTORE_DATABASE_ID:
            process.env.VITE_FIRESTORE_DATABASE_ID ??
            'ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e'
        }
      }
});
