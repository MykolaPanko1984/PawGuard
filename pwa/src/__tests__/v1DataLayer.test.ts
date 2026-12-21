import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { Firestore } from 'firebase/firestore';
import { Timestamp } from 'firebase/firestore';
import {
  type AnimalRecord,
  type UserProfile,
  applyTeamIdToPrivacyState,
  normalizeEarTagId,
  resolveInitialTeamId
} from '../types/models';
import {
  MAP_QUERY_PAGE_LIMIT,
  computePublicGeohash6,
  dedupeAndSortAnimalsDesc,
  distanceMetersBetween,
  filterAndDedupeGeoAnimals,
  getNormalizedGeohashBounds6,
  normalizeGeohashBounds6,
  roundCoord005,
  roundPublicCoordinates
} from '../utils/geoV1';
import { PawGuardV1Cache } from '../firebase/v1Cache';

const mockUpdate = vi.fn();
const mockSet = vi.fn();
const mockDelete = vi.fn();
const mockCommit = vi.fn<() => Promise<void>>();
const mockDoc = vi.fn((_db: unknown, ...segments: string[]) => ({ path: segments.join('/') }));
const mockCollection = vi.fn((_db: unknown, ...segments: string[]) => ({ path: segments.join('/') }));
const mockGetDocs = vi.fn();
const mockGetDocFromServer = vi.fn();
const mockGetDocFromCache = vi.fn();

vi.mock('firebase/firestore', async () => {
  const actual = await vi.importActual<typeof import('firebase/firestore')>('firebase/firestore');
  return {
    ...actual,
    collection: (...args: unknown[]) => mockCollection(args[0], ...(args.slice(1) as string[])),
    doc: (...args: unknown[]) => mockDoc(args[0], ...(args.slice(1) as string[])),
    query: (...args: unknown[]) => ({ __query: args }),
    where: (...args: unknown[]) => ({ __where: args }),
    orderBy: (...args: unknown[]) => ({ __orderBy: args }),
    startAt: (...args: unknown[]) => ({ __startAt: args }),
    endAt: (...args: unknown[]) => ({ __endAt: args }),
    limit: (...args: unknown[]) => ({ __limit: args }),
    getDocs: (...args: unknown[]) => mockGetDocs(...args),
    getDocFromCache: (...args: unknown[]) => mockGetDocFromCache(...args),
    getDocFromServer: (...args: unknown[]) => mockGetDocFromServer(...args),
    writeBatch: () => ({
      update: mockUpdate,
      set: mockSet,
      delete: mockDelete,
      commit: mockCommit
    }),
    serverTimestamp: () => ({ __serverTimestamp: true })
  };
});

import {
  claimAnimalToTeam,
  fetchMyTeamAnimals,
  fetchPublicAnimalsInArea,
  getAnimalById,
  loadTeamsDirectory,
  markDuplicate,
  releaseAnimalFromTeam,
  restoreAnimal
} from '../firebase/v1DataLayer';
import { MAX_ANIMALS_QUERY_LIMIT, createAnimalWithMedia } from '../firebase/repository';

function makeAnimal(overrides: Partial<AnimalRecord> & { id: string }): AnimalRecord {
  const lat = overrides.latitude ?? 48.92;
  const lng = overrides.longitude ?? 24.71;
  return {
    id: overrides.id,
    name: overrides.name ?? `Pet ${overrides.id}`,
    species: overrides.species ?? 'DOG',
    age: overrides.age ?? '2y',
    sex: overrides.sex ?? 'UNKNOWN',
    tagNumber: overrides.tagNumber ?? '',
    status: overrides.status ?? 'ON_STREET',
    sterilizationStatus: overrides.sterilizationStatus ?? 'unknown',
    shelterName: '',
    adopterName: '',
    adopterPhone: '',
    adopterAddress: '',
    fosterName: '',
    fosterPhone: '',
    fosterAddress: '',
    latitude: lat,
    longitude: lng,
    geohash: overrides.geohash ?? computePublicGeohash6(lat, lng),
    locationLabel: overrides.locationLabel ?? 'Ivano-Frankivsk',
    teamId: overrides.teamId ?? null,
    isPrivate: overrides.isPrivate ?? false,
    isArchived: overrides.isArchived ?? false,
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
    createdByName: 'Volunteer',
    createdByEmail: 'vol@example.com',
    createdByApprovedUser: true,
    updatedByUid: 'vol_1',
    updatedByName: 'Volunteer',
    createdAt: overrides.createdAt ?? Timestamp.fromMillis(1_700_000_000_000),
    updatedAt: overrides.updatedAt ?? Timestamp.fromMillis(1_700_000_000_000),
    updateHistory: []
  };
}

