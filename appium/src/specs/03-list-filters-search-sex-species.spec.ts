import { strict as assert } from 'node:assert';
import { animalsListPage } from '../pages/AnimalsListPage.js';
import { authPage } from '../pages/AuthPage.js';
import { navigationShell } from '../pages/NavigationShell.js';
import { SEEDED_ANIMALS } from '../support/selectors.js';

describe('PawGuard Android — List Search, Sex & Species Filters', () => {
  it('filters seeded animals accurately by search query, species chip, and sex chip, then resets cleanly', async () => {
    await authPage.signInWithEmulatorAccount();
    await navigationShell.waitForShell();

    await navigationShell.openTab('animals');
    await animalsListPage.waitForLoaded();
    await animalsListPage.resetFiltersIfVisible();

    // Confirm seeded baseline records are present before filtering
    await animalsListPage.waitForAnimalCardById(SEEDED_ANIMALS.maleDog.id, 20000);
    await animalsListPage.waitForAnimalCardById(SEEDED_ANIMALS.femaleCat.id, 20000);

    // 1. Filter by species = CAT -> Luna Appium visible, Rex Appium hidden
    await animalsListPage.selectSpeciesFilter('cat');
    await animalsListPage.waitForAnimalCardById(SEEDED_ANIMALS.femaleCat.id, 10000);
    await animalsListPage.waitForAnimalCardHiddenById(SEEDED_ANIMALS.maleDog.id, 5000);
    assert.equal(
      await animalsListPage.isAnimalCardVisibleById(SEEDED_ANIMALS.maleDog.id),
      false,
      'Male dog card should be filtered out when Cat species chip is selected'
    );

    // Reset filters -> both cards return
    await animalsListPage.resetFiltersIfVisible();
    await animalsListPage.waitForAnimalCardById(SEEDED_ANIMALS.maleDog.id, 15000);

    // 2. Filter by sex = MALE -> Rex Appium visible, Luna Appium hidden
    await animalsListPage.selectSexFilter('male');
    await animalsListPage.waitForAnimalCardById(SEEDED_ANIMALS.maleDog.id, 15000);
    await animalsListPage.waitForAnimalCardHiddenById(SEEDED_ANIMALS.femaleCat.id, 5000);
    assert.equal(
      await animalsListPage.isAnimalCardVisibleById(SEEDED_ANIMALS.femaleCat.id),
      false,
      'Female cat card should be filtered out when Male sex chip is selected'
    );

    // Reset filters before search verification
    await animalsListPage.resetFiltersIfVisible();
    await animalsListPage.waitForAnimalCardById(SEEDED_ANIMALS.femaleCat.id, 15000);

    // 3. Search by unique seeded pet name -> narrows list to matching animal
    await animalsListPage.search(SEEDED_ANIMALS.femaleCat.name);
    await animalsListPage.waitForAnimalCardById(SEEDED_ANIMALS.femaleCat.id, 10000);
    await animalsListPage.waitForAnimalCardHiddenById(SEEDED_ANIMALS.maleDog.id, 5000);
    assert.equal(
      await animalsListPage.isAnimalCardVisibleById(SEEDED_ANIMALS.maleDog.id),
      false,
      'Non-matching dog card should be hidden when searching for Luna Appium'
    );

    // Clear all filters and confirm both seeded animals are restored
    await animalsListPage.resetFiltersIfVisible();
    await animalsListPage.waitForAnimalCardById(SEEDED_ANIMALS.maleDog.id, 15000);
    await animalsListPage.waitForAnimalCardById(SEEDED_ANIMALS.femaleCat.id, 15000);
  });
});
