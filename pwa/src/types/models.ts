import { Timestamp } from 'firebase/firestore';

export const REGISTRY_SCOPE_PUBLIC = 'public_rescue';
export const PERMANENT_ADMIN_EMAIL = 'punkfranuk@gmail.com';
export const BOOTSTRAPPED_ADMIN_EMAIL = PERMANENT_ADMIN_EMAIL;
export const BOOTSTRAPPED_ADMIN_EMAILS: readonly string[] = [
  PERMANENT_ADMIN_EMAIL,
  'testtraveler23@gmail.com'
] as const;
export const DEFAULT_FIRESTORE_DATABASE_ID =
  'ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e';
export const DEFAULT_LAT = 50.4501;
export const DEFAULT_LNG = 30.5234;

export const MAX_PET_PHOTOS = 3;
export const MAX_MEDICAL_CARD_IMAGES = 5;
export const MAX_ANIMAL_TAGS = 15;
export const MAX_TAG_LENGTH = 32;
export const MAX_TAG_NUMBER_LENGTH = 32;
export const MAX_TEAMS_LIMIT = 50;
export const GEOHASH_PRECISION = 6;
export const PUBLIC_COORD_ROUND_STEP = 0.005;
export const TEAM_ID_REGEX = /^[a-z0-9_]{2,40}$/;
export const MAX_UPDATE_HISTORY_ENTRIES = 50;
export const MAX_COVER_BASE64_RULE_CHARS = 220_000;
export const TARGET_COVER_BASE64_CHARS = 60_000;
export const MAX_MEDIA_BASE64_RULE_CHARS = 220_000;
export const TARGET_MEDIA_BASE64_CHARS = 205_000;

export type AnimalSpecies = 'DOG' | 'CAT';
export type AnimalStatus = 'ON_STREET' | 'IN_SHELTER' | 'IN_FOSTER' | 'PLACED';
export type AnimalSex = 'MALE' | 'FEMALE' | 'UNKNOWN';
export type SexFilter = 'ALL' | AnimalSex;
export type SterilizationStatus = 'sterilized' | 'not_sterilized' | 'unknown';
export type SterilizationFilter = 'ALL' | SterilizationStatus;
export type AnimalSortOption = 'newest' | 'oldest' | 'volunteer_asc' | 'volunteer_desc';
export type UserRole = 'admin' | 'volunteer' | 'viewer';
export type UserStatus = 'pending' | 'approved' | 'blocked';
export type AccountAccessState = 'loading' | 'pending' | 'approved' | 'blocked';
export type AppLanguage = 'en' | 'uk';
export type MediaType = 'PHOTO' | 'VIDEO' | 'MEDICAL_CARD';
export type SearchScope = 'ALL' | 'TAG' | 'NAME' | 'LOCATION';
export type RecordHistoryAction = 'CREATED' | 'UPDATED' | 'STATUS_CHANGED';

export type ActivityAction =
  | 'ANIMAL_CREATED'
  | 'ANIMAL_UPDATED'
  | 'STATUS_CHANGED'
  | 'ANIMAL_DELETED'
  | 'ANIMAL_ARCHIVED'
  | 'ANIMAL_UNARCHIVED'
  | 'MEDICAL_PARSED'
  | 'MEDIA_ADDED'
  | 'ROLE_UPDATED'
  | 'REPORT_EXPORTED'
  | 'USER_APPROVED'
  | 'USER_BLOCKED'
  | 'USER_UNBLOCKED'
  | 'USER_TEAMS_UPDATED'
  | 'TEAM_CREATED'
  | 'TEAM_UPDATED';

export const PRESET_TAGS: readonly string[] = [
  'friendly',
  'shy',
  'needs vet',
  'sterilized',
  'vaccinated',
  'puppy/kitten',
  'injured',
  'collar'
] as const;

export const STATUS_COLORS: Record<AnimalStatus, string> = {
  ON_STREET: '#C62828',
  IN_SHELTER: '#C98A00',
  IN_FOSTER: '#1565C0',
  PLACED: '#2E7D32'
};

export interface Team {
  id: string;
  name: string;
  isActive: boolean;
  createdAt: Timestamp | null;
  updatedAt: Timestamp | null;
}

export interface PrivateAnimalLocation {
  latitude: number;
  longitude: number;
  locationLabel?: string | null;
  updatedAt?: Timestamp | null;
}

export interface PrivateAnimalContacts {
  adopterName?: string | null;
  adopterPhone?: string | null;
  adopterAddress?: string | null;
  fosterName?: string | null;
  fosterPhone?: string | null;
  fosterAddress?: string | null;
  updatedAt?: Timestamp | null;
}

export interface UserProfile {
  id: string;
  uid: string;
  displayName: string;
  email: string;
  role: UserRole;
  status: UserStatus;
  teamIds?: string[];
  statusUpdatedBy: string | null;
  statusUpdatedAt: Timestamp | null;
  blockReason: string | null;
  preferredLanguage: AppLanguage;
  createdAt: Timestamp | null;
  updatedAt: Timestamp | null;
}

