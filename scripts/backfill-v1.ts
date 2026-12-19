import { pathToFileURL } from 'node:url';

export const DEFAULT_DATABASE_ID =
  'ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e';
export const PUBLIC_COORD_ROUND_STEP = 0.005;
export const GEOHASH_PRECISION = 6;
export const MAX_TAG_NUMBER_LENGTH = 32;
export const MAX_BATCH_SIZE = 500;
export const DEFAULT_BATCH_SIZE = 400;
export const DEFAULT_DELAY_MS = 250;
export const SPARK_DAILY_WRITE_LIMIT = 20_000;
export const DEFAULT_MAX_WRITES = 18_000;

const GEOHASH_BASE32 = '0123456789bcdefghjkmnpqrstuvwxyz';

export interface StoredDoc {
  id: string;
  data: Record<string, unknown>;
}

export interface PendingWriteOp {
  kind: 'update' | 'set';
  path: string;
  data: Record<string, unknown>;
}

export interface BackfillDbAdapter {
  listAnimals(): Promise<StoredDoc[]>;
  listUsers(): Promise<StoredDoc[]>;
  docExists(path: string): Promise<boolean>;
  commitBatch(ops: PendingWriteOp[]): Promise<void>;
  nowTimestamp(): unknown;
}

export interface BackfillOptions {
  dryRun: boolean;
  recomputeGeohash: boolean;
  stripPublicPii: boolean;
  batchSize: number;
  delayMs: number;
  maxWrites: number;
  logger?: (line: string) => void;
}

export interface BackfillStats {
  dryRun: boolean;
  animalsScanned: number;
  usersScanned: number;
  geohashOver6Count: number;
  animalsToUpdate: number;
  usersToUpdate: number;
  fieldUpdates: {
    animalIsArchived: number;
    animalIsPrivate: number;
    animalTeamId: number;
    animalUpdatedAt: number;
    animalGeohash: number;
    animalTagNumber: number;
    animalStripPublicPii: number;
    privateLocationCreated: number;
    privateContactsCreated: number;
    userTeamIds: number;
  };
  plannedWriteOps: number;
  committedWriteOps: number;
  batchesCommitted: number;
  stoppedAtSparkLimit: boolean;
}

/**
 * Rounds a coordinate to the nearest 0.005 degree step (~550m latitude) with 3-decimal cleanup.
 */
export function roundCoord005(value: number, min: number, max: number): number {
  const clamped = Math.max(min, Math.min(max, value));
  const rounded = Math.round(clamped / PUBLIC_COORD_ROUND_STEP) * PUBLIC_COORD_ROUND_STEP;
  return Number(Math.max(min, Math.min(max, rounded)).toFixed(3));
}

/**
 * Standard Base32 Geohash encoder (matches geofire-common & geofire-android-common bit-for-bit).
 */
export function encodeGeohash(
  latitude: number,
  longitude: number,
  precision: number = GEOHASH_PRECISION
): string {
  let minLat = -90.0;
  let maxLat = 90.0;
  let minLng = -180.0;
  let maxLng = 180.0;
  let isEven = true;
  let bit = 0;
  let ch = 0;
  let hash = '';

  const lat = Math.max(-90, Math.min(90, latitude));
  const lng = Math.max(-180, Math.min(180, longitude));

  while (hash.length < precision) {
    if (isEven) {
      const mid = (minLng + maxLng) / 2;
      if (lng >= mid) {
        ch |= 1 << (4 - bit);
        minLng = mid;
      } else {
        maxLng = mid;
      }
    } else {
      const mid = (minLat + maxLat) / 2;
      if (lat >= mid) {
        ch |= 1 << (4 - bit);
        minLat = mid;
      } else {
        maxLat = mid;
      }
    }

    isEven = !isEven;
    if (bit < 4) {
      bit += 1;
    } else {
      hash += GEOHASH_BASE32[ch];
      bit = 0;
      ch = 0;
    }
  }
  return hash;
}

export function encodeRoundedGeohash6(latitude: number, longitude: number): string {
  const rLat = roundCoord005(latitude, -90, 90);
  const rLng = roundCoord005(longitude, -180, 180);
  return encodeGeohash(rLat, rLng, GEOHASH_PRECISION);
}

