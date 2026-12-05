import { describe, expect, it } from 'vitest';
import { Timestamp } from 'firebase/firestore';
import {
  AnimalRecord,
  INITIAL_FILTER_STATE,
  REGISTRY_SCOPE_PUBLIC,
  UserProfile,
  applyFilterToUrlSearchParams,
  countActiveFilters,
  extractVolunteerOptions,
  filterAndSortAnimals,
  formatVolunteerDisplay,
  hasVolunteerRole,
  parseFilterFromSearchParams,
  resolveSterilizationStatus,
  syncSterilizationTags
} from '../types/models';

function makePet(overrides: Partial<AnimalRecord> = {}): AnimalRecord {
  return {
    id: 'pet_1',
    registryScope: REGISTRY_SCOPE_PUBLIC,
    name: 'Barsik',
    species: 'CAT',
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
    sterilizationStatus: 'unknown',
    tagNumber: '',
    tags: [],
    healthNotes: '',
    vaccinations: [],
    urgentAdoption: false,
    urgentReason: '',
    latitude: 50.45,
    longitude: 30.52,
    locationLabel: 'Kyiv',
    medicalCardName: null,
    medicalCardMimeType: null,
    medicalCardSummary: null,
    coverPhotoBase64: null,
    photoCount: 0,
    videoCount: 0,
    videoLink: null,
    createdByUid: 'uid_alice',
    createdByName: 'Alice Rescuer',
    createdByEmail: 'alice@pawguard.test',
    createdByApprovedUser: true,
    updatedByUid: 'uid_alice',
    updatedByName: 'Alice Rescuer',
    createdAt: Timestamp.fromMillis(1_700_000_000_000),
    updatedAt: Timestamp.fromMillis(1_700_000_000_000),
    updateHistory: [],
    ...overrides
  };
}

describe('Sterilization status resolution & tag sync', () => {
  it('prefers explicit sterilizationStatus and falls back to legacy sterilized tag', () => {
    expect(resolveSterilizationStatus('sterilized', [])).toBe('sterilized');
    expect(resolveSterilizationStatus('not_sterilized', ['sterilized'])).toBe('not_sterilized');
    expect(resolveSterilizationStatus('unknown', ['sterilized'])).toBe('unknown');
    expect(resolveSterilizationStatus(undefined, ['friendly', 'Sterilized'])).toBe('sterilized');
    expect(resolveSterilizationStatus(null, ['friendly'])).toBe('unknown');
  });

  it('removes legacy sterilized tag when marked not_sterilized', () => {
    expect(syncSterilizationTags(['friendly', 'Sterilized', 'collar'], 'not_sterilized')).toEqual([
      'friendly',
      'collar'
    ]);
    expect(syncSterilizationTags(['friendly', 'sterilized'], 'sterilized')).toEqual([
      'friendly',
      'sterilized'
    ]);
  });
});

