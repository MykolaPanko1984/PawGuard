import fs from 'node:fs';
import path from 'node:path';
import { test as setup, expect } from './fixtures/base.fixture';
import { AUTH_STORAGE_STATE } from '../playwright.config';
import {
  assertEmulatorsReachable,
  ensureEmulatorUser,
  getWebTestCredentials
} from './helpers/emulatorSeed';

setup('authenticate isolated web E2E volunteer and persist IndexedDB session', async ({
  page,
  pages
}) => {
  await assertEmulatorsReachable();
  const creds = getWebTestCredentials();
  await ensureEmulatorUser(creds);

  await pages.auth.goto('/');
  await pages.auth.expectVisible();
  await pages.auth.selectEnglish();
  await pages.auth.signInWithEmulator(creds.email, creds.password);

  await pages.dashboard.waitUntilAuthenticated();
  // Confirm Firestore user profile bootstrap (volunteer write role) completed before snapshotting state
  await pages.dashboard.openAnimalsTab();
  await expect(pages.dashboard.listAddAnimalFab).toBeVisible({ timeout: 20_000 });

  fs.mkdirSync(path.dirname(AUTH_STORAGE_STATE), { recursive: true });
  await page.context().storageState({
    path: AUTH_STORAGE_STATE,
    indexedDB: true
  });
});
