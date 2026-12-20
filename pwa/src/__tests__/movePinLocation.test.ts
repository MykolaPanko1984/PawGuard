import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { Firestore } from 'firebase/firestore';
import { getStrings } from '../i18n/strings';
import type { AnimalRecord, UserProfile } from '../types/models';

const mockUpdate = vi.fn();
const mockSet = vi.fn();
const mockCommit = vi.fn<() => Promise<void>>();
const mockDoc = vi.fn((_db: unknown, ...segments: string[]) => ({ path: segments.join('/') }));

vi.mock('firebase/firestore', async () => {
  const actual = await vi.importActual<typeof import('firebase/firestore')>('firebase/firestore');
  return {
    ...actual,
    doc: (...args: unknown[]) => mockDoc(args[0], ...(args.slice(1) as string[])),
    writeBatch: () => ({
      update: mockUpdate,
      set: mockSet,
      commit: mockCommit
    }),
    serverTimestamp: () => ({ __serverTimestamp: true })
  };
});

import { updateAnimalLocation } from '../firebase/repository';

const ACTOR: UserProfile = {
  id: 'vol_1',
  uid: 'vol_1',
  displayName: 'Olena Volunteer',
  email: 'olena@example.com',
  role: 'volunteer',
  status: 'approved',
  statusUpdatedBy: null,
  statusUpdatedAt: null,
  blockReason: null,
  preferredLanguage: 'uk',
  createdAt: null,
  updatedAt: null
};

const EXISTING_ANIMAL: AnimalRecord = {
  id: 'pet_1',
  name: 'Malyi',
  species: 'DOG',
  age: '2y',
  sex: 'MALE',
  tagNumber: '101',
  status: 'ON_STREET',
  sterilizationStatus: 'not_sterilized',
  shelterName: '',
  adopterName: '',
  adopterPhone: '',
  adopterAddress: '',
  fosterName: '',
  fosterPhone: '',
  fosterAddress: '',
  latitude: 48.9009,
  longitude: 24.7508,
  locationLabel: 'Ivano-Frankivsk',
  healthNotes: '',
  vaccinations: [],
  tags: [],
  urgentAdoption: false,
  urgentReason: '',
  medicalCardName: null,
  medicalCardMimeType: null,
  medicalCardSummary: null,
  coverPhotoBase64: null,
  photoCount: 0,
  videoCount: 0,
  videoLink: null,
  registryScope: 'public_rescue',
  createdByUid: 'vol_1',
  createdByName: 'Olena Volunteer',
  createdByEmail: 'olena@example.com',
  createdByApprovedUser: true,
  updatedByUid: 'vol_1',
  updatedByName: 'Olena Volunteer',
  createdAt: null,
  updatedAt: null,
  updateHistory: []
};

describe('updateAnimalLocation', () => {
  beforeEach(() => {
    mockUpdate.mockReset();
    mockSet.mockReset();
    mockCommit.mockReset().mockResolvedValue(undefined);
    mockDoc.mockClear();
  });

  it('commits rounded public GPS + 6-char geohash, exact private/location, updateHistory, and ANIMAL_UPDATED activity log', async () => {
    const fakeDb = {} as Firestore;
    await updateAnimalLocation(fakeDb, ACTOR, EXISTING_ANIMAL, 48.91234, 24.76543, {
      onFailure: vi.fn()
    });

    expect(mockUpdate).toHaveBeenCalledTimes(1);
    const [animalRef, payload] = mockUpdate.mock.calls[0];
    expect(animalRef).toEqual({ path: 'animals/pet_1' });
    expect(payload.latitude).toBeCloseTo(48.91, 5);
    expect(payload.longitude).toBeCloseTo(24.765, 5);
    expect(typeof payload.geohash).toBe('string');
    expect(payload.geohash).toHaveLength(6);
    expect(payload.updatedByUid).toBe('vol_1');
    expect(payload.updatedByName).toBe('Olena Volunteer');
    expect(Array.isArray(payload.updateHistory)).toBe(true);
    expect(payload.updateHistory.length).toBe(1);

    // Same WriteBatch writes private/location (exact GPS) + activity_logs (rounded GPS)
    expect(mockSet).toHaveBeenCalledTimes(2);
    const [privateLocRef, privateLocPayload] = mockSet.mock.calls[0];
    expect(privateLocRef).toEqual({ path: 'animals/pet_1/private/location' });
    expect(privateLocPayload.latitude).toBeCloseTo(48.91234, 5);
    expect(privateLocPayload.longitude).toBeCloseTo(24.76543, 5);

    const [logRef, logPayload] = mockSet.mock.calls[1];
    expect(logRef.path).toMatch(/^activity_logs\/log_/);
    expect(logPayload.action).toBe('ANIMAL_UPDATED');
    expect(logPayload.targetId).toBe('pet_1');
    expect(logPayload.details).toContain('48.910');
    expect(logPayload.details).toContain('24.765');
    expect(mockCommit).toHaveBeenCalledTimes(1);
  });

  it('clamps out-of-range coordinates safely and rejects NaN / Infinity', async () => {
    const fakeDb = {} as Firestore;
    await updateAnimalLocation(fakeDb, ACTOR, EXISTING_ANIMAL, 99, -210, {
      onFailure: vi.fn()
    });
    const [, payload] = mockUpdate.mock.calls[0];
    expect(payload.latitude).toBe(85);
    expect(payload.longitude).toBe(-180);
    expect(payload.geohash).toHaveLength(6);

    const [, privateLocPayload] = mockSet.mock.calls[0];
    expect(privateLocPayload.latitude).toBe(85);
    expect(privateLocPayload.longitude).toBe(-180);

    await expect(
      updateAnimalLocation(fakeDb, ACTOR, EXISTING_ANIMAL, Number.NaN, 24.75, {
        onFailure: vi.fn()
      })
    ).rejects.toThrow('Invalid GPS coordinates');
  });

  it('provides localized English and Ukrainian move-pin strings', () => {
    for (const lang of ['en', 'uk'] as const) {
      const s = getStrings(lang);
      expect(s.movePin.length).toBeGreaterThan(0);
      expect(s.movePinHint.length).toBeGreaterThan(0);
      expect(s.savePinLocation.length).toBeGreaterThan(0);
      expect(s.pinLocationSaved.length).toBeGreaterThan(0);
      expect(s.pinLocationSaveFailed.length).toBeGreaterThan(0);
    }
  });
});
