import { expect, Locator, Page } from '@playwright/test';
import { BasePage } from './BasePage';

export type AdminUserFilterTab = 'all' | 'pending' | 'approved' | 'blocked';
export type AdminAssignableRole = 'admin' | 'volunteer' | 'viewer';

export class AdminPage extends BasePage {
  readonly userDirectorySection: Locator;
  readonly userSearchInput: Locator;
  readonly blockReasonInput: Locator;
  readonly confirmBlockButton: Locator;
  readonly toastStatus: Locator;

  constructor(page: Page) {
    super(page);
    this.userDirectorySection = this.byTestId('admin_user_directory_section');
    this.userSearchInput = this.byTestId('admin_user_search_input');
    this.blockReasonInput = this.byTestId('block_reason_input');
    this.confirmBlockButton = this.byTestId('confirm_block_user_btn');
    this.toastStatus = this.page.locator('[role="status"]');
  }

  async expectDirectoryVisible(): Promise<void> {
    await expect(this.userDirectorySection).toBeVisible({ timeout: 15_000 });
    await expect(this.userSearchInput).toBeVisible();
  }

  filterTab(tab: AdminUserFilterTab): Locator {
    return this.byTestId(`admin_user_filter_${tab}`);
  }

  userCard(uid: string): Locator {
    return this.byTestId(`admin_user_card_${uid}`);
  }

  roleDropdown(uid: string): Locator {
    return this.byTestId(`user_role_dropdown_${uid}`);
  }

  approveButton(uid: string): Locator {
    return this.byTestId(`admin_approve_user_${uid}`);
  }

  blockButton(uid: string): Locator {
    return this.byTestId(`admin_block_user_${uid}`);
  }

  unblockButton(uid: string): Locator {
    return this.byTestId(`admin_unblock_user_${uid}`);
  }

  async selectStatusFilter(tab: AdminUserFilterTab): Promise<void> {
    await this.filterTab(tab).click();
  }

  async searchUsers(query: string): Promise<void> {
    await this.userSearchInput.fill(query);
  }

  async clearSearch(): Promise<void> {
    await this.userSearchInput.fill('');
  }

  async approveUser(uid: string): Promise<void> {
    const btn = this.approveButton(uid);
    await expect(btn).toBeVisible({ timeout: 15_000 });
    await btn.click();
    await expect(btn).toBeHidden({ timeout: 15_000 });
    await expect(this.toastStatus).toContainText('Approved', { timeout: 15_000 });
  }

  async changeUserRole(uid: string, role: AdminAssignableRole): Promise<void> {
    const dropdown = this.roleDropdown(uid);
    await expect(dropdown).toBeEnabled({ timeout: 15_000 });
    await dropdown.selectOption(role);
    await expect(dropdown).toHaveValue(role, { timeout: 15_000 });
  }

  async blockUser(uid: string, reason: string): Promise<void> {
    const btn = this.blockButton(uid);
    await expect(btn).toBeVisible({ timeout: 15_000 });
    await btn.click();
    await expect(this.blockReasonInput).toBeVisible({ timeout: 10_000 });
    if (reason) {
      await this.blockReasonInput.fill(reason);
    }
    await this.confirmBlockButton.click();
    await expect(this.blockReasonInput).toBeHidden({ timeout: 15_000 });
    await expect(this.toastStatus).toContainText('Blocked', { timeout: 15_000 });
  }

  async unblockUser(uid: string): Promise<void> {
    const btn = this.unblockButton(uid);
    await expect(btn).toBeVisible({ timeout: 15_000 });
    await btn.click();
    await expect(btn).toBeHidden({ timeout: 15_000 });
    await expect(this.toastStatus).toContainText('Approved', { timeout: 15_000 });
  }
}