export interface RecordDateEntry {
  timestamp: Timestamp | null;
  updatedByUid: string;
  updatedByName: string;
  action: RecordHistoryAction;
}

export interface AnimalRecord {
  id: string;
  registryScope: string;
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
  geohash?: string;
  locationLabel: string;
  teamId?: string | null;
  isPrivate?: boolean;
  isArchived?: boolean;
  medicalCardName: string | null;
  medicalCardMimeType: string | null;
  medicalCardSummary: string | null;
  coverPhotoBase64: string | null;
  photoCount: number;
  videoCount: number;
  videoLink: string | null;
  createdByUid: string;
  createdByName: string;
  createdByEmail: string;
  createdByApprovedUser: boolean;
  updatedByUid: string;
  updatedByName: string;
  createdAt: Timestamp | null;
  updatedAt: Timestamp | null;
  updateHistory: RecordDateEntry[];
}

export function hasAdopterInfo(
  animal: Pick<AnimalRecord, 'adopterName' | 'adopterPhone' | 'adopterAddress'>
): boolean {
  return Boolean(
    animal.adopterName.trim() || animal.adopterPhone.trim() || animal.adopterAddress.trim()
  );
}

export function hasFosterInfo(
  animal: Pick<AnimalRecord, 'fosterName' | 'fosterPhone' | 'fosterAddress'>
): boolean {
  return Boolean(
    animal.fosterName.trim() || animal.fosterPhone.trim() || animal.fosterAddress.trim()
  );
}

export interface VolunteerOption {
  uid: string;
  displayName: string;
  email: string;
  formattedLabel: string;
  petCount: number;
}

export interface AnimalMedia {
  id: string;
  animalId: string;
  registryScope: string;
  mediaType: MediaType;
  fileName: string;
  mimeType: string;
  dataBase64: string | null;
  externalUrl: string | null;
  localUri: string | null;
  durationSec: number | null;
  uploadedByUid: string;
  createdAt: Timestamp | null;
}

export interface ActivityLog {
  id: string;
  actorUid: string;
  actorName: string;
  actorRole: UserRole;
  action: ActivityAction;
  targetId: string;
  targetName: string;
  details: string;
  createdAt: Timestamp | null;
}

export interface PendingPhotoDraft {
  id: string;
  fileName: string;
  mimeType: string;
  galleryBase64: string;
  coverBase64: string;
}

export interface AnimalFilterState {
  searchQuery: string;
  searchScope: SearchScope;
  selectedTag: string | null;
  status: AnimalStatus | 'ALL';
  species: AnimalSpecies | 'ALL';
  sex: SexFilter;
  urgentOnly: boolean;
  unverifiedOnly: boolean;
  selectedVolunteerUid: string | null;
  volunteerQuery: string;
  myPetsOnly: boolean;
  sterilizationStatus: SterilizationFilter;
  sortBy: AnimalSortOption;
}

export const INITIAL_FILTER_STATE: AnimalFilterState = {
  searchQuery: '',
  searchScope: 'ALL',
  selectedTag: null,
  status: 'ALL',
  species: 'ALL',
  sex: 'ALL',
  urgentOnly: false,
  unverifiedOnly: false,
  selectedVolunteerUid: null,
  volunteerQuery: '',
  myPetsOnly: false,
  sterilizationStatus: 'ALL',
  sortBy: 'newest'
};

export interface ParsedVoiceIntake {
  name: string;
  species: AnimalSpecies | null;
  age: string;
  sex: AnimalSex;
  tagNumber: string;
  healthNotes: string;
  vaccinations: string[];
  urgentAdoption: boolean;
  urgentReason: string;
  locationLabel: string;
  status: AnimalStatus | null;
  shelterName: string;
  rawTranscript: string;
}

/**
 * Every admin also holds the volunteer role (all admins and volunteers can rescue/log pets
 * and appear in the volunteer filter directory).
 */
export function hasVolunteerRole(role: UserRole | null | undefined): boolean {
  return role === 'admin' || role === 'volunteer';
}

export function canRoleWrite(role: UserRole | null | undefined): boolean {
  return hasVolunteerRole(role);
}

export function isPermanentAdminEmail(email: string | null | undefined): boolean {
  return Boolean(email) && email!.trim().toLowerCase() === PERMANENT_ADMIN_EMAIL;
}

export function isProtectedAdminEmail(email: string | null | undefined): boolean {
  if (!email) return false;
  const normalized = email.trim().toLowerCase();
  return BOOTSTRAPPED_ADMIN_EMAILS.includes(normalized);
}

export function isBootstrappedAdminEmail(
  email: string | null | undefined,
  emailVerified: boolean
): boolean {
  return emailVerified && isProtectedAdminEmail(email);
}

export function isProtectedAdminProfile(profile: Pick<UserProfile, 'email'> | null | undefined): boolean {
  return isProtectedAdminEmail(profile?.email);
}

export function resolveUserStatus(rawStatus: unknown, email?: string | null): UserStatus {
  if (isProtectedAdminEmail(email)) return 'approved';
  const normalized = String(rawStatus ?? '').trim().toLowerCase();
  if (normalized === 'pending') return 'pending';
  if (normalized === 'blocked') return 'blocked';
  // Legacy user records without a status field are grandfathered as approved
  return 'approved';
}