function makeFakeDocSnap(
  id: string,
  data: Record<string, unknown>,
  exists = true,
  hasPendingWrites = false
) {
  return {
    id,
    exists: () => exists,
    data: () => (exists ? data : undefined),
    metadata: { hasPendingWrites, fromCache: hasPendingWrites }
  };
}

const APPROVED_ACTOR: UserProfile = {
  id: 'vol_1',
  uid: 'vol_1',
  displayName: 'Olena Volunteer',
  email: 'olena@example.com',
  role: 'volunteer',
  status: 'approved',
  teamIds: ['team_alpha'],
  statusUpdatedBy: null,
  statusUpdatedAt: null,
  blockReason: null,
  preferredLanguage: 'uk',
  createdAt: null,
  updatedAt: null
};

const PENDING_ACTOR: UserProfile = {
  ...APPROVED_ACTOR,
  id: 'pending_1',
  uid: 'pending_1',
  displayName: 'New Volunteer',
  email: 'pending@example.com',
  status: 'pending',
  teamIds: []
};

describe('1. resolveInitialTeamId (team selection rules)', () => {
  it('returns null when user has no teams', () => {
    expect(resolveInitialTeamId([], ['team_alpha'])).toBeNull();
  });

  it('auto-selects when user has exactly 1 active team and selectedTeamId is undefined', () => {
    expect(resolveInitialTeamId(['team_alpha'], ['team_alpha', 'team_beta'])).toBe('team_alpha');
  });

  it('does NOT auto-select a deactivated team when creating a new card', () => {
    expect(resolveInitialTeamId(['team_old'], ['team_active_other'])).toBeNull();
    expect(resolveInitialTeamId(['team_old'], [])).toBeNull();
  });

  it('preserves an already-selected deactivated team when editing an existing card', () => {
    expect(resolveInitialTeamId(['team_old'], ['team_active_other'], 'team_old')).toBe('team_old');
  });

  it('returns null when user has 2+ active teams and selectedTeamId is undefined', () => {
    expect(
      resolveInitialTeamId(['team_alpha', 'team_beta'], ['team_alpha', 'team_beta'])
    ).toBeNull();
  });

  it('auto-selects the single active team if user has 1 active + 1 deactivated team on create', () => {
    expect(resolveInitialTeamId(['team_alpha', 'team_old'], ['team_alpha'])).toBe('team_alpha');
  });

  it('returns null on explicit null selection or foreign teamId', () => {
    expect(resolveInitialTeamId(['team_alpha'], ['team_alpha'], null)).toBeNull();
    expect(resolveInitialTeamId(['team_alpha'], ['team_alpha', 'team_beta'], 'team_beta')).toBeNull();
  });
});

describe('2. normalizeEarTagId', () => {
  it('trims spaces, converts to uppercase, caps at 32 chars, and maps empty/blank to null', () => {
    expect(normalizeEarTagId('  ua-1234a  ')).toBe('UA-1234A');
    expect(normalizeEarTagId('')).toBeNull();
    expect(normalizeEarTagId('    \t\n  ')).toBeNull();
    expect(normalizeEarTagId(null)).toBeNull();
    expect(normalizeEarTagId(undefined)).toBeNull();

    const longInput = '  ab1234567890123456789012345678901234567890  ';
    const normalized = normalizeEarTagId(longInput);
    expect(normalized).toHaveLength(32);
    expect(normalized).toBe('AB123456789012345678901234567890');
  });
});

