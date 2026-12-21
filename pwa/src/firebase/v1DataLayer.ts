import {
  DocumentData,
  DocumentSnapshot,
  Firestore,
  QueryDocumentSnapshot,
  Timestamp,
  collection,
  doc,
  endAt,
  getDocFromCache,
  getDocFromServer,
  getDocs,
  limit,
  orderBy,
  query,
  serverTimestamp,
  startAt,
  where,
  writeBatch
} from 'firebase/firestore';
import {
  AnimalRecord,
  MAX_TEAMS_LIMIT,
  PrivateAnimalContacts,
  PrivateAnimalLocation,
  Team,
  UserProfile,
  isValidTeamId,
  safeLat,
  safeLng
} from '../types/models';
import {
  MAP_QUERY_PAGE_LIMIT,
  dedupeAndSortAnimalsDesc,
  filterAndDedupeGeoAnimals,
  getNormalizedGeohashBounds6
} from '../utils/geoV1';
import {
  PawGuardV1Cache,
  TeamBadgeInfo,
  buildMyTeamCacheKey,
  buildPublicAreaCacheKey,
  pawGuardV1Cache
} from './v1Cache';
import {
  OfflineWriteCallbacks,
  commitBatchWithOfflineSupport,
  parseAnimalDoc,
  parseUserDoc
} from './repository';

export const FIRESTORE_IN_QUERY_MAX = 30;
export const ADMIN_BOUNDED_PAGE_LIMIT = 50;

export interface SessionContext {
  uid: string | null;
  teamIds?: readonly string[] | null;
}

export interface V1AnimalsQueryResult {
  animals: AnimalRecord[];
  isTruncated: boolean;
  fromCache: boolean;
  throttled: boolean;
  retryAfterMs: number;
}

export type DirectAnimalLookupResult =
  | { status: 'ok'; animal: AnimalRecord }
  | { status: 'permission-denied'; message: string }
  | { status: 'not-found'; message: string }
  | { status: 'unavailable'; message: string };

function parseTimestamp(value: unknown): Timestamp | null {
  if (value instanceof Timestamp) return value;
  if (
    value &&
    typeof value === 'object' &&
    'seconds' in value &&
    'nanoseconds' in value &&
    typeof (value as { seconds: unknown }).seconds === 'number'
  ) {
    const v = value as { seconds: number; nanoseconds: number };
    return new Timestamp(v.seconds, v.nanoseconds);
  }
  return null;
}

export function parseTeamDoc(
  snap: QueryDocumentSnapshot<DocumentData> | DocumentSnapshot<DocumentData>
): Team {
  const d = snap.data({ serverTimestamps: 'estimate' }) ?? {};
  return {
    id: snap.id,
    name: String(d.name ?? ''),
    isActive: d.isActive !== false,
    createdAt: parseTimestamp(d.createdAt),
    updatedAt: parseTimestamp(d.updatedAt)
  };
}

function generateLogId(): string {
  const rand =
    typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
      ? crypto.randomUUID().replace(/-/g, '')
      : `${Date.now()}_${Math.random().toString(36).slice(2, 12)}`;
  return `log_${rand}`.replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 120);
}

function extractFirestoreErrorCode(error: unknown): string {
  if (!error || typeof error !== 'object') return '';
  const code = (error as { code?: unknown }).code;
  return typeof code === 'string' ? code.toLowerCase() : '';
}

export function mapDirectLookupError(error: unknown): Exclude<DirectAnimalLookupResult, { status: 'ok' }> {
  const code = extractFirestoreErrorCode(error);
  const message =
    error instanceof Error ? error.message : typeof error === 'string' ? error : 'Firestore request failed';

  if (code.includes('permission-denied')) {
    return { status: 'permission-denied', message };
  }
  if (code.includes('not-found')) {
    return { status: 'not-found', message };
  }
  return { status: 'unavailable', message };
}

