import {
  isTestTagDisplayed,
  scrollVerticallyToTestTag,
  typeIntoTestTag,
  waitForTestTag
} from '../support/selectors.js';

export class AnimalEditorPage {
  async waitForOpen(timeoutMs = 20000): Promise<void> {
    await waitForTestTag('animal_editor_view', timeoutMs);
  }

  async enterName(name: string): Promise<void> {
    await scrollVerticallyToTestTag('editor_name_input', 'up', 6);
    await typeIntoTestTag('editor_name_input', name);
  }

  async selectSpecies(species: 'dog' | 'cat'): Promise<void> {
    const chip = await scrollVerticallyToTestTag(`editor_species_${species}`, 'down', 4);
    await chip.click();
  }

  async selectSex(sex: 'male' | 'female'): Promise<void> {
    const chip = await scrollVerticallyToTestTag(`editor_sex_${sex}`, 'down', 5);
    await chip.click();
  }

  async enterAge(age: string): Promise<void> {
    await scrollVerticallyToTestTag('editor_age_input', 'down', 5);
    await typeIntoTestTag('editor_age_input', age);
  }

  async tapSave(): Promise<void> {
    const saveBtn = await scrollVerticallyToTestTag('editor_save_button', 'down', 10);
    await saveBtn.click();
  }

  async expectNameValidationError(): Promise<void> {
    // Scroll back up to the top of the editor where inline validation error is rendered
    const err = await scrollVerticallyToTestTag('editor_name_error', 'up', 10);
    await err.waitForDisplayed({
      timeout: 8000,
      timeoutMsg: 'Expected inline editor_name_error to appear when saving with an empty name'
    });
  }

  async isEditorStillOpen(): Promise<boolean> {
    return isTestTagDisplayed('animal_editor_view');
  }
}

export const animalEditorPage = new AnimalEditorPage();