export function normalizeTagNumber(raw: unknown): string | null {
  if (typeof raw !== 'string') return null;
  const cleaned = raw.trim().toUpperCase().slice(0, MAX_TAG_NUMBER_LENGTH);
  return cleaned.length > 0 ? cleaned : null;
}

function isTimestampLike(val: unknown): boolean {
  if (val == null) return false;
  if (val instanceof Date) return !Number.isNaN(val.getTime());
  if (typeof val === 'object') {
    const obj = val as Record<string, unknown>;
    if (typeof obj.toDate === 'function') return true;
    if (typeof obj.seconds === 'number' && typeof obj.nanoseconds === 'number') return true;
    if (typeof obj._seconds === 'number' && typeof obj._nanoseconds === 'number') return true;
  }
  return false;
}

function nonEmptyString(val: unknown): string | null {
  if (typeof val !== 'string') return null;
  const trimmed = val.trim();
  return trimmed.length > 0 ? trimmed : null;
}

function hasPublicPiiFields(data: Record<string, unknown>): boolean {
  return Boolean(
    nonEmptyString(data.adopterPhone) ||
      nonEmptyString(data.adopterAddress) ||
      nonEmptyString(data.fosterPhone) ||
      nonEmptyString(data.fosterAddress)
  );
}

function hasAnyContactFields(data: Record<string, unknown>): boolean {
  return Boolean(
    nonEmptyString(data.adopterName) ||
      nonEmptyString(data.adopterPhone) ||
      nonEmptyString(data.adopterAddress) ||
      nonEmptyString(data.fosterName) ||
      nonEmptyString(data.fosterPhone) ||
      nonEmptyString(data.fosterAddress)
  );
}

function sleep(ms: number): Promise<void> {
  if (ms <= 0) return Promise.resolve();
  return new Promise((resolve) => setTimeout(resolve, ms));
}