/**
 * Loads the teams directory ONCE per session (limit 50) into memory so team badges
 * never trigger per-card Firestore get() calls.
 */
export async function loadTeamsDirectory(
  db: Firestore,
  options: {
    cache?: PawGuardV1Cache;
    session?: SessionContext;
    forceRefresh?: boolean;
  } = {}
): Promise<ReadonlyMap<string, TeamBadgeInfo>> {
  const cache = options.cache ?? pawGuardV1Cache;
  if (options.session) {
    cache.syncSession(options.session.uid, options.session.teamIds);
  }
  if (!options.forceRefresh) {
    const existing = cache.getTeamsMap();
    if (existing) return existing;
  }
  const snap = await getDocs(query(collection(db, 'teams'), limit(MAX_TEAMS_LIMIT)));
  const teams = snap.docs.map(parseTeamDoc);
  return cache.setTeams(teams);
}

/**
 * Public map query ("All" tab):
 * - Uses normalized 6-char geohash bounds
 * - Explicit where('isArchived', '==', false) + where('isPrivate', '==', false) + limit(50)
 * - Parallel one-shot getDocs (no onSnapshot), deduplicated by doc.id and filtered by exact radius
 * - Protected by 1–2 min TTL cache and 2–3 s area-search cooldown.
 */
export async function fetchPublicAnimalsInArea(
  db: Firestore,
  centerLatitude: number,
  centerLongitude: number,
  radiusMeters: number,
  options: {
    cache?: PawGuardV1Cache;
    session?: SessionContext;
    forceRefresh?: boolean;
    respectCooldown?: boolean;
    includePrivate?: boolean;
  } = {}
): Promise<V1AnimalsQueryResult> {
  const cache = options.cache ?? pawGuardV1Cache;
  if (options.session) {
    cache.syncSession(options.session.uid, options.session.teamIds);
  }

  const includePrivate = Boolean(options.includePrivate);
  const baseCacheKey = buildPublicAreaCacheKey(centerLatitude, centerLongitude, radiusMeters);
  const cacheKey = includePrivate ? `${baseCacheKey}|admin_all` : baseCacheKey;
  if (!options.forceRefresh) {
    const cached = cache.getAnimalList(cacheKey);
    if (cached) {
      return {
        animals: cached.animals,
        isTruncated: cached.isTruncated,
        fromCache: true,
        throttled: false,
        retryAfterMs: 0
      };
    }
  }

  if (options.respectCooldown !== false) {
    const cooldown = cache.checkAreaSearchCooldown();
    if (!cooldown.allowed) {
      return {
        animals: [],
        isTruncated: false,
        fromCache: false,
        throttled: true,
        retryAfterMs: cooldown.retryAfterMs
      };
    }
  }

  cache.recordAreaSearch();
  const bounds = getNormalizedGeohashBounds6(centerLatitude, centerLongitude, radiusMeters);
  const privacyFlags = includePrivate ? [false, true] : [false];
  const snapshots = await Promise.all(
    bounds.flatMap(([startHash, endHash]) =>
      privacyFlags.map((isPrivateFlag) =>
        getDocs(
          query(
            collection(db, 'animals'),
            where('isArchived', '==', false),
            where('isPrivate', '==', isPrivateFlag),
            orderBy('geohash'),
            startAt(startHash),
            endAt(endHash),
            limit(MAP_QUERY_PAGE_LIMIT)
          )
        )
      )
    )
  );

  const chunks = snapshots.map((snap) => snap.docs.map(parseAnimalDoc));
  const merged = filterAndDedupeGeoAnimals(
    chunks,
    centerLatitude,
    centerLongitude,
    radiusMeters,
    MAP_QUERY_PAGE_LIMIT
  );
  cache.setAnimalList(cacheKey, merged.animals, merged.isTruncated);

  return {
    animals: merged.animals,
    isTruncated: merged.isTruncated,
    fromCache: false,
    throttled: false,
    retryAfterMs: 0
  };
}

