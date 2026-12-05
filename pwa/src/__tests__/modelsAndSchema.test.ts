import { describe, expect, it } from 'vitest';
import { Timestamp } from 'firebase/firestore';
import {
  AnimalRecord,
  INITIAL_FILTER_STATE,
  MAX_ANIMAL_TAGS,
  MAX_TAG_LENGTH,
  MAX_UPDATE_HISTORY_ENTRIES,
  REGISTRY_SCOPE_PUBLIC,
  buildNextUpdateHistory,
  buildRecordTimeline,
  escapeCsvCell,
  extractPopularTags,
  hasAdopterInfo,
  hasFosterInfo,
  matchesAnimalFilter,
  parseTagInputBatch,
  resolveInitialSignupRole,
  sanitizeAnimalTags
} from '../types/models';
import { isTransientOverloadError } from '../firebase/aiIntake';

function makeAnimal(overrides: Partial<AnimalRecord> = {}): AnimalRecord {
  return {
    id: 'animal_1',
    registryScope: REGISTRY_SCOPE_PUBLIC,
    name: 'Reya',
    species: 'DOG',
    status: 'ON_STREET',
    shelterName: '',
    adopterName: '',
    adopterPhone: '',
    adopterAddress: '',
    fosterName: '',
    fosterPhone: '',
    fosterAddress: '',
    age: '4 years',
    sex: 'FEMALE',
    sterilizationStatus: 'unknown',
    tagNumber: 'CHIP-9001',
    tags: ['friendly', 'injured'],
    healthNotes: 'Left hind paw limp',
    vaccinations: ['Rabies'],
    urgentAdoption: true,
    urgentReason: 'Needs vet check',
    latitude: 50.4501,
    longitude: 30.5234,
    locationLabel: 'Khreshchatyk St',
    medicalCardName: null,
    medicalCardMimeType: null,
    medicalCardSummary: null,
    coverPhotoBase64: null,
    photoCount: 0,
    videoCount: 0,
    videoLink: null,
    createdByUid: 'uid_creator',
    createdByName: 'Olena',
    createdByEmail: 'olena@example.com',
    createdByApprovedUser: true,
    updatedByUid: 'uid_creator',
    updatedByName: 'Olena',
    createdAt: Timestamp.fromMillis(1_700_000_000_000),
    updatedAt: Timestamp.fromMillis(1_700_000_000_000),
    updateHistory: [],
    ...overrides
  };
}

describe('Schema contract & firestore.rules parity', () => {
  it('bootstraps new users with volunteer role unless verified bootstrapped admin', () => {
    expect(resolveInitialSignupRole('volunteer@example.org', true)).toBe('volunteer');
    expect(resolveInitialSignupRole('punkfranuk@gmail.com', false)).toBe('volunteer');
    expect(resolveInitialSignupRole('punkfranuk@gmail.com', true)).toBe('admin');
    expect(resolveInitialSignupRole('PUNKFRANUK@GMAIL.COM', true)).toBe('admin');
    expect(resolveInitialSignupRole('testtraveler23@gmail.com', true)).toBe('admin');
    expect(resolveInitialSignupRole('testtraveler23@gmail.com', false)).toBe('volunteer');
  });

  it('sanitizes tags: strips #, deduplicates case-insensitively, caps length at 32 and count at 15', () => {
    const raw = [
      '#friendly',
      '  FRIENDLY ',
      'needs   vet',
      'a'.repeat(50),
      ...Array.from({ length: 20 }, (_, i) => `tag_${i}`)
    ];
    const clean = sanitizeAnimalTags(raw);
    expect(clean.length).toBe(MAX_ANIMAL_TAGS);
    expect(clean[0]).toBe('friendly');
    expect(clean[1]).toBe('needs vet');
    expect(clean[2].length).toBe(MAX_TAG_LENGTH);
  });

  it('parses batch comma/semicolon/newline tag input', () => {
    expect(parseTagInputBatch('#shy, collar; needs vet\n#friendly')).toEqual([
      'shy',
      'collar',
      'needs vet',
      'friendly'
    ]);
  });

  it('archives prior timestamps into updateHistory and caps at 50 entries', () => {
    const t0 = Timestamp.fromMillis(1_700_000_000_000);
    const base = makeAnimal({ createdAt: t0, updatedAt: t0, updateHistory: [] });
    const h1 = buildNextUpdateHistory(base, 'uid_2', 'Taras', Timestamp.fromMillis(1_700_000_100_000));
    expect(h1).toHaveLength(1);
    expect(h1[0].action).toBe('CREATED');
    expect(h1[0].updatedByName).toBe('Olena');

    const overflowSeed = Array.from({ length: 55 }, (_, i) => ({
      timestamp: Timestamp.fromMillis(1_700_000_000_000 + i * 1000),
      updatedByUid: 'uid_creator',
      updatedByName: 'Olena',
      action: 'UPDATED' as const
    }));
    const capped = buildNextUpdateHistory(
      makeAnimal({
        updateHistory: overflowSeed,
        updatedAt: Timestamp.fromMillis(1_700_100_000_000)
      }),
      'uid_2',
      'Taras'
    );
    expect(capped).toHaveLength(MAX_UPDATE_HISTORY_ENTRIES);
  });

  it('builds reverse-chronological timeline: Latest -> Previous -> Created', () => {
    const tCreated = Timestamp.fromMillis(1_700_000_000_000);
    const tMid = Timestamp.fromMillis(1_700_003_600_000);
    const tLatest = Timestamp.fromMillis(1_700_007_200_000);

    const animal = makeAnimal({
      createdAt: tCreated,
      createdByUid: 'u1',
      createdByName: 'Olena',
      updatedAt: tLatest,
      updatedByUid: 'u3',
      updatedByName: 'Andrii',
      updateHistory: [
        { timestamp: tCreated, updatedByUid: 'u1', updatedByName: 'Olena', action: 'CREATED' },
        { timestamp: tMid, updatedByUid: 'u2', updatedByName: 'Iryna', action: 'UPDATED' }
      ]
    });

    const timeline = buildRecordTimeline(animal);
    expect(timeline.map((n) => n.kind)).toEqual(['LATEST_UPDATE', 'PREVIOUS_UPDATE', 'CREATED']);
    expect(timeline.map((n) => n.actorName)).toEqual(['Andrii', 'Iryna', 'Olena']);
  });
});