describe('3. 6-char geohash, normalizeGeohashBounds6, radius filtering & Haversine', () => {
  it('computes 6-char geohash strictly from 0.005°-rounded coordinates', () => {
    const r1 = roundPublicCoordinates(48.9211, 24.7112);
    const r2 = roundPublicCoordinates(48.9224, 24.7091);
    expect(r1).toEqual({ latitude: 48.92, longitude: 24.71 });
    expect(r2).toEqual({ latitude: 48.92, longitude: 24.71 });
    expect(roundCoord005(-0.0001)).toBe(0);

    const h1 = computePublicGeohash6(48.9211, 24.7112);
    const h2 = computePublicGeohash6(48.9224, 24.7091);
    const hRounded = computePublicGeohash6(48.92, 24.71);
    expect(h1).toHaveLength(6);
    expect(h1).toBe(h2);
    expect(h1).toBe(hRounded);
  });

  it('normalizes bounds longer than 6 chars so a 6-char stored geohash matches', () => {
    const normalized = normalizeGeohashBounds6([['u86xab2', 'u86xabk']]);
    expect(normalized).toEqual([['u86xab', 'u86xab~']]);

    const [start, end] = normalized[0];
    const stored = 'u86xab';
    expect(stored >= start && stored <= end).toBe(true);
  });

  it('handles existing trailing ~ and bounds shorter than 6 chars', () => {
    const normalized = normalizeGeohashBounds6([
      ['u86x~', 'u86z~'],
      ['u86x', 'u86z']
    ]);
    expect(normalized).toEqual([['u86x', 'u86z~']]);
    expect('u86y12' >= normalized[0][0] && 'u86y12' <= normalized[0][1]).toBe(true);
  });

  it('deduplicates and merges overlapping / nested intervals using lexicographical max(end)', () => {
    const normalized = normalizeGeohashBounds6([
      ['u86b', 'u86c~'],
      ['u86a', 'u86z~'],
      ['u86a', 'u86z'],
      ['u870', 'u872']
    ]);
    // Nested [u86b, u86c~] MUST NOT shrink [u86a, u86z~]
    expect(normalized).toEqual([
      ['u86a', 'u86z~'],
      ['u870', 'u872~']
    ]);
  });

  it('matches known Haversine distances in meters (cross-platform parity with Android GeoFireUtils)', () => {
    // Kyiv: (50.4501, 30.5234) <-> (50.4601, 30.5434) ~ 1802.2 m
    const kyivMeters = distanceMetersBetween(50.4501, 30.5234, 50.4601, 30.5434);
    expect(kyivMeters).toBeGreaterThan(1798);
    expect(kyivMeters).toBeLessThan(1808);

    // Ivano-Frankivsk: (48.9226, 24.7111) <-> (48.9326, 24.7211) ~ 1330.6 m
    const ifMeters = distanceMetersBetween(48.9226, 24.7111, 48.9326, 24.7211);
    expect(ifMeters).toBeGreaterThan(1326);
    expect(ifMeters).toBeLessThan(1336);
  });

  it('deduplicates cards across adjacent bounds, filters corner points outside radius, and sets isTruncated at 50', () => {
    const centerLat = 48.92;
    const centerLng = 24.71;
    const radiusMeters = 1000;

    const insideDupOlder = makeAnimal({
      id: 'pet_dup',
      latitude: 48.92,
      longitude: 24.71,
      updatedAt: Timestamp.fromMillis(1_000)
    });
    const insideDupNewer = makeAnimal({
      id: 'pet_dup',
      latitude: 48.92,
      longitude: 24.71,
      updatedAt: Timestamp.fromMillis(2_000)
    });
    // ~2.3 km away (corner outside 1 km radius)
    const outsideCorner = makeAnimal({
      id: 'pet_outside',
      latitude: 48.94,
      longitude: 24.72,
      updatedAt: Timestamp.fromMillis(3_000)
    });

    const merged = filterAndDedupeGeoAnimals(
      [
        [insideDupOlder, outsideCorner],
        [insideDupNewer]
      ],
      centerLat,
      centerLng,
      radiusMeters,
      MAP_QUERY_PAGE_LIMIT
    );
    expect(merged.animals.map((a) => a.id)).toEqual(['pet_dup']);
    expect(merged.animals[0].updatedAt?.toMillis()).toBe(2_000);
    expect(merged.isTruncated).toBe(false);

    // Chunk reaching pageLimit (50) flags isTruncated = true
    const fiftyDocs = Array.from({ length: MAP_QUERY_PAGE_LIMIT }, (_, idx) =>
      makeAnimal({ id: `pet_${idx}`, latitude: centerLat, longitude: centerLng })
    );
    const truncated = filterAndDedupeGeoAnimals(
      [fiftyDocs],
      centerLat,
      centerLng,
      radiusMeters,
      MAP_QUERY_PAGE_LIMIT
    );
    expect(truncated.isTruncated).toBe(true);
    expect(truncated.animals).toHaveLength(MAP_QUERY_PAGE_LIMIT);

    // Ensure generated 6-char bounds for Ivano-Frankivsk are valid and include the center card
    const bounds = getNormalizedGeohashBounds6(centerLat, centerLng, 2000);
    expect(bounds.length).toBeGreaterThan(0);
    const centerHash = computePublicGeohash6(centerLat, centerLng);
    expect(bounds.some(([s, e]) => centerHash >= s && centerHash <= e)).toBe(true);
  });

  it('dedupeAndSortAnimalsDesc deduplicates multi-team chunks and sorts by updatedAt desc', () => {
    const a1 = makeAnimal({ id: 'a1', updatedAt: Timestamp.fromMillis(1000) });
    const a2 = makeAnimal({ id: 'a2', updatedAt: Timestamp.fromMillis(3000) });
    const a3 = makeAnimal({ id: 'a3', updatedAt: Timestamp.fromMillis(2000) });
    const res = dedupeAndSortAnimalsDesc([[a1, a2], [a2, a3]], 50);
    expect(res.animals.map((a) => a.id)).toEqual(['a2', 'a3', 'a1']);
    expect(res.isTruncated).toBe(false);
  });
});

