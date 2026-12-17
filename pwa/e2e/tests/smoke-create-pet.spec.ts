import { test, expect } from '../fixtures/base.fixture';
import { createUniqueTestSuffix } from '../helpers/testData';

test.describe('PawGuard Golden Smoke — Create Pet Profile @smoke', () => {
  test('creates a rescue pet profile, verifies detail view, and confirms Firestore persistence across reload', async ({
    page,
    pages
  }, testInfo) => {
    const uniqueSuffix = createUniqueTestSuffix(testInfo);
    const petName = `Patron-${uniqueSuffix}`;
    const microchipId = `UA-CHIP-${uniqueSuffix.replace(/[^a-z0-9]/gi, '').slice(-10).toUpperCase()}`;
    const customTag = `smoke${uniqueSuffix.replace(/[^a-z0-9]/gi, '').slice(-5).toLowerCase()}`;
    const shelterName = 'Kyiv Safe Paws Shelter';
    const locationLabel = 'Khreshchatyk St 22, Kyiv';

    await pages.dashboard.goto('/');
    await pages.dashboard.waitUntilAuthenticated();

    await pages.dashboard.openCreateAnimalFromList();
    await pages.petEditor.fillForm({
      name: petName,
      species: 'DOG',
      sex: 'MALE',
      status: 'IN_SHELTER',
      shelterName,
      age: '2 years',
      microchip: microchipId,
      customTags: [customTag],
      presetTags: ['friendly'],
      locationLabel,
      healthNotes: 'Rescued healthy, responsive, and calm around volunteers.',
      vaccinations: 'Rabies, DHPP',
      urgentAdoption: true,
      urgentReason: 'Needs foster or forever home before winter'
    });

    await pages.petEditor.save();

    // Detail screen opens immediately after save with unified locators
    await pages.petDetail.expectVisible(petName);
    await expect(pages.petDetail.tagChip(customTag)).toBeVisible();
    await expect(pages.petDetail.tagChip('friendly')).toBeVisible();
    await expect(pages.petDetail.root).toContainText(shelterName);
    await expect(pages.petDetail.root).toContainText(microchipId);
    await expect(pages.petDetail.historyCard).toBeVisible();
    await expect(pages.petDetail.historyCreated).toBeVisible();

    // Return to Animals List and verify searchable card
    await pages.petDetail.goBack();
    await pages.dashboard.searchAnimals(petName);
    const createdCard = pages.dashboard.animalCardByName(petName);
    await expect(createdCard).toBeVisible({ timeout: 15_000 });

    // Full page reload confirms record persisted in Firestore & IndexedDB session survived
    await page.reload({ waitUntil: 'domcontentloaded' });
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTab();
    await pages.dashboard.searchAnimals(petName);
    await expect(pages.dashboard.animalCardByName(petName)).toBeVisible({ timeout: 15_000 });

    // Clean up test record via v1 volunteer soft-archive (physical delete is admin-only)
    await pages.dashboard.animalCardByName(petName).click();
    await pages.petDetail.expectVisible(petName);
    await expect(pages.petDetail.deleteButton).toHaveCount(0);
    await pages.petDetail.archiveAsDuplicate();
    await pages.dashboard.searchAnimals(petName);
    await expect(pages.dashboard.emptyState).toBeVisible({ timeout: 15_000 });
  });
});
