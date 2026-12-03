import { expect, Locator, Page } from '@playwright/test';
import { BasePage } from './BasePage';

export class BlockedPage extends BasePage {
  readonly root: Locator;
  readonly reasonBox: Locator;
  readonly logoutButton: Locator;

  constructor(page: Page) {
    super(page);
    this.root = this.byTestId('blocked_account_screen');
    this.reasonBox = this.byTestId('blocked_reason_box');
    this.logoutButton = this.byTestId('blocked_logout_button');
  }

  async expectVisible(expectedReason?: string): Promise<void> {
    await expect(this.root).toBeVisible({ timeout: 20_000 });
    await expect(this.logoutButton).toBeVisible();
    if (expectedReason) {
      await expect(this.reasonBox).toBeVisible();
      await expect(this.reasonBox).toContainText(expectedReason);
    }
  }

  async logout(): Promise<void> {
    await this.logoutButton.click();
  }
}