/**
 * "My Team" query:
 * Stage 2 Emulator tests verified `teamId in` passes with 2+ teams, so we chunk
 * `userTeamIds` into slices of at most 30 (Firestore `in` limit), execute parallel
 * one-shot `getDocs`, deduplicate by `doc.id`, and sort by `updatedAt desc`.
 */
export async function fetchMyTeamAnimals(
  db: Firestore,
  userTeamIds: readonly string[],
  options: {
    cache?: PawGuardV1Cache;
    session?: SessionContext;
    forceRefresh?: boolean;
  } = {}
): Promise<V1AnimalsQueryResult> {
  const cache = options.cache ?? pawGuardV1Cache;
  if (options.session) {
    cache.syncSession(options.session.uid, options.session.teamIds);
  }

  const validTeamIds = Array.from(new Set(userTeamIds.filter((id) => isValidTeamId(id))));
  if (validTeamIds.length === 0) {
    return {
      animals: [],
      isTruncated: false,
      fromCache: false,
      throttled: false,
      retryAfterMs: 0
    };
  }

  const cacheKey = buildMyTeamCacheKey(validTeamIds);
  if (!options.forceRefresh) {
    const cached = cache.getAnimalList(cacheKey);
    if (cached) {
      return {
        animals: cached.animals,
        isTruncated: cached.isTruncated,
        fromCache: true,
        throttled: false,
        retryAfterMs: 0
      };
    }
  }

  const teamChunks: string[][] = [];
  for (let i = 0; i < validTeamIds.length; i += FIRESTORE_IN_QUERY_MAX) {
    teamChunks.push(validTeamIds.slice(i, i + FIRESTORE_IN_QUERY_MAX));
  }

  const snapshots = await Promise.all(
    teamChunks.map((chunk) =>
      getDocs(
        query(
          collection(db, 'animals'),
          where('isArchived', '==', false),
          where('teamId', 'in', chunk),
          orderBy('updatedAt', 'desc'),
          limit(MAP_QUERY_PAGE_LIMIT)
        )
      )
    )
  );

  const chunks = snapshots.map((snap) => snap.docs.map(parseAnimalDoc));
  const merged = dedupeAndSortAnimalsDesc(chunks, MAP_QUERY_PAGE_LIMIT);
  cache.setAnimalList(cacheKey, merged.animals, merged.isTruncated);

  return {
    animals: merged.animals,
    isTruncated: merged.isTruncated,
    fromCache: false,
    throttled: false,
    retryAfterMs: 0
  };
}

/**
 * Direct card lookup (deep link / detail view):
 * ALWAYS reads fresh from Firestore server (NEVER serves from the in-memory list cache)
 * so revoked team/account access immediately produces `permission-denied`.
 */
export async function getAnimalById(
  db: Firestore,
  animalId: string
): Promise<DirectAnimalLookupResult> {
  const cleanId = animalId.trim();
  if (!cleanId) {
    return { status: 'not-found', message: 'Animal ID is empty.' };
  }
  try {
    const snap = await getDocFromServer(doc(db, 'animals', cleanId));
    if (!snap.exists()) {
      return { status: 'not-found', message: `Animal ${cleanId} not found.` };
    }
    return { status: 'ok', animal: parseAnimalDoc(snap) };
  } catch (err) {
    const mapped = mapDirectLookupError(err);
    if (mapped.status === 'unavailable') {
      try {
        const cachedSnap = await getDocFromCache(doc(db, 'animals', cleanId));
        if (cachedSnap.exists() && cachedSnap.metadata?.hasPendingWrites) {
          return { status: 'ok', animal: parseAnimalDoc(cachedSnap) };
        }
      } catch {
        // Not in local cache -> keep 'unavailable' so offline remote deep-links show Retry
      }
    }
    return mapped;
  }
}

