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
export const MAX_ANIMAL_TAGS = 15;
export const MAX_TAG_LENGTH = 32;
export const MAX_UPDATE_HISTORY_ENTRIES = 50;
export const MAX_COVER_BASE64_RULE_CHARS = 180_000;
export const TARGET_COVER_BASE64_CHARS = 60_000;
export const MAX_MEDIA_BASE64_RULE_CHARS = 220_000;
export const TARGET_MEDIA_BASE64_CHARS = 205_000;

export type AnimalSpecies = 'DOG' | 'CAT';
export type AnimalStatus = 'ON_STREET' | 'IN_SHELTER' | 'IN_FOSTER' | 'PLACED';
export type AnimalSex = 'MALE' | 'FEMALE' | 'UNKNOWN';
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
  | 'MEDICAL_PARSED'
  | 'MEDIA_ADDED'
  | 'ROLE_UPDATED'
  | 'REPORT_EXPORTED'
  | 'USER_APPROVED'
  | 'USER_BLOCKED'
  | 'USER_UNBLOCKED';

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

export interface UserProfile {
  id: string;
  uid: string;
  displayName: string;
  email: string;
  role: UserRole;
  status: UserStatus;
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
  age: string;
  sex: AnimalSex;
  tagNumber: string;
  tags: string[];
  healthNotes: string;
  vaccinations: string[];
  urgentAdoption: boolean;
  urgentReason: string;
  latitude: number;
  longitude: number;
  locationLabel: string;
  medicalCardName: string | null;
  medicalCardMimeType: string | null;
  medicalCardSummary: string | null;
  coverPhotoBase64: string | null;
  photoCount: number;
  videoCount: number;
  videoLink: string | null;
  createdByUid: string;
  createdByName: string;
  createdByApprovedUser: boolean;
  updatedByUid: string;
  updatedByName: string;
  createdAt: Timestamp | null;
  updatedAt: Timestamp | null;
  updateHistory: RecordDateEntry[];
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
  urgentOnly: boolean;
  unverifiedOnly: boolean;
}

export const INITIAL_FILTER_STATE: AnimalFilterState = {
  searchQuery: '',
  searchScope: 'ALL',
  selectedTag: null,
  status: 'ALL',
  species: 'ALL',
  urgentOnly: false,
  unverifiedOnly: false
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

export function canRoleWrite(role: UserRole | null | undefined): boolean {
  return role === 'admin' || role === 'volunteer';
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

export function canUserWriteAnimals(profile: UserProfile | null | undefined): boolean {
  if (!profile) return false;
  if (isProtectedAdminEmail(profile.email)) return true;
  if (profile.status === 'blocked') return false;
  if (profile.status === 'pending') return true; // Blind-drop create allowed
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

export function matchesAnimalFilter(animal: AnimalRecord, filter: AnimalFilterState): boolean {
  if (filter.status !== 'ALL' && animal.status !== filter.status) return false;
  if (filter.species !== 'ALL' && animal.species !== filter.species) return false;
  if (filter.urgentOnly && !animal.urgentAdoption) return false;
  if (filter.unverifiedOnly && animal.createdByApprovedUser) return false;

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
    animal.shelterName.toLowerCase().includes(rawQuery);
  const matchNotes =
    animal.healthNotes.toLowerCase().includes(rawQuery) ||
    animal.urgentReason.toLowerCase().includes(rawQuery);

  switch (filter.searchScope) {
    case 'TAG':
      return matchTag;
    case 'NAME':
      return matchName;
    case 'LOCATION':
      return matchLocation;
    case 'ALL':
    default:
      return matchTag || matchName || matchLocation || matchNotes;
  }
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
