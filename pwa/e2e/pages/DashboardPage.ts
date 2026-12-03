import { expect, Locator, Page } from '@playwright/test';
import { BasePage } from './BasePage';

export class DashboardPage extends BasePage {
  readonly appTitle: Locator;
  readonly syncStatusPill: Locator;
  readonly pendingWritesBanner: Locator;
  readonly offlineMapOverlay: Locator;
  readonly mapTab: Locator;
  readonly animalsTab: Locator;
  readonly adminTab: Locator;
  readonly alertsTab: Locator;
  readonly mapCanvas: Locator;
  readonly mapAddAnimalFab: Locator;
  readonly listAddAnimalFab: Locator;
  readonly animalsSearchInput: Locator;
  readonly mapSearchInput: Locator;
  readonly clearFiltersButton: Locator;
  readonly urgentFilterChip: Locator;
  readonly emptyState: Locator;

  constructor(page: Page) {
    super(page);
    this.appTitle = this.byTestId('topbar_app_title');
    this.syncStatusPill = this.byTestId('sync_status_pill');
    this.pendingWritesBanner = this.byTestId('pending_writes_warning_banner');
    this.offlineMapOverlay = this.byTestId('offline_map_fallback_overlay');
    this.mapTab = this.byTestId('nav_tab_map');
    this.animalsTab = this.byTestId('nav_tab_animals');
    this.adminTab = this.byTestId('nav_tab_admin');
    this.alertsTab = this.byTestId('nav_tab_alerts');
    this.mapCanvas = this.byTestId('rescue_map_canvas');
    this.mapAddAnimalFab = this.byTestId('map_add_animal_fab');
    this.listAddAnimalFab = this.byTestId('list_add_animal_fab');
    this.animalsSearchInput = this.byTestId('animals_search_input');
    this.mapSearchInput = this.byTestId('map_search_input');
    this.clearFiltersButton = this.byTestId('clear_filters_button');
    this.urgentFilterChip = this.byTestId('urgent_filter_chip');
    this.emptyState = this.byTestId('animals_empty_state');
  }

  async waitUntilAuthenticated(): Promise<void> {
    await expect(this.appTitle).toBeVisible({ timeout: 20_000 });
    await expect(this.animalsTab).toBeVisible();
  }

  async openMapTab(): Promise<void> {
    await this.mapTab.click();
    await expect(this.mapCanvas).toBeVisible();
  }

  async openAnimalsTab(): Promise<void> {
    await this.animalsTab.click();
    await expect(this.animalsSearchInput).toBeVisible();
  }

  async openAlertsProfileTab(): Promise<void> {
    await this.alertsTab.click();
  }

  async openCreateAnimalFromList(): Promise<void> {
    await this.openAnimalsTab();
    await expect(this.listAddAnimalFab).toBeVisible({ timeout: 15_000 });
    await this.listAddAnimalFab.click();
  }

  async openCreateAnimalFromMap(): Promise<void> {
    await this.openMapTab();
    await expect(this.mapAddAnimalFab).toBeVisible({ timeout: 15_000 });
    await this.mapAddAnimalFab.click();
  }

  async searchAnimals(query: string): Promise<void> {
    await this.animalsSearchInput.fill(query);
  }

  animalCardById(id: string): Locator {
    return this.byTestId(`animal_card_${id}`);
  }

  animalCardByName(name: string): Locator {
    return this.page.locator('[data-testid^="animal_card_"]', { hasText: name });
  }
}