export async function getAnimalPrivateLocation(
  db: Firestore,
  animalId: string
): Promise<PrivateAnimalLocation | null> {
  const cleanId = animalId.trim();
  if (!cleanId) return null;
  try {
    const snap = await getDocFromServer(doc(db, 'animals', cleanId, 'private', 'location'));
    if (!snap.exists()) return null;
    const d = snap.data({ serverTimestamps: 'estimate' }) ?? {};
    return {
      latitude: safeLat(d.latitude),
      longitude: safeLng(d.longitude),
      locationLabel: typeof d.locationLabel === 'string' ? d.locationLabel : null,
      updatedAt: parseTimestamp(d.updatedAt)
    };
  } catch (err) {
    const code = extractFirestoreErrorCode(err);
    if (code.includes('permission-denied') || code.includes('not-found')) {
      return null;
    }
    throw err;
  }
}

export async function getAnimalPrivateContacts(
  db: Firestore,
  animalId: string
): Promise<PrivateAnimalContacts | null> {
  const cleanId = animalId.trim();
  if (!cleanId) return null;
  try {
    const snap = await getDocFromServer(doc(db, 'animals', cleanId, 'private', 'contacts'));
    if (!snap.exists()) return null;
    const d = snap.data({ serverTimestamps: 'estimate' }) ?? {};
    return {
      adopterName: typeof d.adopterName === 'string' ? d.adopterName : null,
      adopterPhone: typeof d.adopterPhone === 'string' ? d.adopterPhone : null,
      adopterAddress: typeof d.adopterAddress === 'string' ? d.adopterAddress : null,
      fosterName: typeof d.fosterName === 'string' ? d.fosterName : null,
      fosterPhone: typeof d.fosterPhone === 'string' ? d.fosterPhone : null,
      fosterAddress: typeof d.fosterAddress === 'string' ? d.fosterAddress : null,
      updatedAt: parseTimestamp(d.updatedAt)
    };
  } catch (err) {
    const code = extractFirestoreErrorCode(err);
    if (code.includes('permission-denied') || code.includes('not-found')) {
      return null;
    }
    throw err;
  }
}

/**
 * Claims an unowned active animal card into the actor's team.
 * Strictly updates ONLY teamId + audit timestamps (never alters isPrivate or isArchived).
 */