describe('Volunteer composite display & option extraction', () => {
  it('formats composite Name (email) and degrades gracefully when fields are absent', () => {
    expect(formatVolunteerDisplay('Alice Rescuer', 'alice@pawguard.test')).toBe(
      'Alice Rescuer (alice@pawguard.test)'
    );
    expect(formatVolunteerDisplay('', 'only-email@pawguard.test')).toBe('only-email@pawguard.test');
    expect(formatVolunteerDisplay('Legacy Volunteer', '')).toBe('Legacy Volunteer');
    expect(formatVolunteerDisplay('same@pawguard.test', 'same@pawguard.test')).toBe(
      'same@pawguard.test'
    );
    expect(formatVolunteerDisplay('', '')).toBe('Rescuer');
  });

  it('extracts unique volunteers keyed by createdByUid with accurate counts sorted A-Z', () => {
    const dataset = [
      makePet({ id: 'p1', createdByUid: 'u_zoe', createdByName: 'Zoe Helper', createdByEmail: 'zoe@pawguard.test' }),
      makePet({ id: 'p2', createdByUid: 'u_alice', createdByName: 'Alice Rescuer', createdByEmail: 'alice@pawguard.test' }),
      makePet({ id: 'p3', createdByUid: 'u_alice', createdByName: 'Alice Rescuer', createdByEmail: 'alice@pawguard.test' }),
      makePet({ id: 'p4', createdByUid: 'u_noname', createdByName: '', createdByEmail: 'bob@pawguard.test' })
    ];

    const options = extractVolunteerOptions(dataset);
    expect(options.map((v) => v.uid)).toEqual(['u_alice', 'u_noname', 'u_zoe']);
    expect(options[0]).toMatchObject({
      uid: 'u_alice',
      formattedLabel: 'Alice Rescuer (alice@pawguard.test)',
      petCount: 2
    });
    expect(options[1]).toMatchObject({
      uid: 'u_noname',
      formattedLabel: 'bob@pawguard.test',
      petCount: 1
    });
  });

  it('includes approved volunteers and admins with 0 pets from directory while excluding pending/blocked/viewers', () => {
    expect(hasVolunteerRole('admin')).toBe(true);
    expect(hasVolunteerRole('volunteer')).toBe(true);
    expect(hasVolunteerRole('viewer')).toBe(false);

    const makeUser = (overrides: Partial<UserProfile> & { uid: string }): UserProfile => ({
      id: overrides.uid,
      displayName: 'User',
      email: 'user@example.com',
      role: 'volunteer',
      status: 'approved',
      statusUpdatedBy: null,
      statusUpdatedAt: null,
      blockReason: null,
      preferredLanguage: 'en',
      createdAt: null,
      updatedAt: null,
      ...overrides
    });

    const directoryUsers: UserProfile[] = [
      makeUser({
        uid: 'u_admin_1',
        displayName: 'Nick Panko',
        email: 'punkfranuk@gmail.com',
        role: 'admin',
        status: 'approved',
        preferredLanguage: 'uk'
      }),
      makeUser({
        uid: 'u_admin_2',
        displayName: 'Nick Panko',
        email: 'testtraveler23@gmail.com',
        role: 'admin',
        status: 'approved',
        preferredLanguage: 'uk'
      }),
      makeUser({
        uid: 'u_oleh',
        displayName: 'Oleh Brylkovsky',
        email: 'olehbr29@gmail.com',
        role: 'volunteer',
        status: 'approved',
        preferredLanguage: 'uk'
      }),
      makeUser({
        uid: 'u_pending',
        displayName: 'Pending Person',
        email: 'pending@example.com',
        role: 'volunteer',
        status: 'pending'
      }),
      makeUser({
        uid: 'u_blocked',
        displayName: 'Blocked Person',
        email: 'blocked@example.com',
        role: 'volunteer',
        status: 'blocked'
      }),
      makeUser({
        uid: 'u_viewer',
        displayName: 'Read Only Viewer',
        email: 'viewer@example.com',
        role: 'viewer',
        status: 'approved'
      })
    ];

    const pets = [
      makePet({
        id: 'p_admin1',
        createdByUid: 'u_admin_1',
        createdByName: 'Nick Panko',
        createdByEmail: '' // legacy animal missing email, should inherit from directory
      })
    ];

    const options = extractVolunteerOptions(pets, directoryUsers[0], directoryUsers);
    expect(options.map((v) => v.uid)).toEqual(['u_admin_1', 'u_admin_2', 'u_oleh']);
    expect(options.find((v) => v.uid === 'u_admin_1')).toMatchObject({
      formattedLabel: 'Nick Panko (punkfranuk@gmail.com)',
      petCount: 1
    });
    expect(options.find((v) => v.uid === 'u_admin_2')).toMatchObject({
      formattedLabel: 'Nick Panko (testtraveler23@gmail.com)',
      petCount: 0
    });
    expect(options.find((v) => v.uid === 'u_oleh')).toMatchObject({
      formattedLabel: 'Oleh Brylkovsky (olehbr29@gmail.com)',
      petCount: 0
    });

    // Lookup also lets volunteerQuery match legacy pet missing createdByEmail
    const lookup = new Map(options.map((v) => [v.uid, v]));
    const matchedByEmail = filterAndSortAnimals(
      pets,
      { ...INITIAL_FILTER_STATE, volunteerQuery: 'punkfranuk@gmail.com' },
      'u_admin_1',
      lookup
    );
    expect(matchedByEmail.map((p) => p.id)).toEqual(['p_admin1']);
  });
});