export function isActiveAdmin(profile: UserProfile | null | undefined): boolean {
  if (!profile) return false;
  if (isProtectedAdminEmail(profile.email)) return true;
  return profile.role === 'admin' && profile.status === 'approved';
}

export function isApprovedVolunteerOrAdmin(
  profile: Pick<UserProfile, 'role' | 'status' | 'email'> | null | undefined
): boolean {
  if (!profile) return false;
  if (isProtectedAdminEmail(profile.email)) return true;
  return resolveUserStatus(profile.status, profile.email) === 'approved' && hasVolunteerRole(profile.role);
}

export function canUserWriteAnimals(profile: UserProfile | null | undefined): boolean {
  if (!profile) return false;
  if (isProtectedAdminEmail(profile.email)) return true;
  if (profile.status === 'blocked') return false;
  if (profile.status === 'pending') return canRoleWrite(profile.role); // Blind-drop create allowed for pending volunteers
  return canRoleWrite(profile.role);
}

/**
 * Computes initial role on first login strictly matching firestore.rules:
 * new users must be created with role == 'volunteer' (or 'admin' for bootstrapped admin emails).
 */
export function resolveInitialSignupRole(
  email: string | null | undefined,
  emailVerified: boolean
): UserRole {
  return isBootstrappedAdminEmail(email, emailVerified) ? 'admin' : 'volunteer';
}

export function resolveInitialSignupStatus(
  email: string | null | undefined,
  emailVerified: boolean
): UserStatus {
  return isBootstrappedAdminEmail(email, emailVerified) ? 'approved' : 'pending';
}

export function isValidTeamId(id: string | null | undefined): boolean {
  return typeof id === 'string' && TEAM_ID_REGEX.test(id);
}

export function resolveUserTeamIds(profile: Pick<UserProfile, 'teamIds'> | null | undefined): string[] {
  if (!profile || !Array.isArray(profile.teamIds)) return [];
  return profile.teamIds.filter((id): id is string => typeof id === 'string' && TEAM_ID_REGEX.test(id));
}

export function normalizeTagNumber(raw: string | null | undefined): string | null {
  if (typeof raw !== 'string') return null;
  const cleaned = raw.trim().toUpperCase().slice(0, MAX_TAG_NUMBER_LENGTH);
  return cleaned.length > 0 ? cleaned : null;
}

/** Alias matching v1 specification for normalizing ear tag / tagNumber values. */
export function normalizeEarTagId(raw: string | null | undefined): string | null {
  return normalizeTagNumber(raw);
}

/**
 * Resolves the initial/effective teamId for animal creation or editing:
 * - No user teams -> null
 * - Explicit selectedTeamId (defined, including null or editing existing card):
 *   preserves selectedTeamId if user belongs to it (even if deactivated), else null
 * - Create mode (selectedTeamId === undefined): intersects userTeamIds with activeTeamIds;
 *   auto-selects ONLY when exactly 1 active team exists, otherwise null.
 */
export function resolveInitialTeamId(
  userTeamIds: readonly string[],
  activeTeamIds: readonly string[] | ReadonlySet<string>,
  selectedTeamId?: string | null
): string | null {
  const validUserTeams = Array.from(
    new Set(userTeamIds.filter((id): id is string => isValidTeamId(id)))
  );
  if (validUserTeams.length === 0) return null;

  if (selectedTeamId !== undefined) {
    if (selectedTeamId === null) return null;
    return validUserTeams.includes(selectedTeamId) ? selectedTeamId : null;
  }

  const activeSet = activeTeamIds instanceof Set ? activeTeamIds : new Set(activeTeamIds);
  const activeMemberTeams = validUserTeams.filter((id) => activeSet.has(id));
  return activeMemberTeams.length === 1 ? activeMemberTeams[0] : null;
}

/**
 * Enforces the v1 invariant in form state: clearing teamId to null (or invalid)
 * always resets isPrivate to false.
 */
export function applyTeamIdToPrivacyState<
  T extends { teamId: string | null; isPrivate: boolean }
>(state: T, nextTeamId: string | null): T {
  const normalizedTeamId = nextTeamId && isValidTeamId(nextTeamId) ? nextTeamId : null;
  if (normalizedTeamId === null) {
    return {
      ...state,
      teamId: null,
      isPrivate: false
    };
  }
  return {
    ...state,
    teamId: normalizedTeamId
  };
}