export async function claimAnimalToTeam(
  db: Firestore,
  actor: UserProfile,
  animalId: string,
  teamId: string,
  callbacks: OfflineWriteCallbacks,
  cache: PawGuardV1Cache = pawGuardV1Cache
): Promise<void> {
  if (!isValidTeamId(teamId)) {
    throw new Error('Invalid teamId');
  }
  const actorName = (actor.displayName || 'Rescuer').trim().slice(0, 80);
  const batch = writeBatch(db);
  batch.update(doc(db, 'animals', animalId), {
    teamId,
    updatedByUid: actor.uid,
    updatedByName: actorName,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateLogId()), {
    actorUid: actor.uid,
    actorName,
    actorRole: actor.role,
    action: 'ANIMAL_UPDATED',
    targetId: animalId,
    targetName: animalId.slice(0, 120),
    details: `Claimed into team ${teamId}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await commitBatchWithOfflineSupport(batch, callbacks);
  cache.invalidateAnimalLists();
}

/**
 * Releases an animal card from its team, explicitly writing `teamId: null` and `isPrivate: false`.
 */
export async function releaseAnimalFromTeam(
  db: Firestore,
  actor: UserProfile,
  animalId: string,
  callbacks: OfflineWriteCallbacks,
  cache: PawGuardV1Cache = pawGuardV1Cache
): Promise<void> {
  const actorName = (actor.displayName || 'Rescuer').trim().slice(0, 80);
  const batch = writeBatch(db);
  batch.update(doc(db, 'animals', animalId), {
    teamId: null,
    isPrivate: false,
    updatedByUid: actor.uid,
    updatedByName: actorName,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateLogId()), {
    actorUid: actor.uid,
    actorName,
    actorRole: actor.role,
    action: 'ANIMAL_UPDATED',
    targetId: animalId,
    targetName: animalId.slice(0, 120),
    details: 'Released from team to public registry',
    createdAt: serverTimestamp()
  });
  await commitBatchWithOfflineSupport(batch, callbacks);
  cache.invalidateAnimalLists();
}

/**
 * Soft-archives a duplicate/resolved card (`isArchived: true`) without physical deletion.
 */
export async function markDuplicate(
  db: Firestore,
  actor: UserProfile,
  animalId: string,
  animalName: string,
  callbacks: OfflineWriteCallbacks,
  cache: PawGuardV1Cache = pawGuardV1Cache
): Promise<void> {
  const actorName = (actor.displayName || 'Rescuer').trim().slice(0, 80);
  const batch = writeBatch(db);
  batch.update(doc(db, 'animals', animalId), {
    isArchived: true,
    updatedByUid: actor.uid,
    updatedByName: actorName,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateLogId()), {
    actorUid: actor.uid,
    actorName,
    actorRole: actor.role,
    action: 'ANIMAL_ARCHIVED',
    targetId: animalId,
    targetName: animalName.trim().slice(0, 120),
    details: 'Archived card as duplicate/inactive',
    createdAt: serverTimestamp()
  });
  await commitBatchWithOfflineSupport(batch, callbacks);
  cache.invalidateAnimalLists();
}

/**
 * Restores a soft-archived card (`isArchived: false`) for undo snackbar or admin restore.
 */
export async function restoreAnimal(
  db: Firestore,
  actor: UserProfile,
  animalId: string,
  animalName: string,
  callbacks: OfflineWriteCallbacks,
  cache: PawGuardV1Cache = pawGuardV1Cache
): Promise<void> {
  const actorName = (actor.displayName || 'Rescuer').trim().slice(0, 80);
  const batch = writeBatch(db);
  batch.update(doc(db, 'animals', animalId), {
    isArchived: false,
    updatedByUid: actor.uid,
    updatedByName: actorName,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateLogId()), {
    actorUid: actor.uid,
    actorName,
    actorRole: actor.role,
    action: 'ANIMAL_UNARCHIVED',
    targetId: animalId,
    targetName: animalName.trim().slice(0, 120),
    details: 'Restored archived card',
    createdAt: serverTimestamp()
  });
  await commitBatchWithOfflineSupport(batch, callbacks);
  cache.invalidateAnimalLists();
}

/** Admin bounded user listing (protects Spark read quota). */
export async function listUsersForAdminBounded(
  db: Firestore,
  pageLimit: number = ADMIN_BOUNDED_PAGE_LIMIT
): Promise<UserProfile[]> {
  const safeLimit = Math.max(1, Math.min(ADMIN_BOUNDED_PAGE_LIMIT, pageLimit));
  const snap = await getDocs(query(collection(db, 'users'), limit(safeLimit)));
  return snap.docs.map(parseUserDoc).sort((a, b) => a.displayName.localeCompare(b.displayName));
}

/** Admin exact-email user lookup (1-doc bounded read). */
export async function findUserByExactEmailForAdmin(
  db: Firestore,
  email: string
): Promise<UserProfile | null> {
  const cleanEmail = email.trim().toLowerCase();
  if (!cleanEmail) return null;
  const snap = await getDocs(
    query(collection(db, 'users'), where('email', '==', cleanEmail), limit(1))
  );
  if (snap.empty) return null;
  return parseUserDoc(snap.docs[0]);
}

/** Admin bounded archived animals listing (`isArchived == true`, max 50). */
export async function listArchivedAnimalsForAdmin(
  db: Firestore,
  pageLimit: number = MAP_QUERY_PAGE_LIMIT
): Promise<AnimalRecord[]> {
  const safeLimit = Math.max(1, Math.min(MAP_QUERY_PAGE_LIMIT, pageLimit));
  const snap = await getDocs(
    query(
      collection(db, 'animals'),
      where('isArchived', '==', true),
      orderBy('updatedAt', 'desc'),
      limit(safeLimit)
    )
  );
  return snap.docs.map(parseAnimalDoc);
}

/** Admin creates a new team (`teams/{teamId}`), strictly without PII/contacts. */
export async function createTeam(
  db: Firestore,
  adminActor: UserProfile,
  teamId: string,
  name: string,
  cache: PawGuardV1Cache = pawGuardV1Cache
): Promise<void> {
  if (!isValidTeamId(teamId)) {
    throw new Error('Invalid teamId format (expected ^[a-z0-9_]{2,40}$).');
  }
  const cleanName = name.trim();
  if (cleanName.length < 2 || cleanName.length > 80) {
    throw new Error('Team name must be between 2 and 80 characters.');
  }
  const actorName = (adminActor.displayName || 'Admin').trim().slice(0, 80);
  const batch = writeBatch(db);
  batch.set(doc(db, 'teams', teamId), {
    name: cleanName,
    isActive: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateLogId()), {
    actorUid: adminActor.uid,
    actorName,
    actorRole: adminActor.role,
    action: 'TEAM_CREATED',
    targetId: teamId,
    targetName: cleanName.slice(0, 120),
    details: `Created team ${teamId}`,
    createdAt: serverTimestamp()
  });
  await batch.commit();
  cache.invalidateTeams();
}

/** Admin updates team name or soft-deactivates/reactivates team (`isActive`). */
export async function updateTeam(
  db: Firestore,
  adminActor: UserProfile,
  teamId: string,
  name: string,
  isActive: boolean,
  cache: PawGuardV1Cache = pawGuardV1Cache
): Promise<void> {
  if (!isValidTeamId(teamId)) {
    throw new Error('Invalid teamId format.');
  }
  const cleanName = name.trim();
  if (cleanName.length < 2 || cleanName.length > 80) {
    throw new Error('Team name must be between 2 and 80 characters.');
  }
  const actorName = (adminActor.displayName || 'Admin').trim().slice(0, 80);
  const batch = writeBatch(db);
  batch.update(doc(db, 'teams', teamId), {
    name: cleanName,
    isActive: Boolean(isActive),
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateLogId()), {
    actorUid: adminActor.uid,
    actorName,
    actorRole: adminActor.role,
    action: 'TEAM_UPDATED',
    targetId: teamId,
    targetName: cleanName.slice(0, 120),
    details: isActive ? `Updated team ${teamId}` : `Deactivated team ${teamId}`,
    createdAt: serverTimestamp()
  });
  await batch.commit();
  cache.invalidateTeams();
}

/** Admin updates `users/{uid}.teamIds` — always writes an explicit `string[]` (max 50). */
export async function updateUserTeams(
  db: Firestore,
  adminActor: UserProfile,
  targetUser: UserProfile,
  teamIds: readonly string[],
  cache: PawGuardV1Cache = pawGuardV1Cache
): Promise<void> {
  const sanitized = Array.from(new Set(teamIds.filter((id) => isValidTeamId(id)))).slice(
    0,
    MAX_TEAMS_LIMIT
  );
  const actorName = (adminActor.displayName || 'Admin').trim().slice(0, 80);
  const batch = writeBatch(db);
  batch.update(doc(db, 'users', targetUser.uid), {
    teamIds: sanitized,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateLogId()), {
    actorUid: adminActor.uid,
    actorName,
    actorRole: adminActor.role,
    action: 'USER_TEAMS_UPDATED',
    targetId: targetUser.uid,
    targetName: (targetUser.displayName || targetUser.email || targetUser.uid).slice(0, 120),
    details: `Teams updated (${sanitized.length})`,
    createdAt: serverTimestamp()
  });
  await batch.commit();
  if (targetUser.uid === adminActor.uid) {
    cache.syncSession(adminActor.uid, sanitized);
  }
}
