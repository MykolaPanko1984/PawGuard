import { strict as assert } from 'node:assert';
import { animalEditorPage } from '../pages/AnimalEditorPage.js';
import { animalsListPage } from '../pages/AnimalsListPage.js';
import { authPage } from '../pages/AuthPage.js';
import { navigationShell } from '../pages/NavigationShell.js';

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

    // After save, app returns to Animals tab and syncs the new pet from Firestore Emulator
    await animalsListPage.waitForLoaded(25000);
    await animalsListPage.search(petName);
    await animalsListPage.waitForAnimalText(petName, 20000);
  });
});
