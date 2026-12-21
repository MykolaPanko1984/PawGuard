import { User } from 'firebase/auth';
import {
  DocumentData,
  DocumentSnapshot,
  Firestore,
  QueryDocumentSnapshot,
  Timestamp,
  Unsubscribe,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocFromCache,
  getDocsFromCache,
  limit,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
  WriteBatch
} from 'firebase/firestore';
import {
  ActivityAction,
  ActivityLog,
  AnimalMedia,
  AnimalRecord,
  AnimalSex,
  AnimalSpecies,
  AnimalStatus,
  AppLanguage,
  MAX_COVER_BASE64_RULE_CHARS,
  MAX_MEDIA_BASE64_RULE_CHARS,
  MAX_MEDICAL_CARD_IMAGES,
  MAX_PET_PHOTOS,
  MediaType,
  PendingPhotoDraft,
  REGISTRY_SCOPE_PUBLIC,
  RecordDateEntry,
  SterilizationStatus,
  UserProfile,
  UserRole,
  UserStatus,
  buildNextUpdateHistory,
  isApprovedVolunteerOrAdmin,
  isBootstrappedAdminEmail,
  isProtectedAdminEmail,
  isValidTeamId,
  normalizeEarTagId,
  normalizeRecordHistoryAction,
  resolveInitialSignupRole,
  resolveInitialSignupStatus,
  resolveSterilizationStatus,
  resolveUserStatus,
  safeLat,
  safeLng,
  sanitizeAnimalTags,
  syncSterilizationTags
} from '../types/models';
import { computePublicGeohash6, roundPublicCoordinates } from '../utils/geoV1';
import { pawGuardV1Cache } from './v1Cache';

export interface AnimalsSnapshotPayload {
  animals: AnimalRecord[];
  isFromCache: boolean;
  hasPendingWrites: boolean;
}

export interface AnimalEditorPayload {
  name: string;
  species: AnimalSpecies;
  status: AnimalStatus;
  shelterName: string;
  adopterName: string;
  adopterPhone: string;
  adopterAddress: string;
  fosterName: string;
  fosterPhone: string;
  fosterAddress: string;
  age: string;
  sex: AnimalSex;
  sterilizationStatus: SterilizationStatus;
  tagNumber: string;
  tags: string[];
  healthNotes: string;
  vaccinations: string[];
  urgentAdoption: boolean;
  urgentReason: string;
  latitude: number;
  longitude: number;
  locationLabel: string;
  teamId?: string | null;
  isPrivate?: boolean;
  videoLink?: string | null;
  clearMedicalCard?: boolean;
}

function generateDocId(prefix: string): string {
  const rand =
    typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
      ? crypto.randomUUID().replace(/-/g, '')
      : `${Date.now()}_${Math.random().toString(36).slice(2, 12)}`;
  return `${prefix}_${rand}`.replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 120);
}

function resolveDisplayName(user: User): string {
  const name = user.displayName?.trim();
  if (name) return name.slice(0, 80);
  const emailPrefix = user.email?.split('@')[0]?.trim();
  if (emailPrefix) return emailPrefix.slice(0, 80);
  return 'Rescuer';
}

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

export function parseUserDoc(snap: DocumentSnapshot<DocumentData>): UserProfile {
  const d = snap.data({ serverTimestamps: 'estimate' }) ?? {};
  const email = String(d.email ?? '');
  const isProtected = isProtectedAdminEmail(email);
  const rawRole = String(d.role ?? 'volunteer').toLowerCase();
  const parsedRole: UserRole =
    rawRole === 'admin' || rawRole === 'volunteer' || rawRole === 'viewer' ? rawRole : 'volunteer';
  const role: UserRole = isProtected ? 'admin' : parsedRole;
  const status: UserStatus = resolveUserStatus(d.status, email);
  const lang: AppLanguage = d.preferredLanguage === 'uk' ? 'uk' : 'en';
  const rawDisplayName = typeof d.displayName === 'string' ? d.displayName.trim() : '';
  const teamIds = Array.isArray(d.teamIds)
    ? d.teamIds.filter((id): id is string => typeof id === 'string' && isValidTeamId(id))
    : [];
  return {
    id: snap.id,
    uid: String(d.uid ?? snap.id),
    displayName: rawDisplayName || 'Rescuer',
    email,
    role,
    status,
    teamIds,
    statusUpdatedBy: typeof d.statusUpdatedBy === 'string' ? d.statusUpdatedBy : null,
    statusUpdatedAt: parseTimestamp(d.statusUpdatedAt),
    blockReason: typeof d.blockReason === 'string' ? d.blockReason : null,
    preferredLanguage: lang,
    createdAt: parseTimestamp(d.createdAt),
    updatedAt: parseTimestamp(d.updatedAt)
  };
}