export function normalizeSingleTag(raw: string): string {
  return raw
    .trim()
    .replace(/^#+/, '')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, MAX_TAG_LENGTH);
}

export function parseTagInputBatch(rawInput: string): string[] {
  return rawInput
    .split(/[,;\n]+/)
    .map(normalizeSingleTag)
    .filter((t) => t.length > 0);
}

export function sanitizeAnimalTags(rawTags: readonly string[]): string[] {
  const seen = new Set<string>();
  const result: string[] = [];
  for (const raw of rawTags) {
    const clean = normalizeSingleTag(raw);
    if (!clean) continue;
    const key = clean.toLowerCase();
    if (!seen.has(key)) {
      seen.add(key);
      result.push(clean);
      if (result.length >= MAX_ANIMAL_TAGS) break;
    }
  }
  return result;
}

export function normalizeRecordHistoryAction(raw: string | null | undefined): RecordHistoryAction {
  const upper = (raw ?? '').trim().toUpperCase();
  if (upper === 'CREATED') return 'CREATED';
  if (upper === 'STATUS_CHANGED') return 'STATUS_CHANGED';
  return 'UPDATED';
}

/**
 * Clock-skew-safe timestamp fallback for offline/history archival so timestamp <= request.time.
 */
export function safeClientTimestamp(nowMs: number = Date.now()): Timestamp {
  return Timestamp.fromMillis(Math.max(0, nowMs - 1_000));
}

/**
 * Mirrors Models.kt `buildNextUpdateHistory` verbatim:
 * Archives the existing record's prior updatedAt (or createdAt) and editor into updateHistory,
 * deduplicated and capped at MAX_UPDATE_HISTORY_ENTRIES (50).
 */
export function buildNextUpdateHistory(
  existing: AnimalRecord,
  fallbackActorUid: string,
  fallbackActorName: string,
  nowFallback: Timestamp = safeClientTimestamp()
): Array<{
  timestamp: Timestamp;
  updatedByUid: string;
  updatedByName: string;
  action: RecordHistoryAction;
}> {
  const priorTimestamp = existing.updatedAt ?? existing.createdAt ?? nowFallback;
  const priorUid = (
    existing.updatedByUid ||
    existing.createdByUid ||
    fallbackActorUid ||
    'unknown'
  )
    .trim()
    .slice(0, 128);
  const priorName = (
    existing.updatedByName ||
    existing.createdByName ||
    fallbackActorName ||
    'Rescuer'
  )
    .trim()
    .slice(0, 80);

  const priorAction: RecordHistoryAction =
    existing.updateHistory.length === 0 &&
    (existing.createdAt == null || priorTimestamp.seconds === existing.createdAt.seconds)
      ? 'CREATED'
      : 'UPDATED';

  const archivedEntry = {
    timestamp: priorTimestamp,
    updatedByUid: priorUid || 'unknown',
    updatedByName: priorName || 'Rescuer',
    action: priorAction
  };

  const cleanedExisting = existing.updateHistory
    .filter((entry): entry is RecordDateEntry & { timestamp: Timestamp } => entry.timestamp != null)
    .map((entry) => ({
      timestamp: entry.timestamp,
      updatedByUid: (entry.updatedByUid.trim() || priorUid || 'unknown').slice(0, 128),
      updatedByName: (entry.updatedByName.trim() || priorName || 'Rescuer').slice(0, 80),
      action: normalizeRecordHistoryAction(entry.action)
    }));

  const alreadyHasArchived = cleanedExisting.some(
    (entry) =>
      entry.timestamp.seconds === archivedEntry.timestamp.seconds &&
      entry.timestamp.nanoseconds === archivedEntry.timestamp.nanoseconds &&
      entry.updatedByUid === archivedEntry.updatedByUid &&
      entry.action === archivedEntry.action
  );

  const combined = alreadyHasArchived ? cleanedExisting : [...cleanedExisting, archivedEntry];
  return combined.length > MAX_UPDATE_HISTORY_ENTRIES
    ? combined.slice(combined.length - MAX_UPDATE_HISTORY_ENTRIES)
    : combined;
}

export type RecordTimelineKind = 'LATEST_UPDATE' | 'PREVIOUS_UPDATE' | 'CREATED';

export interface RecordTimelineNode {
  timestamp: Timestamp | null;
  actorName: string;
  kind: RecordTimelineKind;
}

/**
 * Mirrors Models.kt `buildRecordTimeline` verbatim:
 * Reverse-chronological: Latest Update -> Previous Updates -> Created.
 */
export function buildRecordTimeline(animal: AnimalRecord): RecordTimelineNode[] {
  const nodes: RecordTimelineNode[] = [];
  const createdEntryFromHistory = animal.updateHistory.find(
    (entry) => entry.action.toUpperCase() === 'CREATED'
  );
  const effectiveCreatedAt = animal.createdAt ?? createdEntryFromHistory?.timestamp ?? null;
  const effectiveCreatedBy =
    animal.createdByName.trim() || createdEntryFromHistory?.updatedByName?.trim() || 'Rescuer';

  const hasBeenUpdated =
    animal.updateHistory.length > 0 ||
    (animal.updatedAt != null &&
      effectiveCreatedAt != null &&
      animal.updatedAt.seconds !== effectiveCreatedAt.seconds) ||
    (Boolean(animal.updatedByUid) &&
      Boolean(animal.createdByUid) &&
      animal.updatedByUid !== animal.createdByUid);

  const latestTimestamp = hasBeenUpdated ? animal.updatedAt : null;
  if (hasBeenUpdated && latestTimestamp != null) {
    nodes.push({
      timestamp: latestTimestamp,
      actorName: animal.updatedByName.trim() || effectiveCreatedBy,
      kind: 'LATEST_UPDATE'
    });
  }

  const seenPrevKeys = new Set<string>();
  const previousEntries = animal.updateHistory
    .filter((entry) => {
      const isCreatedOrigin =
        entry.action.toUpperCase() === 'CREATED' ||
        (effectiveCreatedAt != null &&
          entry.timestamp?.seconds === effectiveCreatedAt.seconds &&
          entry.timestamp?.nanoseconds === effectiveCreatedAt.nanoseconds &&
          entry.updatedByUid === animal.createdByUid);
      const isDuplicateOfLatest =
        latestTimestamp != null &&
        entry.timestamp?.seconds === latestTimestamp.seconds &&
        entry.timestamp?.nanoseconds === latestTimestamp.nanoseconds &&
        entry.updatedByUid === animal.updatedByUid;
      return !isCreatedOrigin && !isDuplicateOfLatest;
    })
    .sort((a, b) => (b.timestamp?.seconds ?? 0) - (a.timestamp?.seconds ?? 0));

  for (const entry of previousEntries) {
    const key = `${entry.timestamp?.seconds ?? 0}_${entry.timestamp?.nanoseconds ?? 0}_${entry.updatedByUid}`;
    if (!seenPrevKeys.has(key)) {
      seenPrevKeys.add(key);
      nodes.push({
        timestamp: entry.timestamp,
        actorName: entry.updatedByName.trim() || 'Rescuer',
        kind: 'PREVIOUS_UPDATE'
      });
    }
  }

  if (effectiveCreatedAt != null || animal.createdByName.trim().length > 0) {
    nodes.push({
      timestamp: effectiveCreatedAt,
      actorName: effectiveCreatedBy,
      kind: 'CREATED'
    });
  }

  return nodes;
}

export function resolveSterilizationStatus(
  rawStatus: unknown,
  tags: readonly string[] = []
): SterilizationStatus {
  const normalized = typeof rawStatus === 'string' ? rawStatus.trim().toLowerCase() : '';
  if (normalized === 'sterilized') return 'sterilized';
  if (normalized === 'not_sterilized') return 'not_sterilized';
  if (normalized === 'unknown') return 'unknown';
  return tags.some((t) => t.trim().toLowerCase() === 'sterilized') ? 'sterilized' : 'unknown';
}

export function syncSterilizationTags(
  rawTags: readonly string[],
  status: SterilizationStatus
): string[] {
  const clean = sanitizeAnimalTags(rawTags);
  if (status === 'not_sterilized') {
    return clean.filter((t) => t.toLowerCase() !== 'sterilized');
  }
  return clean;
}

export function formatVolunteerDisplay(
  name: string | null | undefined,
  email: string | null | undefined
): string {
  const cleanName = (name ?? '').trim();
  const cleanEmail = (email ?? '').trim();
  if (cleanName && cleanEmail && cleanName.toLowerCase() !== cleanEmail.toLowerCase()) {
    return `${cleanName} (${cleanEmail})`;
  }
  if (cleanName) return cleanName;
  if (cleanEmail) return cleanEmail;
  return 'Rescuer';
}

export function extractVolunteerOptions(
  animals: readonly AnimalRecord[],
  currentUser?: Pick<UserProfile, 'uid' | 'displayName' | 'email' | 'role' | 'status'> | null,
  directoryUsers: readonly Pick<UserProfile, 'uid' | 'displayName' | 'email' | 'role' | 'status'>[] = []
): VolunteerOption[] {
  const map = new Map<
    string,
    {
      uid: string;
      displayName: string;
      email: string;
      latestTs: number;
      petCount: number;
      fromDirectory: boolean;
    }
  >();

  // 1. Seed all approved volunteers AND admins (all admins also carry the volunteer role)
  for (const user of directoryUsers) {
    const uid = user.uid.trim();
    if (!uid || !isApprovedVolunteerOrAdmin(user)) continue;
    map.set(uid, {
      uid,
      displayName: user.displayName.trim(),
      email: user.email.trim(),
      latestTs: 0,
      petCount: 0,
      fromDirectory: true
    });
  }

  // 2. Ensure the signed-in approved volunteer/admin is always present even before directory snapshot arrives
  if (currentUser && currentUser.uid.trim() && isApprovedVolunteerOrAdmin(currentUser)) {
    const uid = currentUser.uid.trim();
    const existing = map.get(uid);
    if (!existing) {
      map.set(uid, {
        uid,
        displayName: currentUser.displayName.trim(),
        email: currentUser.email.trim(),
        latestTs: 0,
        petCount: 0,
        fromDirectory: true
      });
    } else {
      if (currentUser.displayName.trim()) existing.displayName = currentUser.displayName.trim();
      if (currentUser.email.trim()) existing.email = currentUser.email.trim();
    }
  }

  // 3. Tally pet counts from animals and include any historical authors not currently in directoryUsers
  for (const animal of animals) {
    const uid = animal.createdByUid.trim();
    if (!uid) continue;
    const ts = animal.updatedAt?.seconds ?? animal.createdAt?.seconds ?? 0;
    const existing = map.get(uid);
    const name = animal.createdByName.trim();
    const email = animal.createdByEmail.trim();
    if (!existing) {
      map.set(uid, {
        uid,
        displayName: name,
        email,
        latestTs: ts,
        petCount: 1,
        fromDirectory: false
      });
    } else {
      existing.petCount += 1;
      if (existing.fromDirectory) {
        if (!existing.displayName && name) existing.displayName = name;
        if (!existing.email && email) existing.email = email;
      } else if (ts >= existing.latestTs) {
        if (name) existing.displayName = name;
        if (email) existing.email = email;
        existing.latestTs = ts;
      } else {
        if (!existing.displayName && name) existing.displayName = name;
        if (!existing.email && email) existing.email = email;
      }
    }
  }

  return Array.from(map.values())
    .map((entry) => {
      const displayName =
        currentUser && entry.uid === currentUser.uid && currentUser.displayName.trim()
          ? currentUser.displayName.trim()
          : entry.displayName;
      const email =
        currentUser && entry.uid === currentUser.uid && currentUser.email.trim()
          ? currentUser.email.trim()
          : entry.email;
      return {
        uid: entry.uid,
        displayName,
        email,
        formattedLabel: formatVolunteerDisplay(displayName, email),
        petCount: entry.petCount
      };
    })
    .sort((a, b) => a.formattedLabel.localeCompare(b.formattedLabel, undefined, { sensitivity: 'base' }));
}

export function matchesAnimalFilter(
  animal: AnimalRecord,
  filter: AnimalFilterState,
  currentUserUid?: string | null,
  volunteerLookup?: ReadonlyMap<string, VolunteerOption>
): boolean {
  if (filter.status !== 'ALL' && animal.status !== filter.status) return false;
  if (filter.species !== 'ALL' && animal.species !== filter.species) return false;
  if (filter.sex !== 'ALL' && animal.sex !== filter.sex) return false;
  if (filter.urgentOnly && !animal.urgentAdoption) return false;
  if (filter.unverifiedOnly && animal.createdByApprovedUser) return false;

  if (filter.sterilizationStatus !== 'ALL') {
    const effective = resolveSterilizationStatus(animal.sterilizationStatus, animal.tags);
    if (effective !== filter.sterilizationStatus) return false;
  }

  if (filter.myPetsOnly) {
    if (!currentUserUid || animal.createdByUid !== currentUserUid) return false;
  } else if (filter.selectedVolunteerUid) {
    if (animal.createdByUid !== filter.selectedVolunteerUid) return false;
  } else if (filter.volunteerQuery.trim()) {
    const vq = filter.volunteerQuery.trim().toLowerCase();
    const dirEntry = volunteerLookup?.get(animal.createdByUid);
    const effectiveName = animal.createdByName.trim() || dirEntry?.displayName || '';
    const effectiveEmail = animal.createdByEmail.trim() || dirEntry?.email || '';
    const label = formatVolunteerDisplay(effectiveName, effectiveEmail).toLowerCase();
    const matchVol =
      label.includes(vq) ||
      effectiveName.toLowerCase().includes(vq) ||
      effectiveEmail.toLowerCase().includes(vq);
    if (!matchVol) return false;
  }

  if (filter.selectedTag) {
    const wanted = filter.selectedTag.trim().toLowerCase();
    const hasTag =
      animal.tags.some((t) => t.toLowerCase() === wanted) ||
      animal.tagNumber.trim().toLowerCase() === wanted;
    if (!hasTag) return false;
  }

  const rawQuery = filter.searchQuery.trim().toLowerCase();
  if (!rawQuery) return true;
  const tagQuery = rawQuery.replace(/^#+/, '');

  const matchTag =
    animal.tags.some((t) => t.toLowerCase().includes(tagQuery)) ||
    animal.tagNumber.toLowerCase().includes(tagQuery);
  const matchName = animal.name.toLowerCase().includes(rawQuery);
  const matchLocation =
    animal.locationLabel.toLowerCase().includes(rawQuery) ||
    animal.shelterName.toLowerCase().includes(rawQuery) ||
    animal.adopterAddress.toLowerCase().includes(rawQuery) ||
    animal.fosterAddress.toLowerCase().includes(rawQuery);
  const matchNotes =
    animal.healthNotes.toLowerCase().includes(rawQuery) ||
    animal.urgentReason.toLowerCase().includes(rawQuery);
  const matchVolunteer =
    animal.createdByName.toLowerCase().includes(rawQuery) ||
    animal.createdByEmail.toLowerCase().includes(rawQuery);
  const matchAdopter =
    animal.adopterName.toLowerCase().includes(rawQuery) ||
    animal.adopterPhone.toLowerCase().includes(rawQuery) ||
    animal.adopterAddress.toLowerCase().includes(rawQuery) ||
    animal.fosterName.toLowerCase().includes(rawQuery) ||
    animal.fosterPhone.toLowerCase().includes(rawQuery) ||
    animal.fosterAddress.toLowerCase().includes(rawQuery);

  switch (filter.searchScope) {
    case 'TAG':
      return matchTag;
    case 'NAME':
      return matchName;
    case 'LOCATION':
      return matchLocation;
    case 'ALL':
    default:
      return matchTag || matchName || matchLocation || matchNotes || matchVolunteer || matchAdopter;
  }
}

function animalPrimaryTimestamp(animal: AnimalRecord): number {
  return animal.updatedAt?.seconds ?? animal.createdAt?.seconds ?? 0;
}

export function sortAnimals(
  animals: readonly AnimalRecord[],
  sortBy: AnimalSortOption
): AnimalRecord[] {
  const copy = [...animals];
  copy.sort((a, b) => {
    switch (sortBy) {
      case 'oldest': {
        const diff = animalPrimaryTimestamp(a) - animalPrimaryTimestamp(b);
        if (diff !== 0) return diff;
        return a.name.localeCompare(b.name, undefined, { sensitivity: 'base' });
      }
      case 'volunteer_asc': {
        const aBlank = !a.createdByName.trim() && !a.createdByEmail.trim();
        const bBlank = !b.createdByName.trim() && !b.createdByEmail.trim();
        if (aBlank !== bBlank) return aBlank ? 1 : -1;
        const aLabel = formatVolunteerDisplay(a.createdByName, a.createdByEmail);
        const bLabel = formatVolunteerDisplay(b.createdByName, b.createdByEmail);
        const cmp = aLabel.localeCompare(bLabel, undefined, { sensitivity: 'base' });
        if (cmp !== 0) return cmp;
        const tsDiff = animalPrimaryTimestamp(b) - animalPrimaryTimestamp(a);
        if (tsDiff !== 0) return tsDiff;
        return a.name.localeCompare(b.name, undefined, { sensitivity: 'base' });
      }
      case 'volunteer_desc': {
        const aBlank = !a.createdByName.trim() && !a.createdByEmail.trim();
        const bBlank = !b.createdByName.trim() && !b.createdByEmail.trim();
        if (aBlank !== bBlank) return aBlank ? 1 : -1;
        const aLabel = formatVolunteerDisplay(a.createdByName, a.createdByEmail);
        const bLabel = formatVolunteerDisplay(b.createdByName, b.createdByEmail);
        const cmp = bLabel.localeCompare(aLabel, undefined, { sensitivity: 'base' });
        if (cmp !== 0) return cmp;
        const tsDiff = animalPrimaryTimestamp(b) - animalPrimaryTimestamp(a);
        if (tsDiff !== 0) return tsDiff;
        return a.name.localeCompare(b.name, undefined, { sensitivity: 'base' });
      }
      case 'newest':
      default: {
        const diff = animalPrimaryTimestamp(b) - animalPrimaryTimestamp(a);
        if (diff !== 0) return diff;
        return a.name.localeCompare(b.name, undefined, { sensitivity: 'base' });
      }
    }
  });
  return copy;
}

export function filterAndSortAnimals(
  animals: readonly AnimalRecord[],
  filter: AnimalFilterState,
  currentUserUid?: string | null,
  volunteerLookup?: ReadonlyMap<string, VolunteerOption>
): AnimalRecord[] {
  return sortAnimals(
    animals.filter((animal) => matchesAnimalFilter(animal, filter, currentUserUid, volunteerLookup)),
    filter.sortBy
  );
}

export function countActiveFilters(filter: AnimalFilterState): number {
  let count = 0;
  if (filter.searchQuery.trim()) count += 1;
  if (filter.searchScope !== 'ALL') count += 1;
  if (filter.selectedTag) count += 1;
  if (filter.status !== 'ALL') count += 1;
  if (filter.species !== 'ALL') count += 1;
  if (filter.sex !== 'ALL') count += 1;
  if (filter.urgentOnly) count += 1;
  if (filter.unverifiedOnly) count += 1;
  if (filter.myPetsOnly || filter.selectedVolunteerUid || filter.volunteerQuery.trim()) count += 1;
  if (filter.sterilizationStatus !== 'ALL') count += 1;
  if (filter.sortBy !== 'newest') count += 1;
  return count;
}

const VALID_SCOPES: readonly SearchScope[] = ['ALL', 'TAG', 'NAME', 'LOCATION'];
const VALID_STATUSES: readonly AnimalStatus[] = ['ON_STREET', 'IN_SHELTER', 'IN_FOSTER', 'PLACED'];
const VALID_SPECIES: readonly AnimalSpecies[] = ['DOG', 'CAT'];
const VALID_SEXES: readonly AnimalSex[] = ['MALE', 'FEMALE', 'UNKNOWN'];
const VALID_STERIL: readonly SterilizationStatus[] = ['sterilized', 'not_sterilized', 'unknown'];
const VALID_SORTS: readonly AnimalSortOption[] = ['newest', 'oldest', 'volunteer_asc', 'volunteer_desc'];

export function parseFilterFromSearchParams(search: string): AnimalFilterState {
  const params = new URLSearchParams(search);
  const rawScope = params.get('scope')?.toUpperCase() as SearchScope | undefined;
  const rawStatus = params.get('status')?.toUpperCase() as AnimalStatus | undefined;
  const rawSpecies = params.get('species')?.toUpperCase() as AnimalSpecies | undefined;
  const rawSex = params.get('sex')?.toUpperCase() as AnimalSex | undefined;
  const rawSteril = params.get('steril')?.toLowerCase() as SterilizationStatus | undefined;
  const rawSort = params.get('sort')?.toLowerCase() as AnimalSortOption | undefined;
  const myPetsOnly = params.get('mine') === '1';

  return {
    searchQuery: params.get('q') ?? '',
    searchScope: rawScope && VALID_SCOPES.includes(rawScope) ? rawScope : 'ALL',
    selectedTag: params.get('tag') || null,
    status: rawStatus && VALID_STATUSES.includes(rawStatus) ? rawStatus : 'ALL',
    species: rawSpecies && VALID_SPECIES.includes(rawSpecies) ? rawSpecies : 'ALL',
    sex: rawSex && VALID_SEXES.includes(rawSex) ? rawSex : 'ALL',
    urgentOnly: params.get('urgent') === '1',
    unverifiedOnly: params.get('unverified') === '1',
    selectedVolunteerUid: myPetsOnly ? null : params.get('vol') || null,
    volunteerQuery: myPetsOnly ? '' : params.get('vq') ?? '',
    myPetsOnly,
    sterilizationStatus: rawSteril && VALID_STERIL.includes(rawSteril) ? rawSteril : 'ALL',
    sortBy: rawSort && VALID_SORTS.includes(rawSort) ? rawSort : 'newest'
  };
}

export function applyFilterToUrlSearchParams(
  params: URLSearchParams,
  filter: AnimalFilterState
): void {
  const setOrDelete = (key: string, val: string | null) => {
    if (val && val.trim()) params.set(key, val.trim());
    else params.delete(key);
  };
  setOrDelete('q', filter.searchQuery);
  setOrDelete('scope', filter.searchScope !== 'ALL' ? filter.searchScope : null);
  setOrDelete('tag', filter.selectedTag);
  setOrDelete('status', filter.status !== 'ALL' ? filter.status : null);
  setOrDelete('species', filter.species !== 'ALL' ? filter.species : null);
  setOrDelete('sex', filter.sex !== 'ALL' ? filter.sex : null);
  setOrDelete('urgent', filter.urgentOnly ? '1' : null);
  setOrDelete('unverified', filter.unverifiedOnly ? '1' : null);
  setOrDelete('mine', filter.myPetsOnly ? '1' : null);
  setOrDelete('vol', !filter.myPetsOnly ? filter.selectedVolunteerUid : null);
  setOrDelete('vq', !filter.myPetsOnly && !filter.selectedVolunteerUid ? filter.volunteerQuery : null);
  setOrDelete('steril', filter.sterilizationStatus !== 'ALL' ? filter.sterilizationStatus : null);
  setOrDelete('sort', filter.sortBy !== 'newest' ? filter.sortBy : null);
}

export function extractPopularTags(animals: readonly AnimalRecord[], limit = 10): string[] {
  const counts = new Map<string, { label: string; count: number }>();
  for (const animal of animals) {
    for (const tag of animal.tags) {
      const key = tag.toLowerCase();
      const prev = counts.get(key);
      if (prev) {
        prev.count += 1;
      } else {
        counts.set(key, { label: tag, count: 1 });
      }
    }
  }
  return Array.from(counts.values())
    .sort((a, b) => b.count - a.count || a.label.localeCompare(b.label))
    .slice(0, limit)
    .map((entry) => entry.label);
}

export function safeLat(value: unknown): number {
  const n = typeof value === 'number' ? value : Number(value);
  if (!Number.isFinite(n)) return DEFAULT_LAT;
  return Math.max(-90, Math.min(90, n));
}

export function safeLng(value: unknown): number {
  const n = typeof value === 'number' ? value : Number(value);
  if (!Number.isFinite(n)) return DEFAULT_LNG;
  return Math.max(-180, Math.min(180, n));
}

const AGE_YEAR_REGEX = /^([~≈]?\s*\d+(?:[.,]\d+)?(?:\s*\+)?)\s*(?:y|yr|yrs|year|years|р|рік|роки|років)?\.?$/i;

export function formatAnimalAgeCompact(rawAge: string | null | undefined, yearShort: string): string {
  const trimmed = (rawAge ?? '').trim();
  if (!trimmed) return '';
  const match = AGE_YEAR_REGEX.exec(trimmed);
  if (!match) return trimmed;
  const numericPart = match[1].replace(/\s+/g, '');
  return `${numericPart} ${yearShort}`;
}

export function formatTimestamp(
  ts: Timestamp | null | undefined,
  lang: AppLanguage
): string {
  if (!ts) return '—';
  const date = ts.toDate();
  return new Intl.DateTimeFormat(lang === 'uk' ? 'uk-UA' : 'en-US', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit'
  }).format(date);
}

export function escapeCsvCell(value: string): string {
  const safe = value.replace(/\r?\n/g, ' ');
  if (/[",]/.test(safe)) {
    return `"${safe.replace(/"/g, '""')}"`;
  }
  return safe;
}
