import { test, expect } from '../fixtures/base.fixture';
import { createUniqueTestSuffix } from '../helpers/testData';

test.describe('PawGuard PWA — Offline Mode & Sync Resilience @offline', () => {
  test('displays offline indicators, queues a pet creation while offline, and syncs cleanly to Firestore Emulator upon reconnect', async ({
    page,
    context,
    pages
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const offlinePetName = `OfflinePup-${suffix}`;
    const offlineLocation = `Offline Park ${suffix.slice(-4)}`;
    const isIphoneProject = testInfo.project.name === 'iPhone 14 (WebKit)';

    if (isIphoneProject) {
      await page.setViewportSize({ width: 390, height: 844 });
      await page.addInitScript(() => {
        Object.defineProperty(navigator, 'standalone', {
          configurable: true,
          value: true
        });
      });
    }

    await pages.dashboard.goto('/');
    await pages.dashboard.waitUntilAuthenticated();
    await expect(pages.dashboard.syncStatusPill).toHaveCount(1);
    await expect(pages.dashboard.syncStatusPill).toContainText('Synced', { timeout: 15_000 });
    if (isIphoneProject) {
      expect(
        await page.evaluate(
          () => (navigator as Navigator & { standalone?: boolean }).standalone === true
        )
      ).toBe(true);
    }

    await pages.dashboard.topBarLanguageUkButton.click();
    await expect(pages.dashboard.syncStatusPill).toContainText('Синхронізовано');
    const assertHeaderLayout = async () => {
      const headerMetrics = await page.evaluate(() => {
        const pill = document.querySelector('[data-testid="sync_status_pill"]')?.getBoundingClientRect();
        const title = document.querySelector('[data-testid="topbar_app_title"]')?.getBoundingClientRect();
        const language = document.querySelector('[data-testid="topbar_language_switcher"]')?.getBoundingClientRect();
        const logout = document.querySelector('[data-testid="topbar_logout_button"]')?.getBoundingClientRect();
        const animalsTab = document.querySelector('[data-testid="nav_tab_animals"]')?.getBoundingClientRect();
        return {
          pillLeft: pill?.left ?? -1,
          pillRight: pill?.right ?? 0,
          pillWidth: pill?.width ?? 0,
          titleLeft: title?.left ?? -1,
          titleRight: title?.right ?? 0,
          languageRight: language?.right ?? 0,
          logoutLeft: logout?.left ?? 0,
          logoutRight: logout?.right ?? 0,
          animalsTabHeight: animalsTab?.height ?? 0,
          viewportWidth: window.innerWidth,
          viewportHeight: window.innerHeight,
          scrollWidth: document.documentElement.scrollWidth
        };
      });
      expect(headerMetrics.pillWidth).toBeGreaterThan(0);
      expect(headerMetrics.titleLeft).toBeGreaterThanOrEqual(0);
      expect(headerMetrics.titleRight).toBeLessThanOrEqual(headerMetrics.pillLeft);
      expect(headerMetrics.languageRight).toBeLessThanOrEqual(headerMetrics.pillLeft);
      expect(headerMetrics.pillRight).toBeLessThanOrEqual(headerMetrics.logoutLeft);
      expect(headerMetrics.logoutRight).toBeLessThanOrEqual(headerMetrics.viewportWidth);
      expect(headerMetrics.animalsTabHeight).toBeGreaterThanOrEqual(48);
      expect(headerMetrics.scrollWidth).toBeLessThanOrEqual(headerMetrics.viewportWidth);
      if (isIphoneProject) {
        expect(headerMetrics.viewportWidth).toBe(390);
        expect(headerMetrics.viewportHeight).toBe(844);
      }
    };
    await assertHeaderLayout();

    if (isIphoneProject) {
      try {
        await context.setOffline(true);
        await expect(pages.dashboard.syncStatusPill).toContainText('Офлайн');
        expect(
          await page.evaluate(
            () => (navigator as Navigator & { standalone?: boolean }).standalone === true
          )
        ).toBe(true);
      } finally {
        await context.setOffline(false);
      }
      await expect(pages.dashboard.syncStatusPill).toContainText('Синхронізовано', {
        timeout: 20_000
      });
    }

    await pages.dashboard.topBarLanguageEnButton.click();
    await expect(pages.dashboard.syncStatusPill).toContainText('Synced');
    await assertHeaderLayout();

    // Start on Map tab so we can verify offline_map_fallback_overlay as well
    await pages.dashboard.openMapTab();

    try {
      // 1. Go offline
      await context.setOffline(true);

      // Verify offline sync pill and map fallback overlay
      await expect(pages.dashboard.syncStatusPill).toContainText('Offline', { timeout: 10_000 });
      await expect(pages.dashboard.offlineMapOverlay).toBeVisible({ timeout: 10_000 });

      // 2. Queue a new pet record while completely offline
      await pages.dashboard.openCreateAnimalFromList();
      await pages.petEditor.fillForm({
        name: offlinePetName,
        species: 'CAT',
        sex: 'FEMALE',
        status: 'ON_STREET',
        age: '6 months',
        locationLabel: offlineLocation,
        healthNotes: 'Logged offline in basement shelter without cellular signal.'
      });
      await pages.petEditor.save();

      // Local IndexedDB cache serves the queued record immediately
      await pages.petDetail.expectVisible(offlinePetName);
      await pages.petDetail.goBack();

      // Pending writes warning banner appears while mutation awaits reconnect
      await expect(pages.dashboard.pendingWritesBanner).toBeVisible({ timeout: 15_000 });
      await expect(pages.dashboard.syncStatusPill).toContainText('Offline');
      await pages.dashboard.searchAnimals(offlinePetName);
      await expect(pages.dashboard.animalCardByName(offlinePetName)).toBeVisible({
        timeout: 15_000
      });

      // 3. Restore network connectivity and verify queued write flushes to Firestore Emulator
      await context.setOffline(false);

      await expect(pages.dashboard.pendingWritesBanner).toBeHidden({ timeout: 20_000 });
      await expect(pages.dashboard.syncStatusPill).toContainText('Synced', { timeout: 20_000 });
    } finally {
      await context.setOffline(false);
    }

    // 4. Reload full page to confirm the previously offline-queued write persisted on the server
    await page.reload({ waitUntil: 'domcontentloaded' });
    await pages.dashboard.waitUntilAuthenticated();
    await expect(pages.dashboard.syncStatusPill).toContainText('Synced', { timeout: 15_000 });
    await pages.dashboard.openAnimalsTab();
    await pages.dashboard.searchAnimals(offlinePetName);
    const syncedCard = pages.dashboard.animalCardByName(offlinePetName);
    await expect(syncedCard).toBeVisible({ timeout: 15_000 });

    // 5. Open detail and clean up test record via v1 volunteer soft-archive
    await syncedCard.click();
    await pages.petDetail.expectVisible(offlinePetName);
    await expect(pages.petDetail.root).toContainText(offlineLocation);
    await pages.petDetail.archiveAsDuplicate();
    await pages.dashboard.searchAnimals(offlinePetName);
    await expect(pages.dashboard.emptyState).toBeVisible({ timeout: 15_000 });
  });
});
