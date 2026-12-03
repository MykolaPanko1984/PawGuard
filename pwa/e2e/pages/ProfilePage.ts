import { expect, Locator, Page } from '@playwright/test';
import { BasePage } from './BasePage';

export class ProfilePage extends BasePage {
  readonly root: Locator;
  readonly userEmail: Locator;
  readonly signOutButton: Locator;

  constructor(page: Page) {
    super(page);
    this.root = this.byTestId('alerts_profile_view');
    this.userEmail = this.byTestId('profile_user_email');
    this.signOutButton = this.byTestId('sign_out_button');
  }

  async expectVisible(): Promise<void> {
    await expect(this.root).toBeVisible();
    await expect(this.signOutButton).toBeVisible();
  }

  async signOut(): Promise<void> {
    await this.expectVisible();
    await this.signOutButton.click();
  }
}
