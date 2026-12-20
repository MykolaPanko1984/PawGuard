import { test, expect } from '../fixtures/base.fixture';
import { createUniqueTestSuffix } from '../helpers/testData';

test.describe('PawGuard Smoke — Edit Pet Profile @smoke', () => {
  test('edits a pet profile, transitions status to IN_SHELTER with shelter name, and verifies persistence across reload', async ({
    page,
    pages
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const initialName = `StreetPup-${suffix}`;
    const updatedName = `ShelterPup-${suffix}`;
    const shelterName = `Kyiv Warm Paws ${suffix.slice(-4)}`;
    const editedTag = `sheltered${suffix.replace(/[^a-z0-9]/gi, '').slice(-5).toLowerCase()}`;
    const updatedHealthNotes = 'Moved off the street into warm shelter care; vet intake completed.';

    await pages.dashboard.goto('/');
    await pages.dashboard.waitUntilAuthenticated();

    // 1. Seed a unique ON_STREET pet for this test
    await pages.dashboard.openCreateAnimalFromList();
    await pages.petEditor.fillForm({
      name: initialName,
      species: 'DOG',
      sex: 'FEMALE',
      status: 'ON_STREET',
      age: '1 year',
      locationLabel: 'Podil Metro Square, Kyiv',
      healthNotes: 'Found near metro entrance, friendly and hungry.'
    });
    await pages.petEditor.save();
    await pages.petDetail.expectVisible(initialName);

    // 2. Open Edit modal and transition to IN_SHELTER + shelter name + new tag
    await pages.petDetail.openEdit();
    await pages.petEditor.expectVisible();

    await pages.petEditor.fillForm({
      name: updatedName,
      status: 'IN_SHELTER',
      shelterName,
      customTags: [editedTag],
      healthNotes: updatedHealthNotes
    });
    await pages.petEditor.save();

    // 3. Verify updated detail view & history timeline immediately
    await pages.petDetail.expectVisible(updatedName);
    await expect(pages.petDetail.root).toContainText(shelterName);
    await expect(pages.petDetail.root).toContainText('In Shelter');
    await expect(pages.petDetail.root).toContainText(updatedHealthNotes);
    await expect(pages.petDetail.tagChip(editedTag)).toBeVisible();
    await expect(pages.petDetail.historyCard).toBeVisible();
    await expect(pages.petDetail.historyLatest).toBeVisible();
    await expect(pages.petDetail.historyCreated).toBeVisible();

    // 4. Return to Animals List, reload, and verify edited fields persisted in Firestore Emulator
    await pages.petDetail.goBack();
    await page.reload({ waitUntil: 'domcontentloaded' });
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTab();
    await pages.dashboard.searchAnimals(updatedName);
    const editedCard = pages.dashboard.animalCardByName(updatedName);
    await expect(editedCard).toBeVisible({ timeout: 15_000 });
    await editedCard.click();

    await pages.petDetail.expectVisible(updatedName);
    await expect(pages.petDetail.root).toContainText(shelterName);
    await expect(pages.petDetail.tagChip(editedTag)).toBeVisible();

    // 5. Clean up test record via v1 volunteer soft-archive
    await pages.petDetail.archiveAsDuplicate();
    await pages.dashboard.searchAnimals(updatedName);
    await expect(pages.dashboard.emptyState).toBeVisible({ timeout: 15_000 });
  });
});
