import { expect, test } from '../fixtures/base.fixture';
import { ensureEmulatorUser, seedEmulatorAnimal } from '../helpers/emulatorSeed';
import { createUniqueTestSuffix } from '../helpers/testData';

/**
 * Isolated multi-volunteer session test covering:
 * - Sterilization status creation & badge rendering
 * - Legacy "sterilized" tag inference
 * - Composite Name (email) volunteer search & My Pets toggle
 * - 4-way sterilization filtering & Volunteer A-Z / Z-A sorting
 * - Bidirectional sync across Animals List, URL reload, and Map markers + Collapsible Sorted Results Sheet
 * - Pending user blind-drop hiding of volunteer/sterilization/sort/map-sheet controls
 */
test.use({ storageState: { cookies: [], origins: [] } });

test.describe('Volunteer Search, Sorting & Sterilization Filter Sync (List <-> Map)', () => {
  test('filters by volunteer Name (email), My Pets, sterilization (including legacy), sorts A-Z/Z-A, and syncs List <-> Map + URL', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const emailSuffix = suffix.toLowerCase();
    const password = 'PawGuardSync!2026';
    const aliceEmail = `alice-sync-${emailSuffix}@pawguard.test`;
    const zoeEmail = `zoe-sync-${emailSuffix}@pawguard.test`;

    const alice = await ensureEmulatorUser({
      email: aliceEmail,
      password,
      displayName: 'Alice Rescuer',
      role: 'volunteer',
      status: 'approved'
    });
    const zoe = await ensureEmulatorUser({
      email: zoeEmail,
      password,
      displayName: 'Zoe Helper',
      role: 'volunteer',
      status: 'approved'
    });

    const petAliceLegacyId = `sync_alice_legacy_${suffix}`;
    const petAliceUnknownId = `sync_alice_unknown_${suffix}`;
    const petZoeNotSterilId = `sync_zoe_notsteril_${suffix}`;

    const petAliceLegacyName = `SyncLegacySteril-${suffix}`;
    const petAliceUnknownName = `SyncUnknownCat-${suffix}`;
    const petZoeNotSterilName = `SyncUnsterilDog-${suffix}`;

    // Legacy pet with NO sterilizationStatus field, only "sterilized" tag -> must infer sterilized
    await seedEmulatorAnimal({
      id: petAliceLegacyId,
      name: petAliceLegacyName,
      species: 'DOG',
      tags: ['sterilized', 'friendly'],
      latitude: 50.4505,
      longitude: 30.5235,
      locationLabel: 'Podil Sync St',
      createdByUid: alice.uid,
      createdByName: 'Alice Rescuer',
      createdByEmail: aliceEmail,
      timestampOffsetMs: 9000
    });

    await seedEmulatorAnimal({
      id: petAliceUnknownId,
      name: petAliceUnknownName,
      species: 'CAT',
      sterilizationStatus: 'unknown',
      tags: ['shy'],
      latitude: 50.454,
      longitude: 30.528,
      locationLabel: 'Obolon Sync Ave',
      createdByUid: alice.uid,
      createdByName: 'Alice Rescuer',
      createdByEmail: aliceEmail,
      timestampOffsetMs: 7000
    });

    await seedEmulatorAnimal({
      id: petZoeNotSterilId,
      name: petZoeNotSterilName,
      species: 'DOG',
      sterilizationStatus: 'not_sterilized',
      tags: ['collar'],
      latitude: 50.445,
      longitude: 30.518,
      locationLabel: 'Pechersk Sync Sq',
      createdByUid: zoe.uid,
      createdByName: 'Zoe Helper',
      createdByEmail: zoeEmail,
      timestampOffsetMs: 5000
    });

    // 1. Sign in as Alice
    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail(aliceEmail, password);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTab();

    // Verify seeded cards appear with Name (email) attribution & inferred sterilization badge
    await expect(page.getByTestId(`animal_card_${petAliceLegacyId}`)).toBeVisible({
      timeout: 20_000
    });
    await expect(page.getByTestId(`animal_card_volunteer_${petAliceLegacyId}`)).toContainText(
      `Alice Rescuer (${aliceEmail})`
    );
    await expect(
      page
        .getByTestId(`animal_card_${petAliceLegacyId}`)
        .getByTestId('sterilization_badge_sterilized')
    ).toBeVisible();

    // 2. Create a new pet with explicit "Not Sterilized" status via editor selector
    const createdPetName = `SyncCreatedPet-${suffix}`;
    await pages.dashboard.openCreateAnimalFromList();
    await pages.petEditor.expectVisible();
    await pages.petEditor.fillForm({
      name: createdPetName,
      species: 'CAT',
      locationLabel: 'Kyiv Sync Clinic'
    });
    await page.getByTestId('editor_sterilization_not_sterilized').click();
    await pages.petEditor.save();
    await pages.petDetail.expectVisible(createdPetName);
    await expect(
      page.getByTestId('animal_detail_view').getByTestId('sterilization_badge_not_sterilized')
    ).toBeVisible();
    await expect(page.getByTestId('detail_volunteer_attribution')).toContainText(
      `Alice Rescuer (${aliceEmail})`
    );
    await pages.petDetail.goBack();

    // 3. Search & select Zoe via composite Name (email) volunteer picker
    await pages.dashboard.expandListFilters();
    await page.getByTestId('volunteer_filter_button').click();
    await expect(page.getByTestId('volunteer_picker_popover')).toBeVisible();
    await page.getByTestId('volunteer_search_input').fill(zoeEmail);
    const zoeOption = page.getByTestId(`volunteer_option_${zoe.uid}`);
    await expect(zoeOption).toContainText(`Zoe Helper (${zoeEmail})`);
    await zoeOption.click();

    await expect(page.getByTestId(`animal_card_${petZoeNotSterilId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petAliceLegacyId}`)).toHaveCount(0);
    await expect(page.getByTestId('filter_results_count')).toContainText('Showing 1 of');

    // 4. Switch to Map tab -> exact filter persists & Collapsible Sorted Results Sheet matches
    await pages.dashboard.openMapTab();
    await expect(page.getByTestId('filter_results_count')).toContainText('Showing 1 of');
    await expect(page.getByTestId('map_results_sheet')).toBeVisible();
    await page.getByTestId('map_results_sheet_toggle').click();
    await expect(page.getByTestId(`map_result_item_${petZoeNotSterilId}`)).toBeVisible();
    await expect(page.getByTestId(`map_result_item_${petAliceLegacyId}`)).toHaveCount(0);

    // Tap row in sorted results sheet -> pans & opens map_preview_card
    await page.getByTestId(`map_result_item_${petZoeNotSterilId}`).click();
    await expect(page.getByTestId('map_preview_card')).toBeVisible();
    await expect(page.getByTestId('map_preview_card')).toContainText(petZoeNotSterilName);
    await expect(
      page.getByTestId('map_preview_card').getByTestId('sterilization_badge_not_sterilized')
    ).toBeVisible();

    // 5. Switch back to List, test My Pets + Sterilized (matches legacy tag record!)
    await pages.dashboard.openAnimalsTab();
    await pages.dashboard.expandListFilters();
    await page.getByTestId('my_pets_filter_chip').click();
    await page.getByTestId('sterilization_filter_sterilized').click();
    await expect(page.getByTestId(`animal_card_${petAliceLegacyId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petAliceUnknownId}`)).toHaveCount(0);
    await expect(page.getByTestId(`animal_card_${petZoeNotSterilId}`)).toHaveCount(0);

    // Switch sterilization filter to Unknown -> only Alice's unknown pet remains
    await page.getByTestId('sterilization_filter_unknown').click();
    await expect(page.getByTestId(`animal_card_${petAliceUnknownId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petAliceLegacyId}`)).toHaveCount(0);

    // 6. Reset filters, narrow to this test suffix, and verify Volunteer A-Z vs Z-A sort + URL reload sync
    await page.getByTestId('clear_filters_button').click();
    await pages.dashboard.searchAnimals(suffix);
    await page.getByTestId('sort_select').selectOption('volunteer_desc');

    // Reload page -> URL query params restore search & volunteer_desc sort
    await page.reload();
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTab();
    await pages.dashboard.expandListFilters();
    await expect(page.getByTestId('sort_select')).toHaveValue('volunteer_desc');
    await expect(page.getByTestId(`animal_card_${petZoeNotSterilId}`)).toBeVisible({ timeout: 15_000 });

    const descOrderIds = await page
      .locator('[data-testid^="animal_card_sync_"]')
      .evaluateAll((els) => els.map((el) => el.getAttribute('data-testid')));
    expect(descOrderIds[0]).toBe(`animal_card_${petZoeNotSterilId}`);

    // Switch to Map -> Collapsible Sorted Results Sheet reflects exact Volunteer Z-A order
    await pages.dashboard.openMapTab();
    await page.getByTestId('map_results_sheet_toggle').click();
    const mapDescIds = await page
      .locator('[data-testid^="map_result_item_sync_"]')
      .evaluateAll((els) => els.map((el) => el.getAttribute('data-testid')));
    expect(mapDescIds[0]).toBe(`map_result_item_${petZoeNotSterilId}`);

    // Change sort to Volunteer A-Z directly from Map -> Alice's records come first
    await pages.dashboard.expandMapFilters();
    await page.getByTestId('sort_select').selectOption('volunteer_asc');
    const mapAscIds = await page
      .locator('[data-testid^="map_result_item_sync_"]')
      .evaluateAll((els) => els.map((el) => el.getAttribute('data-testid')));
    expect(mapAscIds[0]).toContain('map_result_item_sync_alice_');

    // 7. Trigger empty filter result on Map -> Reset CTA clears everything
    await page.getByTestId('map_search_input').fill(`NoPetMatches_${suffix}`);
    await expect(page.getByTestId('map_empty_filter_banner')).toBeVisible();
    await page.getByTestId('map_reset_filters_button').click();
    await expect(page.getByTestId('map_empty_filter_banner')).toHaveCount(0);
    await expect(page.getByTestId('map_results_sheet')).toBeVisible();
  });

  test('pending volunteer blind-drop hides volunteer picker, sterilization filters, sort selector, and map results sheet', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const pendingEmail = `pending-filter-${suffix}@pawguard.test`;
    const password = 'PawGuardPending!2026';

    await ensureEmulatorUser({
      email: pendingEmail,
      password,
      displayName: 'Pending Observer',
      role: 'volunteer',
      status: 'pending'
    });

    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail(pendingEmail, password);
    await pages.dashboard.waitUntilAuthenticated();

    await pages.dashboard.openAnimalsTabAsPending();
    await expect(page.getByTestId('volunteer_filter_button')).toHaveCount(0);
    await expect(page.getByTestId('my_pets_filter_chip')).toHaveCount(0);
    await expect(page.getByTestId('sterilization_filter_sterilized')).toHaveCount(0);
    await expect(page.getByTestId('sort_select')).toHaveCount(0);

    await pages.dashboard.openMapTab();
    await expect(page.getByTestId('volunteer_filter_button')).toHaveCount(0);
    await expect(page.getByTestId('sterilization_filter_sterilized')).toHaveCount(0);
    await expect(page.getByTestId('map_results_sheet')).toHaveCount(0);
  });
});