export async function runBackfill(
  adapter: BackfillDbAdapter,
  options: BackfillOptions
): Promise<BackfillStats> {
  const log = options.logger ?? ((line: string) => console.log(line));
  const batchSize = Math.max(1, Math.min(MAX_BATCH_SIZE, Math.floor(options.batchSize)));
  const maxWrites = Math.max(1, Math.floor(options.maxWrites));

  const stats: BackfillStats = {
    dryRun: options.dryRun,
    animalsScanned: 0,
    usersScanned: 0,
    geohashOver6Count: 0,
    animalsToUpdate: 0,
    usersToUpdate: 0,
    fieldUpdates: {
      animalIsArchived: 0,
      animalIsPrivate: 0,
      animalTeamId: 0,
      animalUpdatedAt: 0,
      animalGeohash: 0,
      animalTagNumber: 0,
      animalStripPublicPii: 0,
      privateLocationCreated: 0,
      privateContactsCreated: 0,
      userTeamIds: 0
    },
    plannedWriteOps: 0,
    committedWriteOps: 0,
    batchesCommitted: 0,
    stoppedAtSparkLimit: false
  };

  const writeOps: PendingWriteOp[] = [];
  const nowTs = adapter.nowTimestamp();

  // 1. Scan animals
  const animals = await adapter.listAnimals();
  stats.animalsScanned = animals.length;

  for (const doc of animals) {
    const d = doc.data;
    const patch: Record<string, unknown> = {};

    const rawGeohash = d.geohash;
    if (typeof rawGeohash === 'string' && rawGeohash.length > GEOHASH_PRECISION) {
      stats.geohashOver6Count += 1;
    }

    if (typeof d.isArchived !== 'boolean') {
      patch.isArchived = false;
      stats.fieldUpdates.animalIsArchived += 1;
    }

    if (typeof d.isPrivate !== 'boolean') {
      patch.isPrivate = false;
      stats.fieldUpdates.animalIsPrivate += 1;
    }

    if (!('teamId' in d) || d.teamId === undefined) {
      patch.teamId = null;
      stats.fieldUpdates.animalTeamId += 1;
    }

    if (!isTimestampLike(d.updatedAt)) {
      patch.updatedAt = isTimestampLike(d.createdAt) ? d.createdAt : nowTs;
      stats.fieldUpdates.animalUpdatedAt += 1;
    }

    if ('tagNumber' in d && d.tagNumber !== null) {
      const normalized = normalizeTagNumber(d.tagNumber);
      if (d.tagNumber !== normalized) {
        patch.tagNumber = normalized;
        stats.fieldUpdates.animalTagNumber += 1;
      }
    }

    const hasValidCoords =
      typeof d.latitude === 'number' &&
      Number.isFinite(d.latitude) &&
      d.latitude >= -90 &&
      d.latitude <= 90 &&
      typeof d.longitude === 'number' &&
      Number.isFinite(d.longitude) &&
      d.longitude >= -180 &&
      d.longitude <= 180;

    if (hasValidCoords) {
      const expectedGeohash = encodeRoundedGeohash6(d.latitude as number, d.longitude as number);
      const hasGeohash = typeof rawGeohash === 'string' && rawGeohash.length > 0;
      if (!hasGeohash || (options.recomputeGeohash && rawGeohash !== expectedGeohash)) {
        patch.geohash = expectedGeohash;
        stats.fieldUpdates.animalGeohash += 1;
      }

      const privLocPath = `animals/${doc.id}/private/location`;
      const privLocExists = await adapter.docExists(privLocPath);
      if (!privLocExists) {
        const privLocDoc: Record<string, unknown> = {
          latitude: d.latitude,
          longitude: d.longitude,
          updatedAt: isTimestampLike(d.updatedAt) ? d.updatedAt : nowTs
        };
        const label = nonEmptyString(d.locationLabel);
        if (label) {
          privLocDoc.locationLabel = label.slice(0, 200);
        }
        writeOps.push({
          kind: 'set',
          path: privLocPath,
          data: privLocDoc
        });
        stats.fieldUpdates.privateLocationCreated += 1;
      }
    }

    // Safe PII migration: idempotently copy contacts to private/contacts;
    // ONLY strip public PII fields when --strip-public-pii is explicitly enabled.
    const privContactsPath = `animals/${doc.id}/private/contacts`;
    let contactsReady = false;
    if (hasAnyContactFields(d)) {
      const privContactsExists = await adapter.docExists(privContactsPath);
      if (!privContactsExists) {
        const contactsDoc: Record<string, unknown> = {
          updatedAt: isTimestampLike(d.updatedAt) ? d.updatedAt : nowTs
        };
        const adopterName = nonEmptyString(d.adopterName);
        const adopterPhone = nonEmptyString(d.adopterPhone);
        const adopterAddress = nonEmptyString(d.adopterAddress);
        const fosterName = nonEmptyString(d.fosterName);
        const fosterPhone = nonEmptyString(d.fosterPhone);
        const fosterAddress = nonEmptyString(d.fosterAddress);
        if (adopterName) contactsDoc.adopterName = adopterName.slice(0, 120);
        if (adopterPhone) contactsDoc.adopterPhone = adopterPhone.slice(0, 40);
        if (adopterAddress) contactsDoc.adopterAddress = adopterAddress.slice(0, 250);
        if (fosterName) contactsDoc.fosterName = fosterName.slice(0, 120);
        if (fosterPhone) contactsDoc.fosterPhone = fosterPhone.slice(0, 40);
        if (fosterAddress) contactsDoc.fosterAddress = fosterAddress.slice(0, 250);

        writeOps.push({
          kind: 'set',
          path: privContactsPath,
          data: contactsDoc
        });
        stats.fieldUpdates.privateContactsCreated += 1;
        contactsReady = true;
      } else {
        contactsReady = true;
      }
    }

    if (options.stripPublicPii && contactsReady && hasPublicPiiFields(d)) {
      patch.adopterPhone = '';
      patch.adopterAddress = '';
      patch.fosterPhone = '';
      patch.fosterAddress = '';
      stats.fieldUpdates.animalStripPublicPii += 1;
    }

    if (Object.keys(patch).length > 0) {
      writeOps.push({
        kind: 'update',
        path: `animals/${doc.id}`,
        data: patch
      });
      stats.animalsToUpdate += 1;
    }
  }

  // 2. Scan users
  const users = await adapter.listUsers();
  stats.usersScanned = users.length;

  for (const doc of users) {
    const d = doc.data;
    if (!('teamIds' in d) || !Array.isArray(d.teamIds)) {
      writeOps.push({
        kind: 'update',
        path: `users/${doc.id}`,
        data: { teamIds: [] }
      });
      stats.usersToUpdate += 1;
      stats.fieldUpdates.userTeamIds += 1;
    }
  }

  stats.plannedWriteOps = writeOps.length;

  log(`[backfill-v1] Mode: ${options.dryRun ? 'DRY-RUN (0 writes)' : 'APPLY'}`);
  log(`[backfill-v1] Flags: recomputeGeohash=${options.recomputeGeohash}, stripPublicPii=${options.stripPublicPii}`);
  log(`[backfill-v1] Scanned: animals=${stats.animalsScanned}, users=${stats.usersScanned}`);
  log(`[backfill-v1] Animals with geohash.length > 6: ${stats.geohashOver6Count}`);
  log(
    `[backfill-v1] Planned updates by field: ` +
      JSON.stringify(stats.fieldUpdates)
  );
  log(
    `[backfill-v1] Planned write ops: ${stats.plannedWriteOps} ` +
      `(animalsToUpdate=${stats.animalsToUpdate}, usersToUpdate=${stats.usersToUpdate})`
  );

  if (stats.plannedWriteOps > maxWrites) {
    log(
      `[backfill-v1] WARNING: Planned writes (${stats.plannedWriteOps}) exceed configured Spark safety cap (${maxWrites} / daily ~${SPARK_DAILY_WRITE_LIMIT}).`
    );
  }

  if (options.dryRun || writeOps.length === 0) {
    return stats;
  }

  // 3. Commit in bounded batches <= 500 with pause & Spark daily write guard
  let offset = 0;
  while (offset < writeOps.length) {
    const remainingBudget = maxWrites - stats.committedWriteOps;
    if (remainingBudget <= 0) {
      stats.stoppedAtSparkLimit = true;
      log(
        `[backfill-v1] STOPPED at Spark write safety limit (${maxWrites} ops committed). Re-run tomorrow to resume idempotently.`
      );
      break;
    }
    const sliceLen = Math.min(batchSize, remainingBudget);
    const chunk = writeOps.slice(offset, offset + sliceLen);
    await adapter.commitBatch(chunk);
    stats.committedWriteOps += chunk.length;
    stats.batchesCommitted += 1;
    offset += chunk.length;
    log(
      `[backfill-v1] Committed batch #${stats.batchesCommitted} (${chunk.length} ops; total ${stats.committedWriteOps}/${writeOps.length})`
    );
    if (offset < writeOps.length) {
      if (stats.committedWriteOps >= maxWrites) {
        stats.stoppedAtSparkLimit = true;
        log(
          `[backfill-v1] STOPPED at Spark write safety limit (${maxWrites} ops committed). Re-run tomorrow to resume idempotently.`
        );
        break;
      }
      await sleep(options.delayMs);
    }
  }

  return stats;
}

