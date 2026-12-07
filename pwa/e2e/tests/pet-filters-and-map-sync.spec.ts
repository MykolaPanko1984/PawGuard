import { expect, test } from '../fixtures/base.fixture';
import { ensureEmulatorUser, seedEmulatorAnimal } from '../helpers/emulatorSeed';
import { createUniqueTestSuffix } from '../helpers/testData';

/**
 * Full QA Specification E2E Suite (Part 2):
 * Covers VOL-01..05, SRT-01..03, STR-01..03, SYN-01..05, and SEC-FILT-01
 * against live local Firebase Auth & Firestore emulators.
 */
test.use({ storageState: { cookies: [], origins: [] } });

test.describe('QA Spec Part 2: Volunteer Homonyms, Sorting, Sterilization & Map Sync', () => {
  test('VOL-01..05 & SRT-01..03: homonym disambiguation, missing-name/legacy fallback, partial @ukr.net search, My Pets, combined sort + filter, and live map sheet reorder without tile reload', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo).toLowerCase();
    const password = 'PawGuardHomonym!2026';

    // Exact 4-volunteer + legacy dataset from QA Spec PDF (Pages 5 & 10)
    const ivan1Email = `ivan.koval.${suffix}@gmail.com`;
    const ivan2Email = `ivan.second.${suffix}@ukr.net`;
    const noNameEmail = `noname.vol.${suffix}@gmail.com`;
    const annaEmail = `anna.b.${suffix}@gmail.com`;

    const ivan1 = await ensureEmulatorUser({
      email: ivan1Email,
      password,
      displayName: 'Ivan Petrenko',
      role: 'volunteer',
      status: 'approved'
    });
    const ivan2 = await ensureEmulatorUser({
      email: ivan2Email,
      password,
      displayName: 'Ivan Petrenko',
      role: 'volunteer',
      status: 'approved'
    });
    const noNameVol = await ensureEmulatorUser({
      email: noNameEmail,
      password,
      displayName: '',
      role: 'volunteer',
      status: 'approved'
    });
    const anna = await ensureEmulatorUser({
      email: annaEmail,
      password,
      displayName: 'Anna Boyko',
      role: 'volunteer',
      status: 'approved'
    });

    const petIvan1Id = `qa_ivan1_${suffix}`;
    const petIvan2Id = `qa_ivan2_${suffix}`;
    const petNoNameId = `qa_noname_${suffix}`;
    const petAnnaId = `qa_anna_${suffix}`;
    const petLegacyNoAuthorId = `qa_legacy_${suffix}`;

    await seedEmulatorAnimal({
      id: petIvan1Id,
      name: `HomonymRex-${suffix}`,
      species: 'DOG',
      sterilizationStatus: 'sterilized',
      latitude: 50.451,
      longitude: 30.521,
      locationLabel: 'Podil Homonym',
      createdByUid: ivan1.uid,
      createdByName: 'Ivan Petrenko',
      createdByEmail: ivan1Email,
      timestampOffsetMs: 10_000
    });
    await seedEmulatorAnimal({
      id: petIvan2Id,
      name: `HomonymBim-${suffix}`,
      species: 'DOG',
      sterilizationStatus: 'not_sterilized',
      latitude: 50.456,
      longitude: 30.529,
      locationLabel: 'Obolon Homonym',
      createdByUid: ivan2.uid,
      createdByName: 'Ivan Petrenko',
      createdByEmail: ivan2Email,
      timestampOffsetMs: 9_000
    });
    await seedEmulatorAnimal({
      id: petNoNameId,
      name: `NoNameCat-${suffix}`,
      species: 'CAT',
      sterilizationStatus: 'sterilized',
      latitude: 50.443,
      longitude: 30.515,
      locationLabel: 'Pechersk Fallback',
      createdByUid: noNameVol.uid,
      createdByName: '',
      createdByEmail: noNameEmail,
      timestampOffsetMs: 8_000
    });
    await seedEmulatorAnimal({
      id: petAnnaId,
      name: `AnnaPup-${suffix}`,
      species: 'DOG',
      sterilizationStatus: 'sterilized',
      latitude: 50.461,
      longitude: 30.533,
      locationLabel: 'Lukianivka',
      createdByUid: anna.uid,
      createdByName: 'Anna Boyko',
      createdByEmail: annaEmail,
      timestampOffsetMs: 7_000
    });
    // Legacy record lacking both author name & email, and missing sterilizationStatus
    await seedEmulatorAnimal({
      id: petLegacyNoAuthorId,
      name: `LegacyStray-${suffix}`,
      species: 'CAT',
      latitude: 50.439,
      longitude: 30.511,
      locationLabel: 'Legacy Yard',
      createdByUid: 'legacy_uid_missing',
      createdByName: '',
      createdByEmail: '',
      timestampOffsetMs: 6_000
    });

    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail(ivan1Email, password);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTab();

    // Scope search to this isolated test's suffix so unrelated emulator records don't interfere
    await pages.dashboard.searchAnimals(suffix);
    await expect(page.getByTestId(`animal_card_${petIvan1Id}`)).toBeVisible({ timeout: 20_000 });
    await expect(page.getByTestId(`animal_card_${petIvan2Id}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petNoNameId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petAnnaId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petLegacyNoAuthorId}`)).toBeVisible();

    // VOL-01: Composite Name (email) format on cards
    await expect(page.getByTestId(`animal_card_volunteer_${petIvan1Id}`)).toContainText(
      `Ivan Petrenko (${ivan1Email})`
    );

    // VOL-03: Missing displayName displays email only (no empty parens), legacy missing metadata displays fallback cleanly
    await expect(page.getByTestId(`animal_card_volunteer_${petNoNameId}`)).toContainText(noNameEmail);
    await expect(page.getByTestId(`animal_card_volunteer_${petNoNameId}`)).not.toContainText(
      `(${noNameEmail})`
    );
    await expect(page.getByTestId(`animal_card_volunteer_${petLegacyNoAuthorId}`)).toBeVisible();

    // VOL-02: Homonym Disambiguation — select first Ivan Petrenko by uid, exclude second Ivan Petrenko
    await pages.dashboard.expandListFilters();
    await page.getByTestId('volunteer_filter_button').click();
    await expect(page.getByTestId('volunteer_picker_popover')).toBeVisible();
    await page.getByTestId('volunteer_search_input').fill('ivan petrenko');
    await expect(page.getByTestId(`volunteer_option_${ivan1.uid}`)).toContainText(
      `Ivan Petrenko (${ivan1Email})`
    );
    await expect(page.getByTestId(`volunteer_option_${ivan2.uid}`)).toContainText(
      `Ivan Petrenko (${ivan2Email})`
    );
    await page.getByTestId(`volunteer_option_${ivan1.uid}`).click();

    await expect(page.getByTestId(`animal_card_${petIvan1Id}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petIvan2Id}`)).toHaveCount(0);
    await expect(page.getByTestId(`animal_card_${petAnnaId}`)).toHaveCount(0);

    // VOL-04: Case-insensitive partial email domain search (@UKR.NET matches ivan2)
    await page.getByTestId('volunteer_filter_button').click();
    await page.getByTestId('volunteer_search_input').fill('@UKR.NET');
    await expect(page.getByTestId(`volunteer_option_${ivan2.uid}`)).toBeVisible();
    await expect(page.getByTestId(`volunteer_option_${ivan1.uid}`)).toHaveCount(0);
    await page.getByTestId(`volunteer_option_${ivan2.uid}`).click();
    await expect(page.getByTestId(`animal_card_${petIvan2Id}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petIvan1Id}`)).toHaveCount(0);

    // VOL-05: Quick "My Pets" toggle filters both List & Map down to current user's auth.uid (ivan1)
    await page.getByTestId('my_pets_filter_chip').click();
    await expect(page.getByTestId(`animal_card_${petIvan1Id}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petIvan2Id}`)).toHaveCount(0);
    await pages.dashboard.openMapTab();
    await expect(page.getByTestId(`map_pin_${petIvan1Id}`)).toBeVisible();
    await expect(page.getByTestId(`map_pin_${petIvan2Id}`)).toHaveCount(0);

    // Clear My Pets while keeping suffix search so we test SRT-01 & SRT-02 across all 5 seeded records
    await pages.dashboard.openAnimalsTab();
    await pages.dashboard.expandListFilters();
    await page.getByTestId('my_pets_filter_chip').click();
    await expect(page.getByTestId(`animal_card_${petAnnaId}`)).toBeVisible();

    // SRT-01 & SRT-02: Combine "Sterilized" filter with Volunteer A-Z / Z-A sorting
    await page.getByTestId('sterilization_filter_sterilized').click();
    await page.getByTestId('sort_select').selectOption('volunteer_asc');

    // Only sterilized records remain (Anna -> Ivan1 -> noname.vol) in strict A-Z order
    await expect(page.getByTestId(`animal_card_${petIvan2Id}`)).toHaveCount(0);
    await expect(page.getByTestId(`animal_card_${petLegacyNoAuthorId}`)).toHaveCount(0);
    const ascOrder = await page
      .locator(`[data-testid^="animal_card_qa_"]`)
      .evaluateAll((els) => els.map((el) => el.getAttribute('data-testid')));
    expect(ascOrder).toEqual([
      `animal_card_${petAnnaId}`,
      `animal_card_${petIvan1Id}`,
      `animal_card_${petNoNameId}`
    ]);

    await page.getByTestId('sort_select').selectOption('volunteer_desc');
    const descOrder = await page
      .locator(`[data-testid^="animal_card_qa_"]`)
      .evaluateAll((els) => els.map((el) => el.getAttribute('data-testid')));
    expect(descOrder).toEqual([
      `animal_card_${petNoNameId}`,
      `animal_card_${petIvan1Id}`,
      `animal_card_${petAnnaId}`
    ]);

    // SRT-03: In Map view, switching sort order immediately reorders synchronized map sheet WITHOUT remounting map tiles
    await pages.dashboard.openMapTab();
    await page.getByTestId('map_results_sheet_toggle').click();
    // Stamp the existing Leaflet tile pane DOM element to verify it is NOT torn down/remounted
    await page.evaluate(() => {
      const pane = document.querySelector('.leaflet-tile-pane');
      if (pane) pane.setAttribute('data-qa-tile-pane-id', 'persistent-map-instance');
    });

    const mapDescBefore = await page
      .locator(`[data-testid^="map_result_item_qa_"]`)
      .evaluateAll((els) => els.map((el) => el.getAttribute('data-testid')));
    expect(mapDescBefore).toEqual([
      `map_result_item_${petNoNameId}`,
      `map_result_item_${petIvan1Id}`,
      `map_result_item_${petAnnaId}`
    ]);

    await pages.dashboard.expandMapFilters();
    await page.getByTestId('sort_select').selectOption('volunteer_asc');
    const mapAscAfter = await page
      .locator(`[data-testid^="map_result_item_qa_"]`)
      .evaluateAll((els) => els.map((el) => el.getAttribute('data-testid')));
    expect(mapAscAfter).toEqual([
      `map_result_item_${petAnnaId}`,
      `map_result_item_${petIvan1Id}`,
      `map_result_item_${petNoNameId}`
    ]);

    const tilePaneMarker = await page.evaluate(() =>
      document.querySelector('.leaflet-tile-pane')?.getAttribute('data-qa-tile-pane-id')
    );
    expect(tilePaneMarker).toBe('persistent-map-instance');
  });

  test('STR-01..03 & SYN-01..05: sterilization live edit transition, map cluster badge recalculation, List<->Map sync, zero-match reset, and reload persistence', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo).toLowerCase();
    const password = 'PawGuardCluster!2026';
    const volEmail = `cluster-vol-${suffix}@pawguard.test`;

    const vol = await ensureEmulatorUser({
      email: volEmail,
      password,
      displayName: 'Cluster Coordinator',
      role: 'volunteer',
      status: 'approved'
    });

    // Seed 3 co-located pets in a single spatial cluster (identical coords) + 1 far pet so fitBounds stays zoomed out (<15)
    const petSteril1Id = `cl_steril1_${suffix}`;
    const petNotSterilId = `cl_notsteril_${suffix}`;
    const petUnknownId = `cl_unknown_${suffix}`;
    const petFarSterilId = `cl_far_${suffix}`;

    await seedEmulatorAnimal({
      id: petSteril1Id,
      name: `ClusterSteril-${suffix}`,
      species: 'DOG',
      sterilizationStatus: 'sterilized',
      latitude: 50.4501,
      longitude: 30.5234,
      locationLabel: 'Kyiv Center Cluster',
      createdByUid: vol.uid,
      createdByName: 'Cluster Coordinator',
      createdByEmail: volEmail,
      timestampOffsetMs: 9_000
    });
    await seedEmulatorAnimal({
      id: petNotSterilId,
      name: `ClusterNotSteril-${suffix}`,
      species: 'CAT',
      sterilizationStatus: 'not_sterilized',
      latitude: 50.45015,
      longitude: 30.52345,
      locationLabel: 'Kyiv Center Cluster',
      createdByUid: vol.uid,
      createdByName: 'Cluster Coordinator',
      createdByEmail: volEmail,
      timestampOffsetMs: 8_000
    });
    await seedEmulatorAnimal({
      id: petUnknownId,
      name: `ClusterUnknown-${suffix}`,
      species: 'DOG',
      sterilizationStatus: 'unknown',
      latitude: 50.4502,
      longitude: 30.5235,
      locationLabel: 'Kyiv Center Cluster',
      createdByUid: vol.uid,
      createdByName: 'Cluster Coordinator',
      createdByEmail: volEmail,
      timestampOffsetMs: 7_000
    });
    // Far pet in Lviv ensures auto-fit zooms out enough for the 3 Kyiv pets to form a map cluster
    await seedEmulatorAnimal({
      id: petFarSterilId,
      name: `FarSteril-${suffix}`,
      species: 'CAT',
      sterilizationStatus: 'sterilized',
      latitude: 49.8397,
      longitude: 24.0297,
      locationLabel: 'Lviv Shelter',
      createdByUid: vol.uid,
      createdByName: 'Cluster Coordinator',
      createdByEmail: volEmail,
      timestampOffsetMs: 6_000
    });

    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail(volEmail, password);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTab();
    await pages.dashboard.searchAnimals(suffix);

    // STR-01 & STR-02: All -> Sterilized -> Not Sterilized -> Unknown
    await expect(page.getByTestId(`animal_card_${petSteril1Id}`)).toBeVisible({ timeout: 20_000 });
    await expect(page.getByTestId(`animal_card_${petNotSterilId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petUnknownId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petFarSterilId}`)).toBeVisible();

    // Sterilized excludes unknown & not_sterilized
    await pages.dashboard.expandListFilters();
    await page.getByTestId('sterilization_filter_sterilized').click();
    await expect(page.getByTestId(`animal_card_${petSteril1Id}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petFarSterilId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petNotSterilId}`)).toHaveCount(0);
    await expect(page.getByTestId(`animal_card_${petUnknownId}`)).toHaveCount(0);

    // Not Sterilized excludes unknown & sterilized
    await page.getByTestId('sterilization_filter_not_sterilized').click();
    await expect(page.getByTestId(`animal_card_${petNotSterilId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petUnknownId}`)).toHaveCount(0);
    await expect(page.getByTestId(`animal_card_${petSteril1Id}`)).toHaveCount(0);

    // SYN-03: Switch to All on Map -> 3 Kyiv pets cluster into a badge of "3", then filter Sterilized -> cluster drops to single pin (0 clusters, 2 pins total)
    await page.getByTestId('sterilization_filter_all').click();
    await pages.dashboard.openMapTab();
    const clusterBadge = page.getByTestId('map_cluster_marker').first();
    await expect(clusterBadge).toBeVisible({ timeout: 15_000 });
    await expect(clusterBadge).toHaveAttribute('data-cluster-count', '3');

    // Apply Sterilized filter directly in Map view (SYN-02 + SYN-03) -> cluster disappears and only the 2 sterilized pins remain
    await pages.dashboard.expandMapFilters();
    await page.getByTestId('sterilization_filter_sterilized').click();
    await expect(page.getByTestId('map_cluster_marker')).toHaveCount(0);
    await expect(page.getByTestId(`map_pin_${petSteril1Id}`)).toBeVisible();
    await expect(page.getByTestId(`map_pin_${petFarSterilId}`)).toBeVisible();
    await expect(page.getByTestId(`map_pin_${petNotSterilId}`)).toHaveCount(0);

    // Switch back to List (SYN-02) -> exact same 2 sterilized pets persist
    await pages.dashboard.openAnimalsTab();
    await pages.dashboard.expandListFilters();
    await expect(page.getByTestId(`animal_card_${petSteril1Id}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petFarSterilId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petNotSterilId}`)).toHaveCount(0);

    // STR-03: With "Not Sterilized" active, edit ClusterNotSteril to "Sterilized" -> immediately vanishes from Not Sterilized and appears under Sterilized
    await page.getByTestId('sterilization_filter_not_sterilized').click();
    await expect(page.getByTestId(`animal_card_${petNotSterilId}`)).toBeVisible();
    await page.getByTestId(`animal_card_${petNotSterilId}`).click();
    await pages.petDetail.expectVisible(`ClusterNotSteril-${suffix}`);
    await pages.petDetail.openEdit();
    await pages.petEditor.expectVisible();
    await page.getByTestId('editor_sterilization_sterilized').click();
    await pages.petEditor.save();
    await pages.petDetail.expectVisible(`ClusterNotSteril-${suffix}`);
    await pages.petDetail.goBack();

    // Immediately gone from Not Sterilized list!
    await expect(page.getByTestId(`animal_card_${petNotSterilId}`)).toHaveCount(0);
    // Switch to Sterilized -> now appears!
    await pages.dashboard.expandListFilters();
    await page.getByTestId('sterilization_filter_sterilized').click();
    await expect(page.getByTestId(`animal_card_${petNotSterilId}`)).toBeVisible();

    // SYN-05: Activate filters, sort order, and List view (?view=animals), reload -> ALL persist
    await page.getByTestId('sort_select').selectOption('volunteer_desc');
    await page.reload();
    await pages.dashboard.waitUntilAuthenticated();
    await expect(pages.dashboard.animalsSearchInput).toHaveValue(suffix);
    await pages.dashboard.expandListFilters();
    await expect(page.getByTestId('sort_select')).toHaveValue('volunteer_desc');
    await expect(page.getByTestId(`animal_card_${petNotSterilId}`)).toBeVisible();
    await expect(page.getByTestId(`animal_card_${petUnknownId}`)).toHaveCount(0);

    // SYN-04: Zero-match empty state in BOTH List and Map + Reset Filters restores all records
    await pages.dashboard.searchAnimals(`ZeroMatchToken_${suffix}`);
    await expect(pages.dashboard.emptyState).toBeVisible();
    await expect(page.locator('[data-testid^="animal_card_"]')).toHaveCount(0);

    await pages.dashboard.openMapTab();
    await expect(page.getByTestId('map_empty_filter_banner')).toBeVisible();
    await expect(page.locator('.pawguard-pin-icon [data-testid^="map_pin_"]')).toHaveCount(0);
    await page.getByTestId('map_reset_filters_button').click();
    await expect(page.getByTestId('map_empty_filter_banner')).toHaveCount(0);
    await expect(page.getByTestId('map_results_sheet')).toBeVisible();
  });

  test('SEC-FILT-01: pending user sees 0 cards, 0 map markers, hidden volunteer picker, and zero leaked volunteer emails in network traffic', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo).toLowerCase();
    const password = 'PawGuardSecFilt!2026';
    const pendingEmail = `secfilt-pending-${suffix}@pawguard.test`;
    const secretVolEmail = `secfilt-secret-${suffix}@pawguard.test`;

    const owner = await ensureEmulatorUser({
      email: secretVolEmail,
      password,
      displayName: 'Confidential Rescuer',
      role: 'volunteer',
      status: 'approved'
    });
    await ensureEmulatorUser({
      email: pendingEmail,
      password,
      displayName: 'Pending Viewer',
      role: 'volunteer',
      status: 'pending'
    });
    await seedEmulatorAnimal({
      id: `secfilt_pet_${suffix}`,
      name: `ConfidentialPet-${suffix}`,
      sterilizationStatus: 'sterilized',
      createdByUid: owner.uid,
      createdByName: 'Confidential Rescuer',
      createdByEmail: secretVolEmail
    });

    const leakedEmails: string[] = [];
    const onResponse = async (response: { url: () => string; text: () => Promise<string> }) => {
      const url = response.url();
      if (!url.includes('127.0.0.1:8085') && !url.includes('firestore.googleapis.com')) return;
      try {
        const text = await response.text();
        if (text.includes(secretVolEmail) || text.includes(`ConfidentialPet-${suffix}`)) {
          leakedEmails.push(url);
        }
      } catch {
        // Ignore streaming cancellations
      }
    };
    page.on('response', onResponse);

    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail(pendingEmail, password);
    await pages.dashboard.waitUntilAuthenticated();

    await pages.dashboard.openAnimalsTabAsPending();
    await expect(page.locator('[data-testid^="animal_card_"]')).toHaveCount(0);
    await expect(page.getByTestId('volunteer_filter_button')).toHaveCount(0);
    await expect(page.getByTestId('sterilization_filter_sterilized')).toHaveCount(0);

    await pages.dashboard.openMapTab();
    await expect(page.locator('.pawguard-pin-icon [data-testid^="map_pin_"]')).toHaveCount(0);
    await expect(page.getByTestId('map_cluster_marker')).toHaveCount(0);
    await expect(page.getByTestId('volunteer_filter_button')).toHaveCount(0);
    await expect(page.getByTestId('map_results_sheet')).toHaveCount(0);

    expect(leakedEmails).toEqual([]);
    page.off('response', onResponse);
  });
});
