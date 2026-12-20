import { expect, Locator, Page } from '@playwright/test';
import { BasePage } from './BasePage';

export class PetDetailPage extends BasePage {
  readonly root: Locator;
  readonly animalName: Locator;
  readonly backButton: Locator;
  readonly shareButton: Locator;
  readonly editButton: Locator;
  readonly deleteButton: Locator;
  readonly historyCard: Locator;
  readonly historyLatest: Locator;
  readonly historyCreated: Locator;
  readonly historyExpandButton: Locator;
  readonly moreMenuButton: Locator;
  readonly markDuplicateAction: Locator;
  readonly duplicateConfirmDialog: Locator;
  readonly duplicateConfirmAccept: Locator;

  constructor(page: Page) {
    super(page);
    this.root = this.byTestId('animal_detail_view');
    this.animalName = this.byTestId('detail_animal_name');
    this.backButton = this.byTestId('detail_back_button');
    this.shareButton = this.byTestId('detail_share_button');
    this.editButton = this.byTestId('detail_edit_button');
    this.deleteButton = this.byTestId('detail_delete_button');
    this.historyCard = this.byTestId('detail_history_card');
    this.historyLatest = this.byTestId('detail_history_latest');
    this.historyCreated = this.byTestId('detail_history_created');
    this.historyExpandButton = this.byTestId('detail_history_expand_button');
    this.moreMenuButton = this.byTestId('detail_more_menu_btn');
    this.markDuplicateAction = this.byTestId('detail_mark_duplicate_action');
    this.duplicateConfirmDialog = this.byTestId('detail_duplicate_confirm_dialog');
    this.duplicateConfirmAccept = this.byTestId('detail_duplicate_confirm_accept');
  }

  async expectVisible(expectedName?: string): Promise<void> {
    await expect(this.root).toBeVisible({ timeout: 15_000 });
    if (expectedName) {
      await expect(this.animalName).toHaveText(expectedName);
    }
  }

  tagChip(tag: string): Locator {
    return this.byTestId(`detail_tag_chip_${tag.toLowerCase()}`);
  }

  async openEdit(): Promise<void> {
    await this.editButton.click();
  }

  async goBack(): Promise<void> {
    await this.backButton.click();
    await expect(this.root).toBeHidden();
  }

  /**
   * Soft-archives the current card via the v1 volunteer "Mark as duplicate" flow.
   */
  async archiveAsDuplicate(): Promise<void> {
    await this.moreMenuButton.click();
    await this.markDuplicateAction.click();
    await expect(this.duplicateConfirmDialog).toBeVisible({ timeout: 10_000 });
    await this.duplicateConfirmAccept.click();
    await expect(this.root).toBeHidden({ timeout: 15_000 });
  }

  /**
   * Handles the native browser window.confirm() dialog in AnimalDetailView (admin-only physical delete).
   */
  async deleteAndConfirm(): Promise<void> {
    this.page.once('dialog', async (dialog) => {
      await dialog.accept();
    });
    await this.deleteButton.click();
    await expect(this.root).toBeHidden({ timeout: 15_000 });
  }

  async deleteAndDismiss(): Promise<void> {
    this.page.once('dialog', async (dialog) => {
      await dialog.dismiss();
    });
    await this.deleteButton.click();
    await expect(this.root).toBeVisible();
  }
}