export function parseCliArgs(argv: readonly string[]): BackfillOptions & {
  databaseId: string;
  showHelp: boolean;
} {
  let dryRun = true;
  let recomputeGeohash = false;
  let stripPublicPii = false;
  let batchSize = DEFAULT_BATCH_SIZE;
  let delayMs = DEFAULT_DELAY_MS;
  let maxWrites = DEFAULT_MAX_WRITES;
  let databaseId = process.env.FIRESTORE_DATABASE_ID || DEFAULT_DATABASE_ID;
  let showHelp = false;

  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    if (arg === '--dry-run') {
      dryRun = true;
    } else if (arg === '--apply') {
      dryRun = false;
    } else if (arg === '--recompute-geohash') {
      recomputeGeohash = true;
    } else if (arg === '--strip-public-pii') {
      stripPublicPii = true;
    } else if (arg === '--help' || arg === '-h') {
      showHelp = true;
    } else if (arg === '--batch-size' && argv[i + 1]) {
      batchSize = Number(argv[i + 1]);
      i += 1;
    } else if (arg === '--delay-ms' && argv[i + 1]) {
      delayMs = Number(argv[i + 1]);
      i += 1;
    } else if (arg === '--max-writes' && argv[i + 1]) {
      maxWrites = Number(argv[i + 1]);
      i += 1;
    } else if (arg === '--database' && argv[i + 1]) {
      databaseId = argv[i + 1];
      i += 1;
    }
  }

  return {
    dryRun,
    recomputeGeohash,
    stripPublicPii,
    batchSize: Number.isFinite(batchSize) ? batchSize : DEFAULT_BATCH_SIZE,
    delayMs: Number.isFinite(delayMs) ? delayMs : DEFAULT_DELAY_MS,
    maxWrites: Number.isFinite(maxWrites) ? maxWrites : DEFAULT_MAX_WRITES,
    databaseId,
    showHelp
  };
}

