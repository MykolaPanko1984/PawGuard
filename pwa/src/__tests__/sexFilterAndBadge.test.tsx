import { describe, expect, it, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import {
  AnimalFilterState,
  AnimalRecord,
  INITIAL_FILTER_STATE,
  applyFilterToUrlSearchParams,
  countActiveFilters,
  formatAnimalAgeCompact,
  matchesAnimalFilter,
  parseFilterFromSearchParams
} from '../types/models';
import { EN_STRINGS, UK_STRINGS } from '../i18n/strings';

const { mockUseApp } = vi.hoisted(() => ({
  mockUseApp: vi.fn()
}));

vi.mock('../context/AppContext', () => ({
  useApp: () => mockUseApp()
}));

import { AnimalsListView } from '../components/AnimalsListView';
import { SearchFilterBar } from '../components/SearchFilterBar';

function makeAnimal(overrides: Partial<AnimalRecord>): AnimalRecord {
  return {
    id: 'pet_1',
    registryScope: 'public_rescue',
    name: 'Patron',
    species: 'DOG',
    status: 'ON_STREET',
    shelterName: '',
    adopterName: '',
    adopterPhone: '',
    adopterAddress: '',
    fosterName: '',
    fosterPhone: '',
    fosterAddress: '',
    age: '2 years',
    sex: 'MALE',
    sterilizationStatus: 'sterilized',
    tagNumber: '',
    tags: [],
    healthNotes: '',
    vaccinations: [],
    urgentAdoption: false,
    urgentReason: '',
    latitude: 50.45,
    longitude: 30.52,
    locationLabel: 'Kyiv',
    coverPhotoBase64: null,
    photoCount: 0,
    videoCount: 0,
    videoLink: null,
    medicalCardName: null,
    medicalCardMimeType: null,
    medicalCardSummary: null,
    createdByUid: 'u1',
    createdByName: 'Olena',
    createdByEmail: 'olena@example.com',
    createdByApprovedUser: true,
    updatedByUid: 'u1',
    updatedByName: 'Olena',
    createdAt: null,
    updatedAt: null,
    updateHistory: [],
    ...overrides
  };
}

describe('Sex filter & list page sex badge', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('filters animals by sex, tracks active filter count, and round-trips URL search params', () => {
    const maleDog = makeAnimal({ id: 'm1', name: 'Patron', sex: 'MALE', species: 'DOG' });
    const femaleCat = makeAnimal({ id: 'f1', name: 'Murchyk', sex: 'FEMALE', species: 'CAT' });
    const unknownCat = makeAnimal({ id: 'u1', name: 'Fluffy', sex: 'UNKNOWN', species: 'CAT' });

    const femaleFilter: AnimalFilterState = { ...INITIAL_FILTER_STATE, sex: 'FEMALE' };
    expect(countActiveFilters(femaleFilter)).toBe(1);
    expect(matchesAnimalFilter(maleDog, femaleFilter)).toBe(false);
    expect(matchesAnimalFilter(femaleCat, femaleFilter)).toBe(true);
    expect(matchesAnimalFilter(unknownCat, femaleFilter)).toBe(false);

    const unknownFilter: AnimalFilterState = { ...INITIAL_FILTER_STATE, sex: 'UNKNOWN' };
    expect(matchesAnimalFilter(unknownCat, unknownFilter)).toBe(true);
    expect(matchesAnimalFilter(maleDog, unknownFilter)).toBe(false);

    const params = new URLSearchParams();
    applyFilterToUrlSearchParams(params, femaleFilter);
    expect(params.get('sex')).toBe('FEMALE');

    const parsed = parseFilterFromSearchParams(`?${params.toString()}`);
    expect(parsed.sex).toBe('FEMALE');

    const invalidParsed = parseFilterFromSearchParams('?sex=INVALID');
    expect(invalidParsed.sex).toBe('ALL');
  });

  it('renders localized sex badges and compact year indicators on AnimalsListView cards', () => {
    const pets = [
      makeAnimal({ id: 'm1', name: 'Patron', sex: 'MALE', species: 'DOG', age: '5' }),
      makeAnimal({ id: 'f1', name: 'Murchyk', sex: 'FEMALE', species: 'DOG', age: '5.5' }),
      makeAnimal({ id: 'u1', name: 'Fluffy', sex: 'UNKNOWN', species: 'CAT', age: '6 міс' })
    ];

    mockUseApp.mockReturnValue({
      animals: pets,
      filteredAnimals: pets,
      availableVolunteers: [],
      activeFilterCount: 0,
      animalsLoading: false,
      animalsError: null,
      isPending: false,
      canWrite: true,
      filter: INITIAL_FILTER_STATE,
      setFilter: vi.fn(),
      clearFilters: vi.fn(),
      setSelectedAnimalId: vi.fn(),
      language: 'uk',
      strings: UK_STRINGS
    });

    render(<AnimalsListView onCreateAnimal={vi.fn()} />);

    const maleBadge = screen.getByTestId('sex_badge_male');
    const femaleBadge = screen.getByTestId('sex_badge_female');
    const unknownBadge = screen.getByTestId('sex_badge_unknown');
    expect(maleBadge).toHaveTextContent(UK_STRINGS.sexLabels.MALE);
    expect(maleBadge.querySelector('[data-testid="sex_icon_male"]')).not.toBeNull();
    expect(femaleBadge).toHaveTextContent(UK_STRINGS.sexLabels.FEMALE);
    expect(femaleBadge.querySelector('[data-testid="sex_icon_female"]')).not.toBeNull();
    expect(unknownBadge).toHaveTextContent(UK_STRINGS.sexLabels.UNKNOWN);
    expect(unknownBadge.querySelector('svg')).toBeNull();
    expect(screen.getByTestId('animal_card_species_age_m1')).toHaveTextContent('Собака 5 р');
    expect(screen.getByTestId('animal_card_species_age_f1')).toHaveTextContent('Собака 5.5 р');
    expect(screen.getByTestId('animal_card_species_age_u1')).toHaveTextContent(
      `${UK_STRINGS.speciesLabels.CAT} 6 міс`
    );

    expect(formatAnimalAgeCompact('5', EN_STRINGS.ageYearShort)).toBe('5 y');
    expect(formatAnimalAgeCompact('5.5', EN_STRINGS.ageYearShort)).toBe('5.5 y');
    expect(formatAnimalAgeCompact('5+', UK_STRINGS.ageYearShort)).toBe('5+ р');
    expect(formatAnimalAgeCompact('5 +', EN_STRINGS.ageYearShort)).toBe('5+ y');
    expect(formatAnimalAgeCompact('2 years', UK_STRINGS.ageYearShort)).toBe('2 р');
    expect(formatAnimalAgeCompact('8 months', EN_STRINGS.ageYearShort)).toBe('8 months');
    expect(formatAnimalAgeCompact('', EN_STRINGS.ageYearShort)).toBe('');
  });

  it('toggles sex filter chips and clears active sex filter pill in SearchFilterBar', () => {
    let currentFilter: AnimalFilterState = { ...INITIAL_FILTER_STATE };
    const setFilter = vi.fn((updater: AnimalFilterState | ((prev: AnimalFilterState) => AnimalFilterState)) => {
      currentFilter = typeof updater === 'function' ? updater(currentFilter) : updater;
    });

    mockUseApp.mockImplementation(() => ({
      animals: [],
      filteredAnimals: [],
      availableVolunteers: [],
      activeFilterCount: countActiveFilters(currentFilter),
      isPending: false,
      filter: currentFilter,
      setFilter,
      clearFilters: vi.fn(),
      strings: EN_STRINGS
    }));

    const { rerender } = render(<SearchFilterBar searchInputTestId="animals_search_input" />);

    fireEvent.click(screen.getByTestId('list_filters_toggle_btn'));
    fireEvent.click(screen.getByTestId('sex_filter_female'));
    expect(currentFilter.sex).toBe('FEMALE');

    rerender(<SearchFilterBar searchInputTestId="animals_search_input" />);
    const activePill = screen.getByTestId('active_sex_filter_pill');
    expect(activePill).toHaveTextContent('Female');
    expect(activePill.querySelector('[data-testid="sex_icon_female"]')).not.toBeNull();

    fireEvent.click(activePill);
    expect(currentFilter.sex).toBe('ALL');
  });
});
