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
   * Handles the native browser window.confirm() dialog in AnimalDetailView.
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
