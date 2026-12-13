import { strict as assert } from 'node:assert';
import { authPage } from '../pages/AuthPage.js';
import { navigationShell } from '../pages/NavigationShell.js';
import { TEST_ACCOUNT } from '../support/selectors.js';

describe('PawGuard Android — Emulator Login & Tab Navigation', () => {
  it('signs in with the seeded volunteer emulator account and switches across Map, Animals, and Alerts tabs', async () => {
    await authPage.signInWithEmulatorAccount(TEST_ACCOUNT.email, TEST_ACCOUNT.password);
    await navigationShell.waitForShell();

    // Verify Map tab loads cleanly
    await navigationShell.openTab('map');
    await navigationShell.waitForMapTab();

    // Switch to Animals list tab
    await navigationShell.openTab('animals');
    await navigationShell.waitForAnimalsTab();

    // Switch to Alerts / Profile tab and confirm authenticated email is shown
    await navigationShell.openTab('alerts');
    await navigationShell.waitForAlertsTab();

    const displayedEmail = await navigationShell.getSignedInProfileEmail();
    assert.ok(
      displayedEmail.toLowerCase().includes(TEST_ACCOUNT.email.toLowerCase()),
      `Expected profile email to contain "${TEST_ACCOUNT.email}", got "${displayedEmail}"`
    );
  });
});