export function parseAnimalDoc(snap: QueryDocumentSnapshot<DocumentData> | DocumentSnapshot<DocumentData>): AnimalRecord {
  const d = snap.data({ serverTimestamps: 'estimate' }) ?? {};
  const species: AnimalSpecies = d.species === 'CAT' ? 'CAT' : 'DOG';
  const status: AnimalStatus =
    d.status === 'PLACED' ||
    d.status === 'IN_SHELTER' ||
    d.status === 'IN_FOSTER' ||
    d.status === 'ON_STREET'
      ? d.status
      : 'ON_STREET';
  const sex: AnimalSex = d.sex === 'MALE' || d.sex === 'FEMALE' ? d.sex : 'UNKNOWN';

  const rawHistory = Array.isArray(d.updateHistory) ? d.updateHistory : [];
  const updateHistory: RecordDateEntry[] = rawHistory
    .filter((entry): entry is Record<string, unknown> => Boolean(entry && typeof entry === 'object'))
    .map((entry) => ({
      timestamp: parseTimestamp(entry.timestamp),
      updatedByUid: String(entry.updatedByUid ?? ''),
      updatedByName: String(entry.updatedByName ?? 'Rescuer'),
      action: normalizeRecordHistoryAction(String(entry.action ?? 'UPDATED'))
    }));

  const tags = Array.isArray(d.tags) ? d.tags.map((t) => String(t)) : [];
  const sterilizationStatus = resolveSterilizationStatus(d.sterilizationStatus, tags);
  const rawTeamId = typeof d.teamId === 'string' && isValidTeamId(d.teamId) ? d.teamId : null;

  return {
    id: snap.id,
    registryScope: String(d.registryScope ?? REGISTRY_SCOPE_PUBLIC),
    name: String(d.name ?? ''),
    species,
    status,
    shelterName: String(d.shelterName ?? ''),
    adopterName: String(d.adopterName ?? ''),
    adopterPhone: String(d.adopterPhone ?? ''),
    adopterAddress: String(d.adopterAddress ?? ''),
    fosterName: String(d.fosterName ?? ''),
    fosterPhone: String(d.fosterPhone ?? ''),
    fosterAddress: String(d.fosterAddress ?? ''),
    age: String(d.age ?? ''),
    sex,
    sterilizationStatus,
    tagNumber: String(d.tagNumber ?? ''),
    tags,
    healthNotes: String(d.healthNotes ?? ''),
    vaccinations: Array.isArray(d.vaccinations) ? d.vaccinations.map((v) => String(v)) : [],
    urgentAdoption: Boolean(d.urgentAdoption),
    urgentReason: String(d.urgentReason ?? ''),
    latitude: safeLat(d.latitude),
    longitude: safeLng(d.longitude),
    geohash: typeof d.geohash === 'string' ? d.geohash : '',
    locationLabel: String(d.locationLabel ?? ''),
    teamId: rawTeamId,
    isPrivate: Boolean(d.isPrivate) && rawTeamId !== null,
    isArchived: Boolean(d.isArchived),
    medicalCardName: typeof d.medicalCardName === 'string' ? d.medicalCardName : null,
    medicalCardMimeType: typeof d.medicalCardMimeType === 'string' ? d.medicalCardMimeType : null,
    medicalCardSummary: typeof d.medicalCardSummary === 'string' ? d.medicalCardSummary : null,
    coverPhotoBase64: typeof d.coverPhotoBase64 === 'string' ? d.coverPhotoBase64 : null,
    photoCount: typeof d.photoCount === 'number' ? d.photoCount : 0,
    videoCount: typeof d.videoCount === 'number' ? d.videoCount : 0,
    videoLink: typeof d.videoLink === 'string' ? d.videoLink : null,
    createdByUid: String(d.createdByUid ?? ''),
    createdByName: String(d.createdByName ?? ''),
    createdByEmail: String(d.createdByEmail ?? ''),
    createdByApprovedUser: d.createdByApprovedUser !== false,
    updatedByUid: String(d.updatedByUid ?? ''),
    updatedByName: String(d.updatedByName ?? ''),
    createdAt: parseTimestamp(d.createdAt),
    updatedAt: parseTimestamp(d.updatedAt),
    updateHistory
  };
}

function parseMediaDoc(snap: QueryDocumentSnapshot<DocumentData>): AnimalMedia {
  const d = snap.data({ serverTimestamps: 'estimate' }) ?? {};
  const mediaType: MediaType =
    d.mediaType === 'VIDEO' || d.mediaType === 'MEDICAL_CARD' ? d.mediaType : 'PHOTO';
  return {
    id: snap.id,
    animalId: String(d.animalId ?? ''),
    registryScope: String(d.registryScope ?? REGISTRY_SCOPE_PUBLIC),
    mediaType,
    fileName: String(d.fileName ?? 'photo.jpg'),
    mimeType: String(d.mimeType ?? 'image/jpeg'),
    dataBase64: typeof d.dataBase64 === 'string' ? d.dataBase64 : null,
    externalUrl: typeof d.externalUrl === 'string' ? d.externalUrl : null,
    localUri: typeof d.localUri === 'string' ? d.localUri : null,
    durationSec: typeof d.durationSec === 'number' ? d.durationSec : null,
    uploadedByUid: String(d.uploadedByUid ?? ''),
    createdAt: parseTimestamp(d.createdAt)
  };
}

function parseActivityDoc(snap: QueryDocumentSnapshot<DocumentData>): ActivityLog {
  const d = snap.data({ serverTimestamps: 'estimate' }) ?? {};
  const rawRole = String(d.actorRole ?? 'volunteer').toLowerCase();
  const actorRole: UserRole =
    rawRole === 'admin' || rawRole === 'volunteer' || rawRole === 'viewer' ? rawRole : 'volunteer';
  return {
    id: snap.id,
    actorUid: String(d.actorUid ?? ''),
    actorName: String(d.actorName ?? 'Rescuer'),
    actorRole,
    action: String(d.action ?? 'ANIMAL_UPDATED') as ActivityAction,
    targetId: String(d.targetId ?? ''),
    targetName: String(d.targetName ?? ''),
    details: String(d.details ?? ''),
    createdAt: parseTimestamp(d.createdAt)
  };
}

export const MAX_ANIMALS_QUERY_LIMIT = 50;
const MAX_ACTIVITY_LOGS_QUERY_LIMIT = 60;
const MAX_USERS_QUERY_LIMIT = 200;

export function isQuotaExceededError(error: unknown): boolean {
  if (!error || typeof error !== 'object') {
    return typeof error === 'string' && /RESOURCE_EXHAUSTED|quota.*exceeded/i.test(error);
  }
  const err = error as { code?: unknown; message?: unknown };
  if (typeof err.code === 'string' && err.code.toLowerCase().includes('resource-exhausted')) {
    return true;
  }
  if (
    typeof err.message === 'string' &&
    /RESOURCE_EXHAUSTED|quota\s+(limit\s+)?exceeded/i.test(err.message)
  ) {
    return true;
  }
  return false;
}

export interface UserProfileBootstrapResult {
  profile: UserProfile;
  isNewUser: boolean;
}

/**
 * Ensures /users/{uid} exists matching firestore.rules and reports whether a brand-new
 * profile document was just created (`isNewUser: true`):
 * - Checks local IndexedDB cache first to save daily read quota and keep boot working if quota is hit.
 * - Bootstrapped admin emails (punkfranuk@gmail.com, testtraveler23@gmail.com) with verified email
 *   get role='admin' + status='approved' (and self-heal if stale).
 * - All other new users start as role='volunteer' + status='pending'.
 * - Legacy docs missing `status` are grandfathered as 'approved' in parseUserDoc.
 */
