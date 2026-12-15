import { expect, Locator, Page } from '@playwright/test';
import { BasePage } from './BasePage';

export class DashboardPage extends BasePage {
  readonly appTitle: Locator;
  readonly syncStatusPill: Locator;
  readonly topBarLogoutButton: Locator;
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
  readonly mapFiltersToggleButton: Locator;
  readonly listFiltersToggleButton: Locator;
  readonly topBarLanguageEnButton: Locator;
  readonly topBarLanguageUkButton: Locator;
  readonly clearFiltersButton: Locator;
  readonly urgentFilterChip: Locator;
  readonly unverifiedFilterChip: Locator;
  readonly unverifiedSubmissionBadges: Locator;
  readonly pendingAnimalsEmptyState: Locator;
  readonly pendingApprovalBanner: Locator;
  readonly pendingSubmitPetCta: Locator;
  readonly welcomeVerificationModal: Locator;
  readonly welcomeVerificationEmail: Locator;
  readonly welcomeVerificationStatusPill: Locator;
  readonly welcomeVerificationDismissButton: Locator;
  readonly emptyState: Locator;

  constructor(page: Page) {
    super(page);
    this.appTitle = this.byTestId('topbar_app_title');
    this.syncStatusPill = this.byTestId('sync_status_pill');
    this.topBarLogoutButton = this.byTestId('topbar_logout_button');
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
    this.mapFiltersToggleButton = this.byTestId('map_filters_toggle_btn');
    this.listFiltersToggleButton = this.byTestId('list_filters_toggle_btn');
    this.topBarLanguageEnButton = this.byTestId('topbar_language_en_button');
    this.topBarLanguageUkButton = this.byTestId('topbar_language_uk_button');
    this.clearFiltersButton = this.byTestId('clear_filters_button');
    this.urgentFilterChip = this.byTestId('urgent_filter_chip');
    this.unverifiedFilterChip = this.byTestId('unverified_filter_chip');
    this.unverifiedSubmissionBadges = this.byTestId('unverified_submission_badge');
    this.pendingAnimalsEmptyState = this.byTestId('pending_animals_empty_state');
    this.pendingApprovalBanner = this.byTestId('pending_approval_banner');
    this.pendingSubmitPetCta = this.byTestId('pending_submit_pet_cta');
    this.welcomeVerificationModal = this.byTestId('welcome_verification_modal');
    this.welcomeVerificationEmail = this.byTestId('welcome_verification_email');
    this.welcomeVerificationStatusPill = this.byTestId('welcome_verification_status_pill');
    this.welcomeVerificationDismissButton = this.byTestId('welcome_verification_dismiss_button');
    this.emptyState = this.byTestId('animals_empty_state');
  }

  async waitUntilAuthenticated(): Promise<void> {
    await expect(this.appTitle).toBeVisible({ timeout: 20_000 });
    await expect(this.animalsTab).toBeVisible();
  }

  async dismissWelcomeVerificationModal(expectedEmail?: string): Promise<void> {
    await expect(this.welcomeVerificationModal).toBeVisible({ timeout: 15_000 });
    if (expectedEmail) {
      await expect(this.welcomeVerificationEmail).toHaveText(expectedEmail.toLowerCase(), {
        ignoreCase: true
      });
    }
    await this.welcomeVerificationDismissButton.click();
    await expect(this.welcomeVerificationModal).toBeHidden({ timeout: 10_000 });
  }

  async openMapTab(): Promise<void> {
    await this.mapTab.click();
    await expect(this.mapCanvas).toBeVisible();
  }

  async expandMapFilters(): Promise<void> {
    const expanded = await this.mapFiltersToggleButton.getAttribute('aria-expanded');
    if (expanded !== 'true') {
      await this.mapFiltersToggleButton.click();
    }
    await expect(this.byTestId('map_filters_panel')).toBeVisible();
  }


  async expandListFilters(): Promise<void> {
    const expanded = await this.listFiltersToggleButton.getAttribute('aria-expanded');
    if (expanded !== 'true') {
      await this.listFiltersToggleButton.click();
    }
    await expect(this.byTestId('list_filters_panel')).toBeVisible();
  }
  async openAnimalsTab(): Promise<void> {
    await this.animalsTab.click();
    await expect(this.animalsSearchInput).toBeVisible({ timeout: 15_000 });
  }

  async openAnimalsTabAsPending(): Promise<void> {
    await this.animalsTab.click();
    await expect(this.pendingAnimalsEmptyState).toBeVisible({ timeout: 15_000 });
  }

  async openAdminTab(): Promise<void> {
    await expect(this.adminTab).toBeVisible({ timeout: 15_000 });
    await this.adminTab.click();
  }

  async openAlertsProfileTab(): Promise<void> {
    await this.alertsTab.click();
  }

  async logoutFromTopBar(): Promise<void> {
    await expect(this.topBarLogoutButton).toBeVisible({ timeout: 15_000 });
    await this.topBarLogoutButton.click();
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