describe('Combined volunteer + sterilization + search filtering and sorting', () => {
  const petAliceSterilized = makePet({
    id: 'p_alice_1',
    name: 'Astra',
    sterilizationStatus: 'sterilized',
    createdByUid: 'u_alice',
    createdByName: 'Alice',
    createdByEmail: 'alice@pawguard.test',
    updatedAt: Timestamp.fromMillis(1_700_000_100_000)
  });
  const petZoeNotSterilized = makePet({
    id: 'p_zoe_1',
    name: 'Bim',
    sterilizationStatus: 'not_sterilized',
    createdByUid: 'u_zoe',
    createdByName: 'Zoe',
    createdByEmail: 'zoe@pawguard.test',
    updatedAt: Timestamp.fromMillis(1_700_000_300_000)
  });
  const petAliceUnknown = makePet({
    id: 'p_alice_2',
    name: 'Murchyk',
    sterilizationStatus: 'unknown',
    createdByUid: 'u_alice',
    createdByName: 'Alice',
    createdByEmail: 'alice@pawguard.test',
    updatedAt: Timestamp.fromMillis(1_700_000_200_000)
  });
  const allPets = [petAliceSterilized, petZoeNotSterilized, petAliceUnknown];

  it('filters by exact volunteer uid, partial volunteer name/email query, and My Pets', () => {
    expect(
      filterAndSortAnimals(allPets, { ...INITIAL_FILTER_STATE, selectedVolunteerUid: 'u_zoe' }, 'u_alice').map(
        (p) => p.id
      )
    ).toEqual(['p_zoe_1']);

    expect(
      filterAndSortAnimals(allPets, { ...INITIAL_FILTER_STATE, volunteerQuery: 'zoe@pawguard' }, 'u_alice').map(
        (p) => p.id
      )
    ).toEqual(['p_zoe_1']);

    expect(
      filterAndSortAnimals(allPets, { ...INITIAL_FILTER_STATE, myPetsOnly: true }, 'u_alice').map((p) => p.id)
    ).toEqual(['p_alice_2', 'p_alice_1']);
  });

  it('combines volunteer, sterilization status, and text search simultaneously', () => {
    const res = filterAndSortAnimals(
      allPets,
      {
        ...INITIAL_FILTER_STATE,
        selectedVolunteerUid: 'u_alice',
        sterilizationStatus: 'sterilized',
        searchQuery: 'Ast'
      },
      'u_alice'
    );
    expect(res.map((p) => p.id)).toEqual(['p_alice_1']);
  });

  it('supports all 4 sort modes deterministically', () => {
    expect(
      filterAndSortAnimals(allPets, { ...INITIAL_FILTER_STATE, sortBy: 'newest' }, null).map((p) => p.id)
    ).toEqual(['p_zoe_1', 'p_alice_2', 'p_alice_1']);

    expect(
      filterAndSortAnimals(allPets, { ...INITIAL_FILTER_STATE, sortBy: 'oldest' }, null).map((p) => p.id)
    ).toEqual(['p_alice_1', 'p_alice_2', 'p_zoe_1']);

    expect(
      filterAndSortAnimals(allPets, { ...INITIAL_FILTER_STATE, sortBy: 'volunteer_asc' }, null).map(
        (p) => p.id
      )
    ).toEqual(['p_alice_2', 'p_alice_1', 'p_zoe_1']);

    expect(
      filterAndSortAnimals(allPets, { ...INITIAL_FILTER_STATE, sortBy: 'volunteer_desc' }, null).map(
        (p) => p.id
      )
    ).toEqual(['p_zoe_1', 'p_alice_2', 'p_alice_1']);
  });

  it('round-trips filter and sort state via URL search params while preserving deep links', () => {
    const customFilter = {
      ...INITIAL_FILTER_STATE,
      searchQuery: 'Kyiv',
      selectedVolunteerUid: 'u_alice',
      sterilizationStatus: 'not_sterilized' as const,
      sortBy: 'volunteer_desc' as const,
      urgentOnly: true
    };
    expect(countActiveFilters(customFilter)).toBe(5);

    const params = new URLSearchParams('?animal=pet_999');
    applyFilterToUrlSearchParams(params, customFilter);
    const qs = `?${params.toString()}`;
    expect(qs).toContain('animal=pet_999');
    expect(qs).toContain('vol=u_alice');
    expect(qs).toContain('steril=not_sterilized');
    expect(qs).toContain('sort=volunteer_desc');

    const restored = parseFilterFromSearchParams(qs);
    expect(restored).toEqual(customFilter);
  });
});
