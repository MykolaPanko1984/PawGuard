import { test, expect } from '../fixtures/base.fixture';
import { getWebTestCredentials } from '../helpers/emulatorSeed';

// Use a clean browser context so signing out never mutates the shared AUTH_STORAGE_STATE
// used by other parallel tests.
test.use({ storageState: { cookies: [], origins: [] } });

test.describe('PawGuard Smoke — Logout Flow @smoke', () => {
  test('signs out from Alerts & Profile tab and returns to auth_screen cleanly', async ({
    page,
    pages
  }) => {
    const creds = getWebTestCredentials();

    await pages.auth.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmulator(creds.email, creds.password);

    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAlertsProfileTab();
    await pages.profile.expectVisible();
    await expect(pages.profile.userEmail).toHaveText(creds.email);

    await pages.profile.signOut();

    await pages.auth.expectVisible();
    await expect(pages.dashboard.appTitle).toBeHidden();

    // Confirm reload remains signed out
    await page.reload({ waitUntil: 'domcontentloaded' });
    await pages.auth.expectVisible();
  });
});