export async function ensureUserProfileWithMeta(
  db: Firestore,
  user: User,
  preferredLanguage: AppLanguage
): Promise<UserProfileBootstrapResult> {
  const ref = doc(db, 'users', user.uid);
  const isBootstrapped = isBootstrappedAdminEmail(user.email, user.emailVerified);

  // Cache-first check avoids duplicate startup read (observeUserProfile syncs live updates)
  try {
    const cached = await getDocFromCache(ref);
    if (cached.exists()) {
      const raw = cached.data() ?? {};
      const parsed = parseUserDoc(cached);
      const needsHeal = isBootstrapped && (raw.role !== 'admin' || raw.status !== 'approved');
      if (!needsHeal) {
        return { profile: parsed, isNewUser: false };
      }
    }
  } catch {
    // Cache miss — fall through to network
  }

  let snap: DocumentSnapshot<DocumentData>;
  try {
    snap = await getDoc(ref);
  } catch (err) {
    if (isQuotaExceededError(err)) {
      const lang: AppLanguage = preferredLanguage === 'uk' ? 'uk' : 'en';
      return {
        profile: {
          id: user.uid,
          uid: user.uid,
          displayName: resolveDisplayName(user),
          email: (user.email ?? '').slice(0, 150),
          role: isBootstrapped ? 'admin' : 'viewer',
          status: isBootstrapped ? 'approved' : 'pending',
          statusUpdatedBy: null,
          statusUpdatedAt: null,
          blockReason: null,
          preferredLanguage: lang,
          createdAt: null,
          updatedAt: null
        },
        isNewUser: false
      };
    }
    throw err;
  }

  if (snap.exists()) {
    const raw = snap.data() ?? {};
    const parsed = parseUserDoc(snap);
    if (isBootstrapped && (raw.role !== 'admin' || raw.status !== 'approved')) {
      try {
        await updateDoc(ref, {
          role: 'admin',
          status: 'approved',
          updatedAt: serverTimestamp()
        });
      } catch {
        // Non-fatal if offline; parseUserDoc already resolves protected admin role/status
      }
      return {
        profile: {
          ...parsed,
          role: 'admin',
          status: 'approved',
          blockReason: null
        },
        isNewUser: false
      };
    }
    return { profile: parsed, isNewUser: false };
  }

  const initialRole = resolveInitialSignupRole(user.email, user.emailVerified);
  const initialStatus = resolveInitialSignupStatus(user.email, user.emailVerified);
  const displayName = resolveDisplayName(user);
  const email = (user.email ?? '').slice(0, 150);
  const lang: AppLanguage = preferredLanguage === 'uk' ? 'uk' : 'en';

  await setDoc(ref, {
    uid: user.uid,
    displayName,
    email,
    role: initialRole,
    status: initialStatus,
    teamIds: [],
    preferredLanguage: lang,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  pawGuardV1Cache.syncSession(user.uid, []);

  return {
    profile: {
      id: user.uid,
      uid: user.uid,
      displayName,
      email,
      role: initialRole,
      status: initialStatus,
      teamIds: [],
      statusUpdatedBy: null,
      statusUpdatedAt: null,
      blockReason: null,
      preferredLanguage: lang,
      createdAt: Timestamp.now(),
      updatedAt: Timestamp.now()
    },
    isNewUser: true
  };
}

export async function ensureUserProfile(
  db: Firestore,
  user: User,
  preferredLanguage: AppLanguage
): Promise<UserProfile> {
  const result = await ensureUserProfileWithMeta(db, user, preferredLanguage);
  return result.profile;
}

export function observeUserProfile(
  db: Firestore,
  uid: string,
  onNext: (profile: UserProfile | null) => void,
  onError: (err: Error) => void
): Unsubscribe {
  return onSnapshot(
    doc(db, 'users', uid),
    (snap) => {
      const parsed = snap.exists() ? parseUserDoc(snap) : null;
      pawGuardV1Cache.syncSession(uid, parsed?.teamIds ?? []);
      onNext(parsed);
    },
    (err) => onError(err)
  );
}

function sortAnimalsDesc(animals: AnimalRecord[]): AnimalRecord[] {
  return animals.sort(
    (a, b) =>
      (b.updatedAt?.seconds ?? b.createdAt?.seconds ?? 0) -
      (a.updatedAt?.seconds ?? a.createdAt?.seconds ?? 0)
  );
}

function mergeAnimalLists(publicList: AnimalRecord[], privateList: AnimalRecord[]): AnimalRecord[] {
  const merged = new Map<string, AnimalRecord>();
  for (const animal of publicList) {
    merged.set(animal.id, animal);
  }
  for (const animal of privateList) {
    merged.set(animal.id, animal);
  }
  return sortAnimalsDesc(Array.from(merged.values()));
}

export async function getCachedAnimals(
  db: Firestore,
  options: { includePrivate?: boolean } = {}
): Promise<AnimalRecord[]> {
  try {
    const publicQuery = query(
      collection(db, 'animals'),
      where('isArchived', '==', false),
      where('isPrivate', '==', false),
      orderBy('updatedAt', 'desc'),
      limit(MAX_ANIMALS_QUERY_LIMIT)
    );
    const publicSnap = await getDocsFromCache(publicQuery);
    const publicAnimals = publicSnap.docs.map(parseAnimalDoc);
    if (!options.includePrivate) {
      return sortAnimalsDesc(publicAnimals);
    }
    let privateAnimals: AnimalRecord[] = [];
    try {
      const privateQuery = query(
        collection(db, 'animals'),
        where('isArchived', '==', false),
        where('isPrivate', '==', true),
        orderBy('updatedAt', 'desc'),
        limit(MAX_ANIMALS_QUERY_LIMIT)
      );
      const privateSnap = await getDocsFromCache(privateQuery);
      privateAnimals = privateSnap.docs.map(parseAnimalDoc);
    } catch {
      // Private cache miss is non-fatal; still return cached public records.
    }
    return mergeAnimalLists(publicAnimals, privateAnimals);
  } catch {
    return [];
  }
}

export function observeAnimals(
  db: Firestore,
  onNext: (result: AnimalsSnapshotPayload) => void,
  onError: (err: Error) => void,
  options: { includePrivate?: boolean } = {}
): Unsubscribe {
  const publicQuery = query(
    collection(db, 'animals'),
    where('isArchived', '==', false),
    where('isPrivate', '==', false),
    orderBy('updatedAt', 'desc'),
    limit(MAX_ANIMALS_QUERY_LIMIT)
  );

  if (!options.includePrivate) {
    return onSnapshot(
      publicQuery,
      { includeMetadataChanges: true },
      (snap) => {
        onNext({
          animals: sortAnimalsDesc(snap.docs.map(parseAnimalDoc)),
          isFromCache: snap.metadata.fromCache,
          hasPendingWrites: snap.metadata.hasPendingWrites
        });
      },
      (err) => onError(err)
    );
  }

  const privateQuery = query(
    collection(db, 'animals'),
    where('isArchived', '==', false),
    where('isPrivate', '==', true),
    orderBy('updatedAt', 'desc'),
    limit(MAX_ANIMALS_QUERY_LIMIT)
  );

  let publicAnimals: AnimalRecord[] = [];
  let privateAnimals: AnimalRecord[] = [];
  let hasPublic = false;
  let hasPrivate = false;
  let publicFromCache = false;
  let privateFromCache = false;
  let publicPendingWrites = false;
  let privatePendingWrites = false;

  const emitMerged = () => {
    if (!hasPublic && !hasPrivate) return;
    onNext({
      animals: mergeAnimalLists(publicAnimals, privateAnimals),
      isFromCache:
        (hasPublic && publicFromCache) || (hasPrivate && privateFromCache),
      hasPendingWrites:
        (hasPublic && publicPendingWrites) || (hasPrivate && privatePendingWrites)
    });
  };

  const unsubPublic = onSnapshot(
    publicQuery,
    { includeMetadataChanges: true },
    (snap) => {
      publicAnimals = snap.docs.map(parseAnimalDoc);
      hasPublic = true;
      publicFromCache = snap.metadata.fromCache;
      publicPendingWrites = snap.metadata.hasPendingWrites;
      emitMerged();
    },
    (err) => onError(err)
  );

  const unsubPrivate = onSnapshot(
    privateQuery,
    { includeMetadataChanges: true },
    (snap) => {
      privateAnimals = snap.docs.map(parseAnimalDoc);
      hasPrivate = true;
      privateFromCache = snap.metadata.fromCache;
      privatePendingWrites = snap.metadata.hasPendingWrites;
      emitMerged();
    },
    (err) => {
      if (isQuotaExceededError(err)) {
        onError(err);
      } else {
        console.warn('Admin private animals listener warning:', err);
      }
    }
  );

  return () => {
    unsubPublic();
    unsubPrivate();
  };
}

export function observeAnimalMedia(
  db: Firestore,
  animalId: string,
  onNext: (media: AnimalMedia[]) => void,
  onError: (err: Error) => void
): Unsubscribe {
  const q = query(
    collection(db, 'animals', animalId, 'media'),
    where('registryScope', '==', REGISTRY_SCOPE_PUBLIC),
    limit(20)
  );
  return onSnapshot(
    q,
    (snap) => {
      const items = snap.docs
        .map(parseMediaDoc)
        .sort((a, b) => (a.createdAt?.seconds ?? 0) - (b.createdAt?.seconds ?? 0));
      onNext(items);
    },
    (err) => onError(err)
  );
}

/**
 * Strictly obeys firestore.rules line 293:
 * Admins may list all activity_logs; non-admins MUST filter by actorUid == uid.
 * Applies server-side limit to avoid exhausting daily free-tier read quotas.
 */
export function observeActivityLogs(
  db: Firestore,
  uid: string,
  isAdmin: boolean,
  onNext: (logs: ActivityLog[]) => void,
  onError: (err: Error) => void
): Unsubscribe {
  const baseCol = collection(db, 'activity_logs');
  const q = isAdmin
    ? query(baseCol, orderBy('createdAt', 'desc'), limit(MAX_ACTIVITY_LOGS_QUERY_LIMIT))
    : query(baseCol, where('actorUid', '==', uid), limit(MAX_ACTIVITY_LOGS_QUERY_LIMIT));
  return onSnapshot(
    q,
    (snap) => {
      const logs = snap.docs
        .map(parseActivityDoc)
        .sort((a, b) => (b.createdAt?.seconds ?? 0) - (a.createdAt?.seconds ?? 0));
      onNext(logs);
    },
    (err) => onError(err)
  );
}

/**
 * Strictly obeys firestore.rules line 177:
 * Only call this when the authenticated user has role === 'admin'.
 */
export function observeAllUsersForAdmin(
  db: Firestore,
  onNext: (users: UserProfile[]) => void,
  onError: (err: Error) => void
): Unsubscribe {
  const q = query(collection(db, 'users'), limit(MAX_USERS_QUERY_LIMIT));
  return onSnapshot(
    q,
    (snap) => {
      const users = snap.docs
        .map(parseUserDoc)
        .sort((a, b) => a.displayName.localeCompare(b.displayName));
      onNext(users);
    },
    (err) => onError(err)
  );
}

/**
 * Observes approved volunteers & admins for the volunteer filter dropdown.
 * Strictly obeys firestore.rules: requires status == 'approved' filter and approved caller.
 */
export function observeApprovedDirectoryUsers(
  db: Firestore,
  onNext: (users: UserProfile[]) => void,
  onError: (err: Error) => void
): Unsubscribe {
  const q = query(
    collection(db, 'users'),
    where('status', '==', 'approved'),
    limit(MAX_USERS_QUERY_LIMIT)
  );
  return onSnapshot(
    q,
    (snap) => {
      const users = snap.docs
        .map(parseUserDoc)
        .filter((u) => isApprovedVolunteerOrAdmin(u))
        .sort((a, b) => a.displayName.localeCompare(b.displayName));
      onNext(users);
    },
    (err) => onError(err)
  );
}

function buildSanitizedVaccinations(raw: string[]): string[] {
  return raw
    .map((v) => v.trim())
    .filter((v) => v.length > 0)
    .slice(0, 30);
}

/**
 * In the Firestore Web SDK with persistentLocalCache, `batch.commit()` writes to
 * IndexedDB and triggers local `onSnapshot` listeners immediately, but its Promise
 * only resolves after server acknowledgement. When offline (`navigator.onLine === false`),
 * kick off the commit and resolve after yielding a tick so the UI can close the modal
 * and display the queued record + PendingWritesWarningBanner until network returns.
 */
export interface OfflineWriteCallbacks {
  onAcknowledged?: () => void;
  onFailure: (error: Error) => void;
}

export async function commitBatchWithOfflineSupport(
  batch: Pick<WriteBatch, 'commit'>,
  callbacks: OfflineWriteCallbacks
): Promise<void> {
  const commitPromise = batch.commit();
  if (typeof navigator !== 'undefined' && navigator.onLine === false) {
    void commitPromise.then(
      () => callbacks.onAcknowledged?.(),
      (error: unknown) => {
        callbacks.onFailure(
          error instanceof Error ? error : new Error(String(error))
        );
      }
    );
    await new Promise((resolve) => setTimeout(resolve, 0));
    return;
  }
  await commitPromise;
}

/**
 * Atomically creates /animals/{animalId}, up to 3 /media/{mediaId} docs, and an activity log
 * inside one WriteBatch so `existsAfter(/animals/{animalId})` always holds online and offline.
 */
export async function createAnimalWithMedia(
  db: Firestore,
  actor: UserProfile,
  payload: AnimalEditorPayload,
  newPhotos: PendingPhotoDraft[],
  callbacks: OfflineWriteCallbacks,
  newMedicalDocs: PendingPhotoDraft[] = []
): Promise<string> {
  const animalId = generateDocId('animal');
  const safePhotos = newPhotos.slice(0, MAX_PET_PHOTOS);
  const safeMedicalDocs = newMedicalDocs
    .filter((docDraft) => docDraft.galleryBase64.length <= MAX_MEDIA_BASE64_RULE_CHARS)
    .slice(0, MAX_MEDICAL_CARD_IMAGES);
  const firstCover =
    safePhotos[0]?.coverBase64 && safePhotos[0].coverBase64.length <= MAX_COVER_BASE64_RULE_CHARS
      ? safePhotos[0].coverBase64
      : null;

  const cleanName = payload.name.trim().slice(0, 80);
  const sterilizationStatus: SterilizationStatus = resolveSterilizationStatus(
    payload.sterilizationStatus,
    payload.tags
  );
  const cleanTags = syncSterilizationTags(sanitizeAnimalTags(payload.tags), sterilizationStatus);
  const cleanVaccinations = buildSanitizedVaccinations(payload.vaccinations);
  const actorEmail = (actor.email ?? '').trim().toLowerCase().slice(0, 150);
  const actorName = (actor.displayName ?? '').trim().slice(0, 80) || 'Rescuer';

  const exactLat = safeLat(payload.latitude);
  const exactLng = safeLng(payload.longitude);
  const roundedCoords = roundPublicCoordinates(exactLat, exactLng);
  const geohash = computePublicGeohash6(exactLat, exactLng);
  const isApprovedActor = actor.status === 'approved';
  const resolvedTeamId =
    isApprovedActor && payload.teamId && isValidTeamId(payload.teamId) ? payload.teamId : null;
  const resolvedIsPrivate = resolvedTeamId !== null ? Boolean(payload.isPrivate) : false;
  const normalizedTag = normalizeEarTagId(payload.tagNumber);

  const adopterName = payload.status === 'PLACED' ? payload.adopterName.trim().slice(0, 120) : '';
  const adopterPhone = payload.status === 'PLACED' ? payload.adopterPhone.trim().slice(0, 40) : '';
  const adopterAddress = payload.status === 'PLACED' ? payload.adopterAddress.trim().slice(0, 250) : '';
  const fosterName = payload.status === 'IN_FOSTER' ? payload.fosterName.trim().slice(0, 120) : '';
  const fosterPhone = payload.status === 'IN_FOSTER' ? payload.fosterPhone.trim().slice(0, 40) : '';
  const fosterAddress = payload.status === 'IN_FOSTER' ? payload.fosterAddress.trim().slice(0, 250) : '';

  const batch = writeBatch(db);
  const animalRef = doc(db, 'animals', animalId);

  const animalDoc: Record<string, unknown> = {
    registryScope: REGISTRY_SCOPE_PUBLIC,
    name: cleanName,
    species: payload.species,
    status: payload.status,
    shelterName: payload.shelterName.trim().slice(0, 150),
    adopterName,
    adopterPhone,
    adopterAddress,
    fosterName,
    fosterPhone,
    fosterAddress,
    age: payload.age.trim().slice(0, 40),
    sex: payload.sex,
    sterilizationStatus,
    tagNumber: normalizedTag,
    tags: cleanTags,
    healthNotes: payload.healthNotes.trim().slice(0, 2000),
    vaccinations: cleanVaccinations,
    urgentAdoption: Boolean(payload.urgentAdoption),
    urgentReason: payload.urgentReason.trim().slice(0, 300),
    latitude: roundedCoords.latitude,
    longitude: roundedCoords.longitude,
    geohash,
    locationLabel: payload.locationLabel.trim().slice(0, 200),
    teamId: resolvedTeamId,
    isPrivate: resolvedIsPrivate,
    isArchived: false,
    coverPhotoBase64: firstCover,
    photoCount: safePhotos.length,
    videoCount: payload.videoLink?.trim() ? 1 : 0,
    videoLink: payload.videoLink?.trim() ? payload.videoLink.trim().slice(0, 500) : null,
    createdByUid: actor.uid,
    createdByName: actorName,
    createdByEmail: actorEmail,
    createdByApprovedUser: isApprovedActor,
    updatedByUid: actor.uid,
    updatedByName: actorName,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    updateHistory: []
  };

  if (safeMedicalDocs.length > 0) {
    animalDoc.medicalCardName = safeMedicalDocs[0].fileName.slice(0, 150);
    animalDoc.medicalCardMimeType = safeMedicalDocs[0].mimeType.slice(0, 80);
  }

  batch.set(animalRef, animalDoc);

  // Pending blind-drop users MUST NOT write private/location or private/contacts per firestore.rules.
  if (isApprovedActor) {
    batch.set(doc(db, 'animals', animalId, 'private', 'location'), {
      latitude: exactLat,
      longitude: exactLng,
      locationLabel: payload.locationLabel.trim().slice(0, 200) || null,
      updatedAt: serverTimestamp()
    });
    const hasPrivateContacts = Boolean(
      adopterName || adopterPhone || adopterAddress || fosterName || fosterPhone || fosterAddress
    );
    if (hasPrivateContacts) {
      batch.set(doc(db, 'animals', animalId, 'private', 'contacts'), {
        adopterName: adopterName || null,
        adopterPhone: adopterPhone || null,
        adopterAddress: adopterAddress || null,
        fosterName: fosterName || null,
        fosterPhone: fosterPhone || null,
        fosterAddress: fosterAddress || null,
        updatedAt: serverTimestamp()
      });
    }
  }

  for (const photo of safePhotos) {
    if (photo.galleryBase64.length > MAX_MEDIA_BASE64_RULE_CHARS) continue;
    const mediaId = generateDocId('media');
    batch.set(doc(db, 'animals', animalId, 'media', mediaId), {
      animalId,
      registryScope: REGISTRY_SCOPE_PUBLIC,
      mediaType: 'PHOTO',
      fileName: photo.fileName.slice(0, 150),
      mimeType: photo.mimeType.slice(0, 100),
      dataBase64: photo.galleryBase64,
      uploadedByUid: actor.uid,
      createdAt: serverTimestamp()
    });
  }

  for (const medDoc of safeMedicalDocs) {
    const mediaId = generateDocId('medcard');
    batch.set(doc(db, 'animals', animalId, 'media', mediaId), {
      animalId,
      registryScope: REGISTRY_SCOPE_PUBLIC,
      mediaType: 'MEDICAL_CARD',
      fileName: medDoc.fileName.slice(0, 150),
      mimeType: medDoc.mimeType.slice(0, 100),
      dataBase64: medDoc.galleryBase64,
      uploadedByUid: actor.uid,
      createdAt: serverTimestamp()
    });
  }

  const logId = generateDocId('log');
  batch.set(doc(db, 'activity_logs', logId), {
    actorUid: actor.uid,
    actorName,
    actorRole: actor.role,
    action: 'ANIMAL_CREATED',
    targetId: animalId,
    targetName: cleanName.slice(0, 120),
    details: `Created ${payload.species} (${payload.status}) via iPhone PWA`.slice(0, 500),
    createdAt: serverTimestamp()
  });

  await commitBatchWithOfflineSupport(batch, callbacks);
  pawGuardV1Cache.invalidateAnimalLists();
  return animalId;
}

/**
 * Updates an existing animal while preserving immutable creation fields and appending the prior
 * updatedAt + editor into updateHistory per docs/schema-contract.md.
 */
export async function updateAnimalWithMedia(
  db: Firestore,
  actor: UserProfile,
  existing: AnimalRecord,
  payload: AnimalEditorPayload,
  newPhotos: PendingPhotoDraft[],
  existingPhotoCount: number,
  callbacks: OfflineWriteCallbacks,
  removedMediaIds: string[] = [],
  coverPhotoOverride?: string | null,
  newMedicalDocs: PendingPhotoDraft[] = []
): Promise<void> {
  const remainingSlots = Math.max(0, MAX_PET_PHOTOS - existingPhotoCount);
  const safeNewPhotos = newPhotos.slice(0, remainingSlots);
  const safeNewMedicalDocs = newMedicalDocs
    .filter((docDraft) => docDraft.galleryBase64.length <= MAX_MEDIA_BASE64_RULE_CHARS)
    .slice(0, MAX_MEDICAL_CARD_IMAGES);
  const cleanName = payload.name.trim().slice(0, 80);
  const sterilizationStatus: SterilizationStatus = resolveSterilizationStatus(
    payload.sterilizationStatus,
    payload.tags
  );
  const cleanTags = syncSterilizationTags(sanitizeAnimalTags(payload.tags), sterilizationStatus);
  const cleanVaccinations = buildSanitizedVaccinations(payload.vaccinations);
  const nextHistory = buildNextUpdateHistory(existing, actor.uid, actor.displayName);
  const actorEmail = (actor.email ?? '').trim().toLowerCase().slice(0, 150);

  const fallbackNewCover =
    safeNewPhotos[0]?.coverBase64 &&
    safeNewPhotos[0].coverBase64.length <= MAX_COVER_BASE64_RULE_CHARS
      ? safeNewPhotos[0].coverBase64
      : null;
  const validCoverOverride =
    typeof coverPhotoOverride === 'string' &&
    coverPhotoOverride.length <= MAX_COVER_BASE64_RULE_CHARS
      ? coverPhotoOverride
      : null;
  const validExistingCover =
    existing.coverPhotoBase64 &&
    existing.coverPhotoBase64.length <= MAX_COVER_BASE64_RULE_CHARS
      ? existing.coverPhotoBase64
      : null;
  const coverPhotoBase64 =
    coverPhotoOverride !== undefined
      ? validCoverOverride ?? fallbackNewCover
      : validExistingCover ?? fallbackNewCover;

  const exactLat = safeLat(payload.latitude);
  const exactLng = safeLng(payload.longitude);
  const roundedCoords = roundPublicCoordinates(exactLat, exactLng);
  const geohash = computePublicGeohash6(exactLat, exactLng);
  const resolvedTeamId =
    payload.teamId !== undefined
      ? payload.teamId && isValidTeamId(payload.teamId)
        ? payload.teamId
        : null
      : existing.teamId && isValidTeamId(existing.teamId)
        ? existing.teamId
        : null;
  const resolvedIsPrivate =
    resolvedTeamId !== null
      ? payload.isPrivate !== undefined
        ? Boolean(payload.isPrivate)
        : Boolean(existing.isPrivate)
      : false;

  const statusChanged = existing.status !== payload.status;
  const batch = writeBatch(db);
  const animalRef = doc(db, 'animals', existing.id);

  const updatePayload: Record<string, unknown> = {
    name: cleanName,
    species: payload.species,
    status: payload.status,
    shelterName: payload.shelterName.trim().slice(0, 150),
    adopterName: payload.status === 'PLACED' ? payload.adopterName.trim().slice(0, 120) : '',
    adopterPhone: payload.status === 'PLACED' ? payload.adopterPhone.trim().slice(0, 40) : '',
    adopterAddress: payload.status === 'PLACED' ? payload.adopterAddress.trim().slice(0, 250) : '',
    fosterName: payload.status === 'IN_FOSTER' ? payload.fosterName.trim().slice(0, 120) : '',
    fosterPhone: payload.status === 'IN_FOSTER' ? payload.fosterPhone.trim().slice(0, 40) : '',
    fosterAddress: payload.status === 'IN_FOSTER' ? payload.fosterAddress.trim().slice(0, 250) : '',
    age: payload.age.trim().slice(0, 40),
    sex: payload.sex,
    sterilizationStatus,
    tagNumber: normalizeEarTagId(payload.tagNumber),
    tags: cleanTags,
    healthNotes: payload.healthNotes.trim().slice(0, 2000),
    vaccinations: cleanVaccinations,
    urgentAdoption: Boolean(payload.urgentAdoption),
    urgentReason: payload.urgentReason.trim().slice(0, 300),
    latitude: roundedCoords.latitude,
    longitude: roundedCoords.longitude,
    geohash,
    locationLabel: payload.locationLabel.trim().slice(0, 200),
    teamId: resolvedTeamId,
    isPrivate: resolvedIsPrivate,
    isArchived: Boolean(existing.isArchived),
    coverPhotoBase64,
    photoCount: Math.min(20, existingPhotoCount + safeNewPhotos.length),
    videoLink: payload.videoLink?.trim() ? payload.videoLink.trim().slice(0, 500) : null,
    updatedByUid: actor.uid,
    updatedByName: actor.displayName.slice(0, 80),
    updatedAt: serverTimestamp(),
    updateHistory: nextHistory
  };

  if (safeNewMedicalDocs.length > 0) {
    updatePayload.medicalCardName =
      (!payload.clearMedicalCard && existing.medicalCardName) ||
      safeNewMedicalDocs[0].fileName.slice(0, 150);
    updatePayload.medicalCardMimeType =
      (!payload.clearMedicalCard && existing.medicalCardMimeType) ||
      safeNewMedicalDocs[0].mimeType.slice(0, 80);
  } else if (payload.clearMedicalCard) {
    updatePayload.medicalCardName = null;
    updatePayload.medicalCardMimeType = null;
    updatePayload.medicalCardSummary = null;
  }

  if (!existing.createdByEmail && existing.createdByUid === actor.uid && actorEmail) {
    updatePayload.createdByEmail = actorEmail;
  }

  batch.update(animalRef, updatePayload);

  if (actor.status === 'approved') {
    batch.set(doc(db, 'animals', existing.id, 'private', 'location'), {
      latitude: exactLat,
      longitude: exactLng,
      locationLabel: payload.locationLabel.trim().slice(0, 200) || null,
      updatedAt: serverTimestamp()
    });
  }

  const uniqueRemovedIds = Array.from(
    new Set(removedMediaIds.map((id) => id.trim()).filter((id) => id.length > 0 && id !== 'cover'))
  );
  for (const mediaIdToRemove of uniqueRemovedIds) {
    batch.delete(doc(db, 'animals', existing.id, 'media', mediaIdToRemove));
  }

  for (const photo of safeNewPhotos) {
    if (photo.galleryBase64.length > MAX_MEDIA_BASE64_RULE_CHARS) continue;
    const mediaId = generateDocId('media');
    batch.set(doc(db, 'animals', existing.id, 'media', mediaId), {
      animalId: existing.id,
      registryScope: REGISTRY_SCOPE_PUBLIC,
      mediaType: 'PHOTO',
      fileName: photo.fileName.slice(0, 150),
      mimeType: photo.mimeType.slice(0, 100),
      dataBase64: photo.galleryBase64,
      uploadedByUid: actor.uid,
      createdAt: serverTimestamp()
    });
  }

  for (const medDoc of safeNewMedicalDocs) {
    const mediaId = generateDocId('medcard');
    batch.set(doc(db, 'animals', existing.id, 'media', mediaId), {
      animalId: existing.id,
      registryScope: REGISTRY_SCOPE_PUBLIC,
      mediaType: 'MEDICAL_CARD',
      fileName: medDoc.fileName.slice(0, 150),
      mimeType: medDoc.mimeType.slice(0, 100),
      dataBase64: medDoc.galleryBase64,
      uploadedByUid: actor.uid,
      createdAt: serverTimestamp()
    });
  }

  const logId = generateDocId('log');
  batch.set(doc(db, 'activity_logs', logId), {
    actorUid: actor.uid,
    actorName: actor.displayName.slice(0, 80),
    actorRole: actor.role,
    action: statusChanged ? 'STATUS_CHANGED' : 'ANIMAL_UPDATED',
    targetId: existing.id,
    targetName: cleanName.slice(0, 120),
    details: statusChanged
      ? `Status ${existing.status} -> ${payload.status}`.slice(0, 500)
      : `Updated record via iPhone PWA`,
    createdAt: serverTimestamp()
  });

  await commitBatchWithOfflineSupport(batch, callbacks);
  pawGuardV1Cache.invalidateAnimalLists();
}

export interface AdopterInfoInput {
  adopterName?: string;
  adopterPhone?: string;
  adopterAddress?: string;
}

export interface FosterInfoInput {
  fosterName?: string;
  fosterPhone?: string;
  fosterAddress?: string;
}

export async function updateAnimalStatus(
  db: Firestore,
  actor: UserProfile,
  existing: AnimalRecord,
  newStatus: AnimalStatus,
  callbacks: OfflineWriteCallbacks,
  shelterName: string = existing.shelterName,
  adopterInfo?: AdopterInfoInput,
  fosterInfo?: FosterInfoInput
): Promise<void> {
  const nextHistory = buildNextUpdateHistory(existing, actor.uid, actor.displayName);
  const resolvedAdopterName =
    newStatus === 'PLACED'
      ? (adopterInfo?.adopterName ?? existing.adopterName).trim().slice(0, 120)
      : '';
  const resolvedAdopterPhone =
    newStatus === 'PLACED'
      ? (adopterInfo?.adopterPhone ?? existing.adopterPhone).trim().slice(0, 40)
      : '';
  const resolvedAdopterAddress =
    newStatus === 'PLACED'
      ? (adopterInfo?.adopterAddress ?? existing.adopterAddress).trim().slice(0, 250)
      : '';
  const resolvedFosterName =
    newStatus === 'IN_FOSTER'
      ? (fosterInfo?.fosterName ?? existing.fosterName).trim().slice(0, 120)
      : '';
  const resolvedFosterPhone =
    newStatus === 'IN_FOSTER'
      ? (fosterInfo?.fosterPhone ?? existing.fosterPhone).trim().slice(0, 40)
      : '';
  const resolvedFosterAddress =
    newStatus === 'IN_FOSTER'
      ? (fosterInfo?.fosterAddress ?? existing.fosterAddress).trim().slice(0, 250)
      : '';
  const batch = writeBatch(db);
  batch.update(doc(db, 'animals', existing.id), {
    status: newStatus,
    shelterName: shelterName.trim().slice(0, 150),
    adopterName: resolvedAdopterName,
    adopterPhone: resolvedAdopterPhone,
    adopterAddress: resolvedAdopterAddress,
    fosterName: resolvedFosterName,
    fosterPhone: resolvedFosterPhone,
    fosterAddress: resolvedFosterAddress,
    updatedByUid: actor.uid,
    updatedByName: actor.displayName.slice(0, 80),
    updatedAt: serverTimestamp(),
    updateHistory: nextHistory
  });

  const detailsSuffix =
    newStatus === 'IN_SHELTER' && shelterName.trim()
      ? ` (${shelterName.trim()})`
      : newStatus === 'PLACED' && resolvedAdopterName
        ? ` (${resolvedAdopterName})`
        : newStatus === 'IN_FOSTER' && resolvedFosterName
          ? ` (${resolvedFosterName})`
          : '';

  batch.set(doc(db, 'activity_logs', generateDocId('log')), {
    actorUid: actor.uid,
    actorName: actor.displayName.slice(0, 80),
    actorRole: actor.role,
    action: 'STATUS_CHANGED',
    targetId: existing.id,
    targetName: existing.name.slice(0, 120),
    details: `${existing.status} -> ${newStatus}${detailsSuffix}`.slice(0, 500),
    createdAt: serverTimestamp()
  });

  await commitBatchWithOfflineSupport(batch, callbacks);
  pawGuardV1Cache.invalidateAnimalLists();
}

export async function updateAnimalLocation(
  db: Firestore,
  actor: UserProfile,
  existing: AnimalRecord,
  latitude: number,
  longitude: number,
  callbacks: OfflineWriteCallbacks
): Promise<void> {
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) {
    throw new Error('Invalid GPS coordinates');
  }
  const safeLatitude = Math.max(-85, Math.min(85, latitude));
  const safeLongitude = Math.max(-180, Math.min(180, longitude));
  const roundedCoords = roundPublicCoordinates(safeLatitude, safeLongitude);
  const geohash = computePublicGeohash6(safeLatitude, safeLongitude);
  const nextHistory = buildNextUpdateHistory(existing, actor.uid, actor.displayName);

  const batch = writeBatch(db);
  batch.update(doc(db, 'animals', existing.id), {
    latitude: roundedCoords.latitude,
    longitude: roundedCoords.longitude,
    geohash,
    updatedByUid: actor.uid,
    updatedByName: actor.displayName.slice(0, 80),
    updatedAt: serverTimestamp(),
    updateHistory: nextHistory
  });

  if (actor.status === 'approved') {
    batch.set(doc(db, 'animals', existing.id, 'private', 'location'), {
      latitude: safeLatitude,
      longitude: safeLongitude,
      locationLabel: existing.locationLabel.trim().slice(0, 200) || null,
      updatedAt: serverTimestamp()
    });
  }

  batch.set(doc(db, 'activity_logs', generateDocId('log')), {
    actorUid: actor.uid,
    actorName: actor.displayName.slice(0, 80),
    actorRole: actor.role,
    action: 'ANIMAL_UPDATED',
    targetId: existing.id,
    targetName: existing.name.slice(0, 120),
    details: `Moved map pin to ~${roundedCoords.latitude.toFixed(3)}, ${roundedCoords.longitude.toFixed(3)}`.slice(
      0,
      500
    ),
    createdAt: serverTimestamp()
  });

  await commitBatchWithOfflineSupport(batch, callbacks);
  pawGuardV1Cache.invalidateAnimalLists();
}

export async function deleteAnimalRecord(
  db: Firestore,
  actor: UserProfile,
  existing: AnimalRecord
): Promise<void> {
  await deleteDoc(doc(db, 'animals', existing.id));
  await setDoc(doc(db, 'activity_logs', generateDocId('log')), {
    actorUid: actor.uid,
    actorName: actor.displayName.slice(0, 80),
    actorRole: actor.role,
    action: 'ANIMAL_DELETED',
    targetId: existing.id,
    targetName: existing.name.slice(0, 120),
    details: 'Deleted animal record via iPhone PWA',
    createdAt: serverTimestamp()
  });
  pawGuardV1Cache.invalidateAnimalLists();
}

export async function updateUserLanguage(
  db: Firestore,
  uid: string,
  lang: AppLanguage
): Promise<void> {
  await updateDoc(doc(db, 'users', uid), {
    preferredLanguage: lang,
    updatedAt: serverTimestamp()
  });
}

export async function updateUserRole(
  db: Firestore,
  adminActor: UserProfile,
  targetUser: UserProfile,
  newRole: UserRole
): Promise<void> {
  if (targetUser.uid === adminActor.uid) {
    throw new Error('You cannot change your own role.');
  }
  if (isProtectedAdminEmail(targetUser.email)) {
    throw new Error('Default admin accounts are permanently protected.');
  }
  if (targetUser.status !== 'approved') {
    throw new Error('Approve this user before changing their role.');
  }
  const batch = writeBatch(db);
  batch.update(doc(db, 'users', targetUser.uid), {
    role: newRole,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateDocId('log')), {
    actorUid: adminActor.uid,
    actorName: adminActor.displayName.slice(0, 80),
    actorRole: adminActor.role,
    action: 'ROLE_UPDATED',
    targetId: targetUser.uid,
    targetName: targetUser.displayName.slice(0, 120),
    details: `Role ${targetUser.role} -> ${newRole}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function approveUser(
  db: Firestore,
  adminActor: UserProfile,
  targetUser: UserProfile
): Promise<void> {
  if (targetUser.uid === adminActor.uid) {
    throw new Error('You cannot modify your own account status.');
  }
  const batch = writeBatch(db);
  batch.update(doc(db, 'users', targetUser.uid), {
    status: 'approved',
    statusUpdatedBy: adminActor.uid,
    statusUpdatedAt: serverTimestamp(),
    blockReason: null,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateDocId('log')), {
    actorUid: adminActor.uid,
    actorName: adminActor.displayName.slice(0, 80),
    actorRole: adminActor.role,
    action: 'USER_APPROVED',
    targetId: targetUser.uid,
    targetName: targetUser.displayName.slice(0, 120),
    details: `Approved ${targetUser.email}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function blockUser(
  db: Firestore,
  adminActor: UserProfile,
  targetUser: UserProfile,
  reason: string
): Promise<void> {
  if (targetUser.uid === adminActor.uid) {
    throw new Error('You cannot block your own account.');
  }
  if (isProtectedAdminEmail(targetUser.email)) {
    throw new Error('Default admin accounts are permanently protected.');
  }
  if (targetUser.role !== 'volunteer') {
    throw new Error('Only volunteer accounts can be blocked. Demote an admin first.');
  }
  const cleanReason = reason.trim().slice(0, 300);
  const batch = writeBatch(db);
  batch.update(doc(db, 'users', targetUser.uid), {
    status: 'blocked',
    statusUpdatedBy: adminActor.uid,
    statusUpdatedAt: serverTimestamp(),
    blockReason: cleanReason || null,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateDocId('log')), {
    actorUid: adminActor.uid,
    actorName: adminActor.displayName.slice(0, 80),
    actorRole: adminActor.role,
    action: 'USER_BLOCKED',
    targetId: targetUser.uid,
    targetName: targetUser.displayName.slice(0, 120),
    details: (cleanReason ? `Blocked ${targetUser.email}: ${cleanReason}` : `Blocked ${targetUser.email}`).slice(
      0,
      500
    ),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function unblockUser(
  db: Firestore,
  adminActor: UserProfile,
  targetUser: UserProfile
): Promise<void> {
  if (targetUser.uid === adminActor.uid) {
    throw new Error('You cannot modify your own account status.');
  }
  if (isProtectedAdminEmail(targetUser.email)) {
    throw new Error('Default admin accounts are permanently protected.');
  }
  const batch = writeBatch(db);
  batch.update(doc(db, 'users', targetUser.uid), {
    status: 'approved',
    statusUpdatedBy: adminActor.uid,
    statusUpdatedAt: serverTimestamp(),
    blockReason: null,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, 'activity_logs', generateDocId('log')), {
    actorUid: adminActor.uid,
    actorName: adminActor.displayName.slice(0, 80),
    actorRole: adminActor.role,
    action: 'USER_UNBLOCKED',
    targetId: targetUser.uid,
    targetName: targetUser.displayName.slice(0, 120),
    details: `Unblocked ${targetUser.email}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function logReportExported(
  db: Firestore,
  actor: UserProfile,
  count: number
): Promise<void> {
  await setDoc(doc(db, 'activity_logs', generateDocId('log')), {
    actorUid: actor.uid,
    actorName: actor.displayName.slice(0, 80),
    actorRole: actor.role,
    action: 'REPORT_EXPORTED',
    targetId: 'csv_export',
    targetName: 'PawGuard Registry CSV',
    details: `Exported ${count} animals from iPhone PWA`,
    createdAt: serverTimestamp()
  });
}