describe('Unified Map & List search scopes', () => {
  const reya = makeAnimal({
    id: 'a1',
    name: 'Reya',
    tagNumber: 'UA-104',
    tags: ['friendly', 'collar'],
    locationLabel: 'Podil Square',
    shelterName: ''
  });
  const barsik = makeAnimal({
    id: 'a2',
    name: 'Barsik',
    species: 'CAT',
    status: 'IN_SHELTER',
    tagNumber: 'CAT-77',
    tags: ['shy'],
    locationLabel: 'Obolon Ave',
    shelterName: 'Sirius Shelter',
    urgentAdoption: false
  });

  it('respects TAG, NAME, LOCATION, and ALL scopes accurately', () => {
    expect(
      matchesAnimalFilter(reya, { ...INITIAL_FILTER_STATE, searchScope: 'TAG', searchQuery: '#collar' })
    ).toBe(true);
    expect(
      matchesAnimalFilter(reya, { ...INITIAL_FILTER_STATE, searchScope: 'TAG', searchQuery: 'UA-104' })
    ).toBe(true);
    expect(
      matchesAnimalFilter(reya, { ...INITIAL_FILTER_STATE, searchScope: 'TAG', searchQuery: 'Podil' })
    ).toBe(false);
    expect(
      matchesAnimalFilter(barsik, {
        ...INITIAL_FILTER_STATE,
        searchScope: 'LOCATION',
        searchQuery: 'Sirius'
      })
    ).toBe(true);
    expect(
      matchesAnimalFilter(barsik, {
        ...INITIAL_FILTER_STATE,
        searchScope: 'NAME',
        searchQuery: 'Barsik'
      })
    ).toBe(true);
  });

  it('ranks popular tags by frequency', () => {
    const tags = extractPopularTags([reya, barsik, makeAnimal({ id: 'a3', tags: ['friendly'] })]);
    expect(tags[0]).toBe('friendly');
  });

  it('escapes CSV values and detects transient Gemini overload errors', () => {
    expect(escapeCsvCell('Hello, "world"')).toBe('"Hello, ""world"""');
    expect(isTransientOverloadError(new Error('This model is currently experiencing high demand'))).toBe(
      true
    );
    expect(isTransientOverloadError(new Error('503 Service Unavailable'))).toBe(true);
    expect(isTransientOverloadError(new Error('Invalid API argument'))).toBe(false);
  });

  it('detects and searches placed pet adopter details (name, phone, address)', () => {
    const placedPet = makeAnimal({
      id: 'a_placed',
      status: 'PLACED',
      adopterName: 'Olena Kovalenko',
      adopterPhone: '+380671234567',
      adopterAddress: '12 Shevchenka St, Kyiv'
    });
    expect(hasAdopterInfo(reya)).toBe(false);
    expect(hasAdopterInfo(placedPet)).toBe(true);
    expect(
      matchesAnimalFilter(placedPet, { ...INITIAL_FILTER_STATE, searchScope: 'ALL', searchQuery: 'Kovalenko' })
    ).toBe(true);
    expect(
      matchesAnimalFilter(placedPet, { ...INITIAL_FILTER_STATE, searchScope: 'ALL', searchQuery: '+38067123' })
    ).toBe(true);
    expect(
      matchesAnimalFilter(placedPet, { ...INITIAL_FILTER_STATE, searchScope: 'LOCATION', searchQuery: 'Shevchenka' })
    ).toBe(true);
  });

  it('detects and searches in-foster pet contact details (name, phone, address)', () => {
    const fosterPet = makeAnimal({
      id: 'a_foster',
      status: 'IN_FOSTER',
      fosterName: 'Iryna Melnyk',
      fosterPhone: '+380509876543',
      fosterAddress: '8 Franka St, Lviv'
    });
    expect(hasFosterInfo(reya)).toBe(false);
    expect(hasFosterInfo(fosterPet)).toBe(true);
    expect(
      matchesAnimalFilter(fosterPet, { ...INITIAL_FILTER_STATE, searchScope: 'ALL', searchQuery: 'Melnyk' })
    ).toBe(true);
    expect(
      matchesAnimalFilter(fosterPet, { ...INITIAL_FILTER_STATE, searchScope: 'ALL', searchQuery: '+38050987' })
    ).toBe(true);
    expect(
      matchesAnimalFilter(fosterPet, { ...INITIAL_FILTER_STATE, searchScope: 'LOCATION', searchQuery: 'Franka' })
    ).toBe(true);
  });
});
