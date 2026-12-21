import {
  byTestTag,
  byTextContains,
  isTestTagDisplayed,
  scrollContainerVerticallyToTestTag,
  scrollHorizontallyToTestTag,
  typeIntoTestTag,
  waitForTestTag
} from '../support/selectors.js';

export class AnimalsListPage {
  async waitForLoaded(timeoutMs = 20000): Promise<void> {
    await waitForTestTag('animals_search_input', timeoutMs);
    await waitForTestTag('list_add_animal_fab', timeoutMs);
  }

  async tapAddAnimalFab(): Promise<void> {
    const fab = await waitForTestTag('list_add_animal_fab', 15000);
    await fab.click();
    await waitForTestTag('animal_editor_view', 20000);
  }

  async search(query: string): Promise<void> {
    await typeIntoTestTag('animals_search_input', query);
  }

  private readonly strip3Anchors = [
    'urgent_filter_chip',
    'unverified_filter_chip',
    'list_filter_species_dog',
    'list_filter_species_cat',
    'sex_filter_male',
    'sex_filter_female'
  ];

  async selectSpeciesFilter(species: 'dog' | 'cat'): Promise<void> {
    const chip = await scrollHorizontallyToTestTag(
      this.strip3Anchors,
      `list_filter_species_${species}`,
      5
    );
    await chip.click();
  }

  async selectSexFilter(sex: 'male' | 'female'): Promise<void> {
    const chip = await scrollHorizontallyToTestTag(
      this.strip3Anchors,
      `sex_filter_${sex}`,
      6
    );
    await chip.click();
  }

  async resetFiltersIfVisible(): Promise<void> {
    if (await isTestTagDisplayed('clear_filters_button')) {
      const btn = $(byTestTag('clear_filters_button'));
      await btn.click();
      await browser
        .waitUntil(async () => !(await isTestTagDisplayed('clear_filters_button')), {
          timeout: 5000,
          interval: 200
        })
        .catch(() => undefined);
    }
  }

  async waitForAnimalCardById(animalId: string, timeoutMs = 15000): Promise<void> {
    await scrollContainerVerticallyToTestTag(
      'animals_lazy_list',
      `animal_card_${animalId}`,
      timeoutMs,
      4
    );
  }

  async waitForAnimalCardHiddenById(animalId: string, timeoutMs = 5000): Promise<void> {
    await browser.waitUntil(async () => !(await this.isAnimalCardVisibleById(animalId)), {
      timeout: timeoutMs,
      interval: 200,
      timeoutMsg: `Expected animal card "animal_card_${animalId}" to be hidden within ${timeoutMs}ms`
    });
  }

  async isAnimalCardVisibleById(animalId: string): Promise<boolean> {
    return isTestTagDisplayed(`animal_card_${animalId}`);
  }

  async waitForAnimalText(name: string, timeoutMs = 20000): Promise<void> {
    const el = $(byTextContains(name));
    await el.waitForDisplayed({
      timeout: timeoutMs,
      timeoutMsg: `Expected animal text "${name}" to appear in the Animals list within ${timeoutMs}ms`
    });
  }

  async scrollToAnimalCard(animalId: string): Promise<void> {
    await scrollContainerVerticallyToTestTag(
      'animals_lazy_list',
      `animal_card_${animalId}`,
      15000,
      6
    );
  }

  async getResultsCountText(): Promise<string> {
    const el = await waitForTestTag('filter_results_count', 10000);
    return (await el.getText()).trim();
  }
}

export const animalsListPage = new AnimalsListPage();