describe('4. Form state logic: teamId -> null forces isPrivate = false', () => {
  it('clears isPrivate to false whenever teamId becomes null', () => {
    const state = { teamId: 'team_alpha', isPrivate: true };
    expect(applyTeamIdToPrivacyState(state, null)).toEqual({
      teamId: null,
      isPrivate: false
    });
    expect(applyTeamIdToPrivacyState(state, '   ')).toEqual({
      teamId: null,
      isPrivate: false
    });
    expect(applyTeamIdToPrivacyState(state, 'team_beta')).toEqual({
      teamId: 'team_beta',
      isPrivate: true
    });
  });
});

describe('5. Caches, session wipe, cooldown, direct URL lookup, and atomic mutations', () => {
  const fakeDb = {} as Firestore;

  beforeEach(() => {
    mockUpdate.mockReset();
    mockSet.mockReset();
    mockDelete.mockReset();
    mockCommit.mockReset().mockResolvedValue(undefined);
    mockDoc.mockClear();
    mockCollection.mockClear();
    mockGetDocs.mockReset();
    mockGetDocFromServer.mockReset();
  });

  it('caches area queries within TTL, expires after TTL, and blocks spam via 2.5s cooldown', async () => {
    let now = 10_000;
    const cache = new PawGuardV1Cache({
      listTtlMs: 90_000,
      areaSearchCooldownMs: 2_500,
      nowProvider: () => now
    });

    mockGetDocs.mockResolvedValue({
      docs: [
        makeFakeDocSnap('pet_1', {
          name: 'Buddy',
          latitude: 48.92,
          longitude: 24.71,
          geohash: computePublicGeohash6(48.92, 24.71),
          isPrivate: false,
          isArchived: false
        })
      ]
    });

    // 1st call executes Firestore query
    const r1 = await fetchPublicAnimalsInArea(fakeDb, 48.92, 24.71, 1500, {
      cache,
      session: { uid: 'vol_1', teamIds: ['team_alpha'] }
    });
    const firstBatchReads = mockGetDocs.mock.calls.length;
    expect(firstBatchReads).toBeGreaterThan(0);
    expect(r1.fromCache).toBe(false);
    expect(r1.throttled).toBe(false);
    expect(r1.animals.map((a) => a.id)).toEqual(['pet_1']);

    // 2nd call for same area inside TTL hits cache with 0 Firestore reads
    now += 500;
    const r2 = await fetchPublicAnimalsInArea(fakeDb, 48.92, 24.71, 1500, {
      cache,
      session: { uid: 'vol_1', teamIds: ['team_alpha'] }
    });
    expect(r2.fromCache).toBe(true);
    expect(mockGetDocs.mock.calls.length).toBe(firstBatchReads);

    // Spam call for a DIFFERENT area within 2.5s cooldown is throttled with 0 Firestore reads
    const rSpam = await fetchPublicAnimalsInArea(fakeDb, 50.45, 30.52, 1500, {
      cache,
      session: { uid: 'vol_1', teamIds: ['team_alpha'] }
    });
    expect(rSpam.throttled).toBe(true);
    expect(rSpam.retryAfterMs).toBeGreaterThan(0);
    expect(mockGetDocs.mock.calls.length).toBe(firstBatchReads);

    // After 2.5s cooldown passes, new area search is allowed
    now += 2_600;
    const rAfterCooldown = await fetchPublicAnimalsInArea(fakeDb, 50.45, 30.52, 1500, {
      cache,
      session: { uid: 'vol_1', teamIds: ['team_alpha'] }
    });
    expect(rAfterCooldown.throttled).toBe(false);
    expect(mockGetDocs.mock.calls.length).toBeGreaterThan(firstBatchReads);

    // After 90s TTL expires, original area re-queries Firestore
    const readsBeforeExpiry = mockGetDocs.mock.calls.length;
    now += 95_000;
    const rExpired = await fetchPublicAnimalsInArea(fakeDb, 48.92, 24.71, 1500, {
      cache,
      session: { uid: 'vol_1', teamIds: ['team_alpha'] }
    });
    expect(rExpired.fromCache).toBe(false);
    expect(mockGetDocs.mock.calls.length).toBeGreaterThan(readsBeforeExpiry);
  });

  it('includes private team animals for admin area searches and isolates admin cache keys from public-only cache', async () => {
    const cache = new PawGuardV1Cache({
      listTtlMs: 90_000,
      areaSearchCooldownMs: 0
    });

    mockGetDocs.mockImplementation((qObj: { __query?: Array<{ __where?: unknown[] }> }) => {
      const clauses = qObj?.__query ?? [];
      const isPrivateClause = clauses.find(
        (c) => Array.isArray(c.__where) && c.__where[0] === 'isPrivate'
      );
      const isPrivateValue = isPrivateClause?.__where?.[2];
      if (isPrivateValue === true) {
        return Promise.resolve({
          docs: [
            makeFakeDocSnap('pet_private_beta', {
              name: 'Secret Beta',
              latitude: 48.92,
              longitude: 24.71,
              geohash: computePublicGeohash6(48.92, 24.71),
              teamId: 'team_beta',
              isPrivate: true,
              isArchived: false
            })
          ]
        });
      }
      return Promise.resolve({
        docs: [
          makeFakeDocSnap('pet_public_1', {
            name: 'Public Buddy',
            latitude: 48.92,
            longitude: 24.71,
            geohash: computePublicGeohash6(48.92, 24.71),
            teamId: null,
            isPrivate: false,
            isArchived: false
          })
        ]
      });
    });

    const publicOnly = await fetchPublicAnimalsInArea(fakeDb, 48.92, 24.71, 1500, {
      cache,
      session: { uid: 'admin_1', teamIds: [] },
      includePrivate: false
    });
    expect(publicOnly.animals.map((a) => a.id)).toEqual(['pet_public_1']);

    const adminAll = await fetchPublicAnimalsInArea(fakeDb, 48.92, 24.71, 1500, {
      cache,
      session: { uid: 'admin_1', teamIds: [] },
      includePrivate: true
    });
    expect(adminAll.fromCache).toBe(false);
    expect(new Set(adminAll.animals.map((a) => a.id))).toEqual(
      new Set(['pet_public_1', 'pet_private_beta'])
    );
  });

  it('loads teams directory once per session (0 extra reads for badges) and wipes ALL caches on signOut, uid change, or teamIds change', async () => {
    const cache = new PawGuardV1Cache();
    mockGetDocs.mockResolvedValue({
      docs: [
        makeFakeDocSnap('team_alpha', { name: 'Alpha Rescue', isActive: true }),
        makeFakeDocSnap('team_old', { name: 'Old Rescue', isActive: false })
      ]
    });

    const teams1 = await loadTeamsDirectory(fakeDb, {
      cache,
      session: { uid: 'vol_1', teamIds: ['team_alpha'] }
    });
    expect(mockGetDocs).toHaveBeenCalledTimes(1);
    expect(teams1.get('team_alpha')).toEqual({
      id: 'team_alpha',
      name: 'Alpha Rescue',
      isActive: true
    });
    expect(cache.getTeamBadge('team_old')?.isActive).toBe(false);

    // Second call uses in-memory directory with 0 Firestore reads
    await loadTeamsDirectory(fakeDb, {
      cache,
      session: { uid: 'vol_1', teamIds: ['team_alpha'] }
    });
    expect(mockGetDocs).toHaveBeenCalledTimes(1);

    // Populate My Team cache
    mockGetDocs.mockResolvedValueOnce({
      docs: [makeFakeDocSnap('pet_team', { name: 'Team Pet', teamId: 'team_alpha', isPrivate: true })]
    });
    const mt1 = await fetchMyTeamAnimals(fakeDb, ['team_alpha'], {
      cache,
      session: { uid: 'vol_1', teamIds: ['team_alpha'] }
    });
    expect(mt1.fromCache).toBe(false);
    expect(mt1.animals).toHaveLength(1);

    // Change in users/{uid}.teamIds wipes BOTH teams directory and animal lists
    expect(cache.syncSession('vol_1', ['team_alpha', 'team_beta'])).toBe(true);
    expect(cache.getTeamsMap()).toBeNull();

    // Repopulate then switch uid -> wipes everything
    cache.setTeams([{ id: 'team_alpha', name: 'Alpha', isActive: true, createdAt: null, updatedAt: null }]);
    cache.setAnimalList('MY_TEAM:team_alpha', [makeAnimal({ id: 'p1' })], false);
    expect(cache.syncSession('vol_2', ['team_alpha'])).toBe(true);
    expect(cache.getTeamsMap()).toBeNull();
    expect(cache.getAnimalList('MY_TEAM:team_alpha')).toBeNull();

    // Repopulate then signOut (uid = null) -> wipes everything
    cache.setTeams([{ id: 'team_alpha', name: 'Alpha', isActive: true, createdAt: null, updatedAt: null }]);
    cache.setAnimalList('MY_TEAM:team_alpha', [makeAnimal({ id: 'p2' })], false);
    expect(cache.syncSession(null)).toBe(true);
    expect(cache.getTeamsMap()).toBeNull();
    expect(cache.getAnimalList('MY_TEAM:team_alpha')).toBeNull();
  });

  it('getAnimalById ALWAYS queries server (never returns stale list cache) and maps errors cleanly', async () => {
    const cache = new PawGuardV1Cache();
    cache.setAnimalList('ALL:48.920:24.710:1500', [makeAnimal({ id: 'secret_1', name: 'Stale' })], false);

    // Even though secret_1 is in list cache, getAnimalById calls getDocFromServer and surfaces permission-denied
    mockGetDocFromServer.mockRejectedValueOnce({
      code: 'permission-denied',
      message: 'Missing or insufficient permissions.'
    });
    const denied = await getAnimalById(fakeDb, 'secret_1');
    expect(mockGetDocFromServer).toHaveBeenCalledTimes(1);
    expect(denied.status).toBe('permission-denied');

    mockGetDocFromServer.mockResolvedValueOnce(makeFakeDocSnap('missing_1', {}, false));
    const notFound = await getAnimalById(fakeDb, 'missing_1');
    expect(notFound.status).toBe('not-found');

    mockGetDocFromServer.mockRejectedValueOnce({ code: 'unavailable', message: 'Offline' });
    mockGetDocFromCache.mockRejectedValueOnce({ code: 'unavailable', message: 'Not cached' });
    const unavailable = await getAnimalById(fakeDb, 'pet_offline');
    expect(unavailable.status).toBe('unavailable');

    // Remote cached doc (hasPendingWrites === false) MUST still return unavailable when offline
    mockGetDocFromServer.mockRejectedValueOnce({ code: 'unavailable', message: 'Offline' });
    mockGetDocFromCache.mockResolvedValueOnce(
      makeFakeDocSnap('pet_remote_cached', { name: 'Remote Cached' }, true, false)
    );
    const offlineRemote = await getAnimalById(fakeDb, 'pet_remote_cached');
    expect(offlineRemote.status).toBe('unavailable');

    // Locally queued offline create/edit (hasPendingWrites === true) resolves cleanly from cache
    mockGetDocFromServer.mockRejectedValueOnce({ code: 'unavailable', message: 'Offline' });
    mockGetDocFromCache.mockResolvedValueOnce(
      makeFakeDocSnap(
        'pet_pending_offline',
        { name: 'Queued Offline Cat', latitude: 48.92, longitude: 24.71 },
        true,
        true
      )
    );
    const offlinePending = await getAnimalById(fakeDb, 'pet_pending_offline');
    expect(offlinePending.status).toBe('ok');
    if (offlinePending.status === 'ok') {
      expect(offlinePending.animal.name).toBe('Queued Offline Cat');
    }

    mockGetDocFromServer.mockResolvedValueOnce(
      makeFakeDocSnap('pet_ok', { name: 'Fresh Pet', latitude: 48.92, longitude: 24.71 })
    );
    const ok = await getAnimalById(fakeDb, 'pet_ok');
    expect(ok.status).toBe('ok');
    if (ok.status === 'ok') {
      expect(ok.animal.name).toBe('Fresh Pet');
    }
  });

  it('keeps MAX_ANIMALS_QUERY_LIMIT within Firestore rules allow list ceiling (<= 50)', () => {
    expect(MAX_ANIMALS_QUERY_LIMIT).toBeGreaterThan(0);
    expect(MAX_ANIMALS_QUERY_LIMIT).toBeLessThanOrEqual(50);
  });

  it('mutations invalidate list cache and enforce field invariants (claim, release, archive, restore, blind-drop)', async () => {
    const cache = new PawGuardV1Cache();
    const callbacks = { onFailure: vi.fn() };

    // claimAnimalToTeam touches ONLY teamId + audit fields and invalidates cache
    cache.setAnimalList('k', [makeAnimal({ id: 'p1' })], false);
    await claimAnimalToTeam(fakeDb, APPROVED_ACTOR, 'p1', 'team_alpha', callbacks, cache);
    expect(cache.getAnimalList('k')).toBeNull();
    const [, claimPayload] = mockUpdate.mock.calls[0];
    expect(claimPayload.teamId).toBe('team_alpha');
    expect('isPrivate' in claimPayload).toBe(false);
    expect('isArchived' in claimPayload).toBe(false);

    // releaseAnimalFromTeam explicitly sets teamId: null and isPrivate: false
    mockUpdate.mockClear();
    cache.setAnimalList('k', [makeAnimal({ id: 'p1' })], false);
    await releaseAnimalFromTeam(fakeDb, APPROVED_ACTOR, 'p1', callbacks, cache);
    expect(cache.getAnimalList('k')).toBeNull();
    const [, releasePayload] = mockUpdate.mock.calls[0];
    expect(releasePayload.teamId).toBeNull();
    expect(releasePayload.isPrivate).toBe(false);

    // markDuplicate & restoreAnimal toggle isArchived and invalidate cache
    mockUpdate.mockClear();
    cache.setAnimalList('k', [makeAnimal({ id: 'p1' })], false);
    await markDuplicate(fakeDb, APPROVED_ACTOR, 'p1', 'Buddy', callbacks, cache);
    expect(cache.getAnimalList('k')).toBeNull();
    expect(mockUpdate.mock.calls[0][1].isArchived).toBe(true);

    mockUpdate.mockClear();
    cache.setAnimalList('k', [makeAnimal({ id: 'p1' })], false);
    await restoreAnimal(fakeDb, APPROVED_ACTOR, 'p1', 'Buddy', callbacks, cache);
    expect(cache.getAnimalList('k')).toBeNull();
    expect(mockUpdate.mock.calls[0][1].isArchived).toBe(false);

    // createAnimalWithMedia: approved writes animals/{id} + private/location in SAME batch
    mockSet.mockClear();
    await createAnimalWithMedia(
      fakeDb,
      APPROVED_ACTOR,
      {
        name: 'Rex',
        species: 'DOG',
        age: '3y',
        sex: 'MALE',
        tagNumber: '  if-007 ',
        status: 'ON_STREET',
        sterilizationStatus: 'unknown',
        shelterName: '',
        adopterName: '',
        adopterPhone: '',
        adopterAddress: '',
        fosterName: '',
        fosterPhone: '',
        fosterAddress: '',
        latitude: 48.9226,
        longitude: 24.7111,
        locationLabel: 'Center',
        teamId: null,
        isPrivate: true, // MUST be forced false because teamId === null
        healthNotes: '',
        vaccinations: [],
        tags: [],
        urgentAdoption: false,
        urgentReason: '',
        videoLink: null
      },
      [],
      callbacks,
      []
    );
    const approvedSetPaths = mockSet.mock.calls.map(([ref]) => ref.path as string);
    expect(approvedSetPaths.some((p) => /^animals\/animal_/.test(p))).toBe(true);
    expect(approvedSetPaths.some((p) => /^animals\/animal_[^/]+\/private\/location$/.test(p))).toBe(
      true
    );
    const createdDoc = mockSet.mock.calls[0][1];
    expect(createdDoc.latitude).toBeCloseTo(48.925, 5);
    expect(createdDoc.longitude).toBeCloseTo(24.71, 5);
    expect(createdDoc.geohash).toHaveLength(6);
    expect(createdDoc.tagNumber).toBe('IF-007');
    expect(createdDoc.teamId).toBeNull();
    expect(createdDoc.isPrivate).toBe(false);
    expect(createdDoc.isArchived).toBe(false);

    // createAnimalWithMedia: pending blind-drop MUST NOT write private/location or private/contacts
    mockSet.mockClear();
    await createAnimalWithMedia(
      fakeDb,
      PENDING_ACTOR,
      {
        name: 'Stray',
        species: 'CAT',
        age: '1y',
        sex: 'FEMALE',
        tagNumber: '',
        status: 'ON_STREET',
        sterilizationStatus: 'unknown',
        shelterName: '',
        adopterName: 'Should Skip',
        adopterPhone: '+380000000',
        adopterAddress: '',
        fosterName: '',
        fosterPhone: '',
        fosterAddress: '',
        latitude: 48.9226,
        longitude: 24.7111,
        locationLabel: 'Park',
        teamId: 'team_alpha', // MUST be forced null for pending blind-drop
        isPrivate: true, // MUST be forced false for pending blind-drop
        healthNotes: '',
        vaccinations: [],
        tags: [],
        urgentAdoption: false,
        urgentReason: '',
        videoLink: null
      },
      [],
      callbacks,
      []
    );
    const pendingSetPaths = mockSet.mock.calls.map(([ref]) => ref.path as string);
    expect(pendingSetPaths.some((p) => p.includes('/private/'))).toBe(false);
    const pendingDoc = mockSet.mock.calls[0][1];
    expect(pendingDoc.teamId).toBeNull();
    expect(pendingDoc.isPrivate).toBe(false);
    expect(pendingDoc.isArchived).toBe(false);
    expect(pendingDoc.geohash).toHaveLength(6);
  });
});
