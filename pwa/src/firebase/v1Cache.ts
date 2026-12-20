import { AnimalRecord, Team, isValidTeamId } from '../types/models';
import { roundCoord005 } from '../utils/geoV1';

export const DEFAULT_ANIMAL_LIST_TTL_MS = 90_000; // 1.5 minutes (within 1–2 min window)
export const DEFAULT_AREA_SEARCH_COOLDOWN_MS = 2_500; // 2.5 seconds (within 2–3 s window)

export interface TeamBadgeInfo {
  id: string;
  name: string;
  isActive: boolean;
}

export interface CachedAnimalListEntry {
  animals: AnimalRecord[];
  isTruncated: boolean;
  fetchedAtMs: number;
}

export interface CooldownCheckResult {
  allowed: boolean;
  retryAfterMs: number;
}

export interface PawGuardV1CacheOptions {
  listTtlMs?: number;
  areaSearchCooldownMs?: number;
  nowProvider?: () => number;
}

function canonicalTeamIdsKey(teamIds?: readonly string[] | null): string {
  if (!teamIds || teamIds.length === 0) return '';
  return Array.from(new Set(teamIds.filter((id) => isValidTeamId(id))))
    .sort()
    .join(',');
}

export function buildPublicAreaCacheKey(
  centerLatitude: number,
  centerLongitude: number,
  radiusMeters: number
): string {
  const latKey = roundCoord005(centerLatitude).toFixed(3);
  const lngKey = roundCoord005(centerLongitude).toFixed(3);
  const radiusBucket = Math.max(50, Math.round(radiusMeters / 50) * 50);
  return `ALL:${latKey}:${lngKey}:${radiusBucket}`;
}

export function buildMyTeamCacheKey(teamIds: readonly string[]): string {
  return `MY_TEAM:${canonicalTeamIdsKey(teamIds)}`;
}

/**
 * In-memory Spark-quota-friendly cache for PawGuard v1:
 * - Session-scoped `teams` directory map (teamId -> { name, isActive }), zero per-badge reads.
 * - TTL cache (1–2 min) for map/list queries (`ALL` and `MY_TEAM`), invalidated on any mutation.
 * - Area-search cooldown (2–3 s) to guard Spark daily read quota.
 * - Automatic full wipe on signOut, uid change, or users/{uid}.teamIds change.
 *
 * NOTE: Direct card lookups (`getAnimalById`) MUST NEVER read from this list cache.
 */
export class PawGuardV1Cache {
  private readonly listTtlMs: number;
  private readonly areaSearchCooldownMs: number;
  private readonly nowProvider: () => number;

  private activeUid: string | null = null;
  private activeTeamIdsKey = '';
  private teamsMap: Map<string, TeamBadgeInfo> | null = null;
  private readonly animalLists = new Map<string, CachedAnimalListEntry>();
  private lastAreaSearchAtMs: number | null = null;

  constructor(options: PawGuardV1CacheOptions = {}) {
    this.listTtlMs = options.listTtlMs ?? DEFAULT_ANIMAL_LIST_TTL_MS;
    this.areaSearchCooldownMs = options.areaSearchCooldownMs ?? DEFAULT_AREA_SEARCH_COOLDOWN_MS;
    this.nowProvider = options.nowProvider ?? (() => Date.now());
  }

  /**
   * Synchronizes cache ownership with the active auth session and user's team membership.
   * Immediately clears ALL caches (animal lists, teams directory, and cooldown) on:
   * - signOut (`uid == null`)
   * - account switch (`uid` changed)
   * - any change to `users/{uid}.teamIds`
   */
  syncSession(uid: string | null, teamIds?: readonly string[] | null): boolean {
    if (!uid) {
      const hadState =
        this.activeUid !== null ||
        this.activeTeamIdsKey !== '' ||
        this.teamsMap !== null ||
        this.animalLists.size > 0;
      this.clearAll();
      this.activeUid = null;
      this.activeTeamIdsKey = '';
      return hadState;
    }

    const nextTeamsKey = canonicalTeamIdsKey(teamIds);
    const uidChanged = this.activeUid !== null && this.activeUid !== uid;
    const teamsChanged = this.activeUid === uid && this.activeTeamIdsKey !== nextTeamsKey;

    if (uidChanged || teamsChanged) {
      this.clearAll();
    }

    this.activeUid = uid;
    this.activeTeamIdsKey = nextTeamsKey;
    return uidChanged || teamsChanged;
  }

  clearAll(): void {
    this.animalLists.clear();
    this.teamsMap = null;
    this.lastAreaSearchAtMs = null;
  }

  invalidateAnimalLists(): void {
    this.animalLists.clear();
  }

  invalidateTeams(): void {
    this.teamsMap = null;
  }

  getAnimalList(key: string): CachedAnimalListEntry | null {
    const entry = this.animalLists.get(key);
    if (!entry) return null;
    const ageMs = this.nowProvider() - entry.fetchedAtMs;
    if (ageMs < 0 || ageMs >= this.listTtlMs) {
      this.animalLists.delete(key);
      return null;
    }
    return {
      animals: [...entry.animals],
      isTruncated: entry.isTruncated,
      fetchedAtMs: entry.fetchedAtMs
    };
  }

  setAnimalList(key: string, animals: readonly AnimalRecord[], isTruncated: boolean): void {
    this.animalLists.set(key, {
      animals: [...animals],
      isTruncated,
      fetchedAtMs: this.nowProvider()
    });
  }

  getTeamsMap(): ReadonlyMap<string, TeamBadgeInfo> | null {
    return this.teamsMap;
  }

  setTeams(teams: readonly Team[]): ReadonlyMap<string, TeamBadgeInfo> {
    const next = new Map<string, TeamBadgeInfo>();
    for (const team of teams) {
      if (!team.id) continue;
      next.set(team.id, {
        id: team.id,
        name: team.name,
        isActive: team.isActive
      });
    }
    this.teamsMap = next;
    return next;
  }

  getTeamBadge(teamId: string | null | undefined): TeamBadgeInfo | null {
    if (!teamId || !this.teamsMap) return null;
    return this.teamsMap.get(teamId) ?? null;
  }

  checkAreaSearchCooldown(): CooldownCheckResult {
    if (this.lastAreaSearchAtMs === null) {
      return { allowed: true, retryAfterMs: 0 };
    }
    const elapsed = this.nowProvider() - this.lastAreaSearchAtMs;
    if (elapsed >= this.areaSearchCooldownMs) {
      return { allowed: true, retryAfterMs: 0 };
    }
    return {
      allowed: false,
      retryAfterMs: Math.max(0, this.areaSearchCooldownMs - Math.max(0, elapsed))
    };
  }

  recordAreaSearch(): void {
    this.lastAreaSearchAtMs = this.nowProvider();
  }

  resetAreaSearchCooldown(): void {
    this.lastAreaSearchAtMs = null;
  }
}

export const pawGuardV1Cache = new PawGuardV1Cache();
