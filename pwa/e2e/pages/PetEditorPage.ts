import { expect, Locator, Page } from '@playwright/test';
import { BasePage } from './BasePage';

export interface PetFormValues {
  name: string;
  species?: 'DOG' | 'CAT';
  sex?: 'UNKNOWN' | 'MALE' | 'FEMALE';
  status?: 'ON_STREET' | 'IN_SHELTER' | 'IN_FOSTER' | 'PLACED';
  shelterName?: string;
  age?: string;
  microchip?: string;
  customTags?: string[];
  presetTags?: string[];
  locationLabel?: string;
  healthNotes?: string;
  vaccinations?: string;
  urgentAdoption?: boolean;
  urgentReason?: string;
}

export class PetEditorPage extends BasePage {
  readonly root: Locator;
  readonly cancelButton: Locator;
  readonly saveButton: Locator;
  readonly formError: Locator;
  readonly nameInput: Locator;
  readonly nameError: Locator;
  readonly speciesInput: Locator;
  readonly sexInput: Locator;
  readonly statusInput: Locator;
  readonly shelterNameInput: Locator;
  readonly ageInput: Locator;
  readonly microchipInput: Locator;
  readonly customTagInput: Locator;
  readonly addTagButton: Locator;
  readonly tagError: Locator;
  readonly locationLabelInput: Locator;
  readonly gpsButton: Locator;
  readonly healthInput: Locator;
  readonly vaccinationsInput: Locator;
  readonly urgentSwitch: Locator;
  readonly urgentReasonInput: Locator;
  readonly photoInput: Locator;

  constructor(page: Page) {
    super(page);
    this.root = this.byTestId('animal_editor_view');
    this.cancelButton = this.byTestId('editor_cancel_button');
    this.saveButton = this.byTestId('editor_save_button');
    this.formError = this.byTestId('editor_form_error');
    this.nameInput = this.byTestId('editor_name_input');
    this.nameError = this.byTestId('editor_name_error');
    this.speciesInput = this.byTestId('editor_species_input');
    this.sexInput = this.byTestId('editor_sex_input');
    this.statusInput = this.byTestId('editor_status_input');
    this.shelterNameInput = this.byTestId('editor_shelter_name_input');
    this.ageInput = this.byTestId('editor_age_input');
    this.microchipInput = this.byTestId('editor_microchip_input');
    this.customTagInput = this.byTestId('editor_custom_tag_input');
    this.addTagButton = this.byTestId('editor_add_tag_button');
    this.tagError = this.byTestId('editor_tag_error');
    this.locationLabelInput = this.byTestId('editor_location_label_input');
    this.gpsButton = this.byTestId('editor_gps_button');
    this.healthInput = this.byTestId('editor_health_input');
    this.vaccinationsInput = this.byTestId('editor_vaccinations_input');
    this.urgentSwitch = this.byTestId('editor_urgent_switch');
    this.urgentReasonInput = this.byTestId('editor_urgent_reason_input');
    this.photoInput = this.byTestId('editor_photo_input');
  }

  async expectVisible(): Promise<void> {
    await expect(this.root).toBeVisible();
    await expect(this.nameInput).toBeVisible();
  }

  presetTagChip(slug: string): Locator {
    return this.byTestId(`editor_preset_tag_${slug.toLowerCase().replace(/[^a-z0-9]+/g, '_')}`);
  }

  selectedTagChip(tag: string): Locator {
    return this.byTestId(`editor_tag_chip_${tag.toLowerCase()}`);
  }

  async addCustomTag(tag: string): Promise<void> {
    await this.customTagInput.fill(tag);
    await this.addTagButton.click();
    await expect(this.selectedTagChip(tag.replace(/^#/, ''))).toBeVisible();
  }

  async fillForm(values: PetFormValues): Promise<void> {
    await this.expectVisible();
    await this.nameInput.fill(values.name);

    if (values.species) {
      await this.speciesInput.selectOption(values.species);
    }
    if (values.sex) {
      await this.sexInput.selectOption(values.sex);
    }
    if (values.status) {
      await this.statusInput.selectOption(values.status);
    }
    if (values.shelterName !== undefined) {
      await expect(this.shelterNameInput).toBeVisible();
      await this.shelterNameInput.fill(values.shelterName);
    }
    if (values.age !== undefined) {
      await this.ageInput.fill(values.age);
    }
    if (values.microchip !== undefined) {
      if (!(await this.microchipInput.isVisible())) {
        await this.byTestId('editor_details_toggle').click();
      }
      await this.microchipInput.fill(values.microchip);
    }
    if (values.customTags) {
      for (const tag of values.customTags) {
        await this.addCustomTag(tag);
      }
    }
    if (values.presetTags) {
      for (const preset of values.presetTags) {
        await this.presetTagChip(preset).click();
      }
    }
    if (values.locationLabel !== undefined) {
      await this.locationLabelInput.fill(values.locationLabel);
    }
    if (values.healthNotes !== undefined) {
      await this.healthInput.fill(values.healthNotes);
    }
    if (values.vaccinations !== undefined) {
      await this.vaccinationsInput.fill(values.vaccinations);
    }
    if (values.urgentAdoption !== undefined) {
      const checked = await this.urgentSwitch.isChecked();
      if (checked !== values.urgentAdoption) {
        await this.urgentSwitch.click();
      }
    }
    if (values.urgentReason !== undefined) {
      await expect(this.urgentReasonInput).toBeVisible();
      await this.urgentReasonInput.fill(values.urgentReason);
    }
  }

  async save(): Promise<void> {
    await this.saveButton.click();
  }

  async cancel(): Promise<void> {
    await this.cancelButton.click();
    await expect(this.root).toBeHidden();
  }
}
