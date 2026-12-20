import {
  TEST_ACCOUNT,
  isTestTagDisplayed,
  scrollVerticallyToTestTag,
  typeIntoTestTag,
  waitForTestTag
} from '../support/selectors.js';

export class AuthPage {
  async waitForAuthScreen(timeoutMs = 25000): Promise<void> {
    await waitForTestTag('auth_screen', timeoutMs);
  }

  async signInWithEmulatorAccount(
    email = TEST_ACCOUNT.email,
    password = TEST_ACCOUNT.password
  ): Promise<void> {
    // If already signed into the authenticated shell, skip login cleanly
    if (await isTestTagDisplayed('nav_tab_animals')) {
      return;
    }

    await this.waitForAuthScreen();
    await scrollVerticallyToTestTag('emulator_login_email_input', 'down', 3);
    await typeIntoTestTag('emulator_login_email_input', email);
    await typeIntoTestTag('emulator_login_password_input', password);

    const submitBtn = await scrollVerticallyToTestTag(
      'emulator_login_submit_button',
      'down',
      3
    );
    await submitBtn.click();

    // Wait for authenticated bottom navigation shell to appear
    await waitForTestTag('nav_tab_animals', 30000);
  }

  async signInFreshWithEmulatorAccount(
    email = TEST_ACCOUNT.email,
    password = TEST_ACCOUNT.password
  ): Promise<void> {
    if (await isTestTagDisplayed('topbar_logout_button')) {
      const logoutBtn = await waitForTestTag('topbar_logout_button', 10000);
      await logoutBtn.click();
    }

    await this.waitForAuthScreen(25000);
    await scrollVerticallyToTestTag('emulator_login_email_input', 'down', 3);
    await typeIntoTestTag('emulator_login_email_input', email);
    await typeIntoTestTag('emulator_login_password_input', password);

    const submitBtn = await scrollVerticallyToTestTag(
      'emulator_login_submit_button',
      'down',
      3
    );
    await submitBtn.click();

    // Must transition directly to authenticated shell without hanging on account_loading_state
    await waitForTestTag('nav_tab_animals', 30000);
  }
}

export const authPage = new AuthPage();