async function createFirebaseAdminAdapter(databaseId: string): Promise<BackfillDbAdapter> {
  const usingEmulator = Boolean(process.env.FIRESTORE_EMULATOR_HOST);
  if (!usingEmulator && !process.env.GOOGLE_APPLICATION_CREDENTIALS) {
    throw new Error(
      'Missing GOOGLE_APPLICATION_CREDENTIALS. Export path to a local service account JSON outside git before running backfill.'
    );
  }

  const adminApp = await import('firebase-admin/app');
  const adminFirestore = await import('firebase-admin/firestore');

  const app =
    adminApp.getApps().length > 0
      ? adminApp.getApp()
      : usingEmulator
        ? adminApp.initializeApp({
            projectId: process.env.GCLOUD_PROJECT || process.env.GCP_PROJECT || 'demo-no-project'
          })
        : adminApp.initializeApp({
            credential: adminApp.applicationDefault()
          });

  const db = adminFirestore.getFirestore(app, databaseId);

  return {
    async listAnimals() {
      const snap = await db.collection('animals').get();
      return snap.docs.map((doc) => ({ id: doc.id, data: doc.data() as Record<string, unknown> }));
    },
    async listUsers() {
      const snap = await db.collection('users').get();
      return snap.docs.map((doc) => ({ id: doc.id, data: doc.data() as Record<string, unknown> }));
    },
    async docExists(path: string) {
      const snap = await db.doc(path).get();
      return snap.exists;
    },
    async commitBatch(ops: PendingWriteOp[]) {
      const batch = db.batch();
      for (const op of ops) {
        const ref = db.doc(op.path);
        if (op.kind === 'set') {
          batch.set(ref, op.data);
        } else {
          batch.update(ref, op.data);
        }
      }
      await batch.commit();
    },
    nowTimestamp() {
      return adminFirestore.Timestamp.now();
    }
  };
}

function printHelp(): void {
  console.log(`PawGuard v1 Firestore Backfill Script (Spark-safe, idempotent)

Usage:
  GOOGLE_APPLICATION_CREDENTIALS=/path/to/key.json node scripts/backfill-v1.ts --dry-run
  GOOGLE_APPLICATION_CREDENTIALS=/path/to/key.json node scripts/backfill-v1.ts --apply
  GOOGLE_APPLICATION_CREDENTIALS=/path/to/key.json node scripts/backfill-v1.ts --apply --recompute-geohash
  GOOGLE_APPLICATION_CREDENTIALS=/path/to/key.json node scripts/backfill-v1.ts --apply --strip-public-pii

Options:
  --dry-run            Default safe mode; logs counts & geohash.length > 6 without writing
  --apply              Execute batched writes (<= 500 ops/batch)
  --recompute-geohash  Recompute 6-char geohash from 0.005-deg rounded coordinates even if present
  --strip-public-pii   Clear public adopterPhone/adopterAddress/fosterPhone/fosterAddress ONLY after private/contacts exists
  --batch-size <n>     Batch size (1..500, default ${DEFAULT_BATCH_SIZE})
  --delay-ms <ms>      Pause between batches in ms (default ${DEFAULT_DELAY_MS})
  --max-writes <n>     Spark daily safety cap (default ${DEFAULT_MAX_WRITES})
  --database <id>      Firestore database ID (default ${DEFAULT_DATABASE_ID})
`);
}

const isMainEntry =
  typeof process !== 'undefined' &&
  process.argv[1] &&
  import.meta.url === pathToFileURL(process.argv[1]).href;

if (isMainEntry) {
  const cli = parseCliArgs(process.argv.slice(2));
  if (cli.showHelp) {
    printHelp();
    process.exit(0);
  }

  createFirebaseAdminAdapter(cli.databaseId)
    .then((adapter) => runBackfill(adapter, cli))
    .catch((err: unknown) => {
      console.error('[backfill-v1] Fatal error:', err instanceof Error ? err.message : err);
      process.exit(1);
    });
}
