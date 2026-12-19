import { strict as assert } from 'node:assert';
import { animalEditorPage } from '../pages/AnimalEditorPage.js';
import { animalsListPage } from '../pages/AnimalsListPage.js';
import { authPage } from '../pages/AuthPage.js';
import { navigationShell } from '../pages/NavigationShell.js';
import { waitForTestTag } from '../support/selectors.js';

describe('PawGuard Android — Create Pet Validation & Submission', () => {
  it('blocks saving an empty pet name with inline validation, then creates a pet and displays it in the list', async () => {
    await authPage.signInWithEmulatorAccount();
    await navigationShell.waitForShell();

    await navigationShell.openTab('animals');
    await animalsListPage.waitForLoaded();
    await animalsListPage.tapAddAnimalFab();
    await animalEditorPage.waitForOpen();

    // Attempt to save with blank name -> must stay in editor and show inline error
    await animalEditorPage.tapSave();
    await animalEditorPage.expectNameValidationError();
    assert.equal(
      await animalEditorPage.isEditorStillOpen(),
      true,
      'Editor should remain open when name validation fails'
    );

    // Fill required and structured fields, then submit
    const petName = `Appium Pup ${Date.now().toString().slice(-4)}`;
    await animalEditorPage.enterName(petName);
    await animalEditorPage.selectSpecies('dog');
    await animalEditorPage.selectSex('male');
    await animalEditorPage.enterAge('3');
    await animalEditorPage.tapSave();

    // Approved volunteers navigate straight to AnimalDetailScreen after creating a pet
    await waitForTestTag('animal_detail_view', 25000);
    const detailNameEl = await waitForTestTag('detail_animal_name', 10000);
    const detailName = (await detailNameEl.getText()).trim();
    assert.ok(
      detailName.includes(petName),
      `Expected detail screen title to include "${petName}", got "${detailName}"`
    );

    const backBtn = await waitForTestTag('detail_back_button', 10000);
    await backBtn.click();

    // Return to Animals tab and confirm the new pet is synced from Firestore Emulator
    await animalsListPage.waitForLoaded(25000);
    await animalsListPage.search(petName);
    await animalsListPage.waitForAnimalText(petName, 20000);
  });
});
