import { test, describe, before, after, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { createRequire } from 'node:module';
import {
  encodeGeohash,
  encodeRoundedGeohash6,
  normalizeTagNumber,
  parseCliArgs,
  roundCoord005,
  runBackfill,
  type BackfillDbAdapter,
  type PendingWriteOp
} from './backfill-v1.ts';

const require = createRequire(import.meta.url);
const { initializeTestEnvironment } = require('@firebase/rules-unit-testing');

const PROJECT_ID = process.env.BACKFILL_TEST_PROJECT || 'demo-backfill-v1';
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8085'
).split(':');
const emulatorPort = parseInt(emulatorPortStr, 10);

describe('backfill-v1 pure helpers & Spark safety', () => {
  test('roundCoord005 rounds coordinates to 0.005 degree steps cleanly', () => {
    assert.equal(roundCoord005(50.4501, -90, 90), 50.45);
    assert.equal(roundCoord005(30.5234, -180, 180), 30.525);
    assert.equal(roundCoord005(50.4526, -90, 90), 50.455);
    assert.equal(roundCoord005(-95, -90, 90), -90);
    assert.equal(roundCoord005(190, -180, 180), 180);
  });

  test('encodeGeohash produces standard 6-char base32 geohash', () => {
    // Known reference vector: (57.64911, 10.40744) -> u4pruydqqvj -> 6 chars = u4pruy
    assert.equal(encodeGeohash(57.64911, 10.40744, 6), 'u4pruy');
    const kyivHash = encodeRoundedGeohash6(50.4501, 30.5234);
    assert.equal(kyivHash.length, 6);
    assert.match(kyivHash, /^[0-9b-hjkmnp-z]{6}$/);
    // Coordinates inside the same 0.005 rounding cell produce identical 6-char geohash
    assert.equal(encodeRoundedGeohash6(50.4509, 30.5241), kyivHash);
  });

  test('normalizeTagNumber trims, uppercases, caps at 32 chars, and maps blank to null', () => {
    assert.equal(normalizeTagNumber('  ua-9021  '), 'UA-9021');
    assert.equal(normalizeTagNumber('   '), null);
    assert.equal(normalizeTagNumber(''), null);
    assert.equal(normalizeTagNumber(null), null);
    assert.equal(normalizeTagNumber('a'.repeat(50))?.length, 32);
  });

  test('parseCliArgs defaults to safe dry-run and parses explicit flags', () => {
    const def = parseCliArgs([]);
    assert.equal(def.dryRun, true);
    assert.equal(def.recomputeGeohash, false);
    assert.equal(def.stripPublicPii, false);

    const custom = parseCliArgs([
      '--apply',
      '--recompute-geohash',
      '--strip-public-pii',
      '--batch-size',
      '250',
      '--delay-ms',
      '50',
      '--max-writes',
      '5000'
    ]);
    assert.equal(custom.dryRun, false);
    assert.equal(custom.recomputeGeohash, true);
    assert.equal(custom.stripPublicPii, true);
    assert.equal(custom.batchSize, 250);
    assert.equal(custom.delayMs, 50);
    assert.equal(custom.maxWrites, 5000);
  });

  test('batching honors max 500 cap and stops cleanly at Spark maxWrites guard', async () => {
    const committedBatches: PendingWriteOp[][] = [];
    const mockUsers = Array.from({ length: 12 }, (_, idx) => ({
      id: `u_${idx}`,
      data: { uid: `u_${idx}` }
    }));

    const mockAdapter: BackfillDbAdapter = {
      async listAnimals() {
        return [];
      },
      async listUsers() {
        return mockUsers;
      },
      async docExists() {
        return false;
      },
      async commitBatch(ops) {
        committedBatches.push(ops);
      },
      nowTimestamp() {
        return new Date(Date.now() - 2000);
      }
    };

    const logs: string[] = [];
    const stats = await runBackfill(mockAdapter, {
      dryRun: false,
      recomputeGeohash: false,
      stripPublicPii: false,
      batchSize: 4,
      delayMs: 0,
      maxWrites: 9,
      logger: (line) => logs.push(line)
    });

    assert.equal(stats.plannedWriteOps, 12);
    assert.equal(stats.committedWriteOps, 9);
    assert.equal(stats.batchesCommitted, 3);
    assert.deepEqual(
      committedBatches.map((b) => b.length),
      [4, 4, 1]
    );
    assert.equal(stats.stoppedAtSparkLimit, true);
    assert.ok(logs.some((l) => l.includes('Spark write safety limit')));
  });
});

describe('backfill-v1 integration against live Firestore Emulator', () => {
  let testEnv: {
    withSecurityRulesDisabled: (fn: (ctx: { firestore: () => any }) => Promise<void>) => Promise<void>;
    authenticatedContext: (uid: string, claims?: Record<string, unknown>) => { firestore: () => any };
    clearFirestore: () => Promise<void>;
    cleanup: () => Promise<void>;
  };

  function createEmulatorAdapter(): BackfillDbAdapter {
    return {
      async listAnimals() {
        let docs: Array<{ id: string; data: Record<string, unknown> }> = [];
        await testEnv.withSecurityRulesDisabled(async (ctx) => {
          const snap = await ctx.firestore().collection('animals').get();
          docs = snap.docs.map((d: any) => ({ id: d.id, data: d.data() }));
        });
        return docs;
      },
      async listUsers() {
        let docs: Array<{ id: string; data: Record<string, unknown> }> = [];
        await testEnv.withSecurityRulesDisabled(async (ctx) => {
          const snap = await ctx.firestore().collection('users').get();
          docs = snap.docs.map((d: any) => ({ id: d.id, data: d.data() }));
        });
        return docs;
      },
      async docExists(path: string) {
        let exists = false;
        await testEnv.withSecurityRulesDisabled(async (ctx) => {
          const snap = await ctx.firestore().doc(path).get();
          exists = snap.exists;
        });
        return exists;
      },
      async commitBatch(ops: PendingWriteOp[]) {
        await testEnv.withSecurityRulesDisabled(async (ctx) => {
          const db = ctx.firestore();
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
        });
      },
      nowTimestamp() {
        return new Date(Date.now() - 2000);
      }
    };
  }

  before(async () => {
    const rules = fs.readFileSync('./firestore.rules', 'utf8');
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        rules,
        host: emulatorHost,
        port: emulatorPort
      }
    });
  });

  after(async () => {
    if (testEnv) await testEnv.cleanup();
  });

  beforeEach(async () => {
    if (testEnv) await testEnv.clearFirestore();
  });

  test('--dry-run writes nothing, logs geohash.length > 6; apply migrates updatedAt/My Team query, is idempotent, and handles --recompute-geohash & --strip-public-pii', async () => {
    const past = new Date(Date.now() - 60_000);
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      // Legacy user without teamIds
      await db.collection('users').doc('legacy_user_1').set({
        uid: 'legacy_user_1',
        displayName: 'Legacy Vol',
        email: 'legacy@example.com',
        role: 'volunteer',
        status: 'approved',
        preferredLanguage: 'uk',
        createdAt: past,
        updatedAt: past
      });
      // Legacy animal WITHOUT updatedAt, geohash, teamId, isPrivate, isArchived, with adopter PII & unnormalized tagNumber
      await db.collection('animals').doc('legacy_anm_1').set({
        registryScope: 'public_rescue',
        name: 'Bim',
        species: 'DOG',
        status: 'PLACED',
        adopterName: 'Olena Koval',
        adopterPhone: '+380671112233',
        adopterAddress: 'Kyiv, Main St 10',
        age: '3 years',
        sex: 'MALE',
        tagNumber: '  ua-42 ',
        healthNotes: 'Healthy',
        vaccinations: [],
        urgentAdoption: false,
        urgentReason: '',
        latitude: 50.4501,
        longitude: 30.5234,
        locationLabel: 'Podil',
        photoCount: 0,
        videoCount: 0,
        createdByApprovedUser: true,
        createdByUid: 'legacy_user_1',
        createdByName: 'Legacy Vol',
        updatedByUid: 'legacy_user_1',
        updatedByName: 'Legacy Vol',
        createdAt: past
      });
      // Animal with overly precise 9-char geohash (length > 6) and already-populated core fields
      await db.collection('animals').doc('long_geo_anm').set({
        registryScope: 'public_rescue',
        name: 'Murka',
        species: 'CAT',
        status: 'ON_STREET',
        age: '1 year',
        sex: 'FEMALE',
        tagNumber: null,
        healthNotes: '',
        vaccinations: [],
        urgentAdoption: false,
        urgentReason: '',
        latitude: 50.4501,
        longitude: 30.5234,
        geohash: 'u8vwz4abc',
        locationLabel: 'Obolon',
        teamId: 'team_a',
        isPrivate: true,
        isArchived: false,
        photoCount: 0,
        videoCount: 0,
        createdByApprovedUser: true,
        createdByUid: 'legacy_user_1',
        createdByName: 'Legacy Vol',
        updatedByUid: 'legacy_user_1',
        updatedByName: 'Legacy Vol',
        createdAt: past,
        updatedAt: past
      });
    });

    const adapter = createEmulatorAdapter();

    // 1. DRY-RUN: zero writes, reports geohash.length > 6
    const dryLogs: string[] = [];
    const dryStats = await runBackfill(adapter, {
      dryRun: true,
      recomputeGeohash: false,
      stripPublicPii: false,
      batchSize: 500,
      delayMs: 0,
      maxWrites: 18_000,
      logger: (l) => dryLogs.push(l)
    });

    assert.equal(dryStats.dryRun, true);
    assert.equal(dryStats.committedWriteOps, 0);
    assert.equal(dryStats.geohashOver6Count, 1);
    assert.equal(dryStats.fieldUpdates.animalUpdatedAt, 1);
    assert.equal(dryStats.fieldUpdates.animalGeohash, 1);
    assert.equal(dryStats.fieldUpdates.privateContactsCreated, 1);
    assert.equal(dryStats.fieldUpdates.animalStripPublicPii, 0);
    assert.equal(dryStats.fieldUpdates.userTeamIds, 1);
    assert.ok(dryLogs.some((l) => l.includes('Animals with geohash.length > 6: 1')));

    // Confirm DB was untouched by --dry-run
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const anmSnap = await ctx.firestore().collection('animals').doc('legacy_anm_1').get();
      assert.equal(anmSnap.data().updatedAt, undefined);
      assert.equal(anmSnap.data().teamId, undefined);
      const userSnap = await ctx.firestore().collection('users').doc('legacy_user_1').get();
      assert.equal(userSnap.data().teamIds, undefined);
    });

    // 2. APPLY (default safe mode: copies PII to private/contacts, keeps public PII intact)
    const applyStats = await runBackfill(adapter, {
      dryRun: false,
      recomputeGeohash: false,
      stripPublicPii: false,
      batchSize: 500,
      delayMs: 0,
      maxWrites: 18_000,
      logger: () => {}
    });
    assert.ok(applyStats.committedWriteOps > 0);

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      const anm = (await db.collection('animals').doc('legacy_anm_1').get()).data();
      assert.equal(anm.isArchived, false);
      assert.equal(anm.isPrivate, false);
      assert.equal(anm.teamId, null);
      assert.equal(anm.tagNumber, 'UA-42');
      assert.equal(anm.geohash.length, 6);
      assert.ok(anm.updatedAt != null, 'updatedAt must be populated as valid Timestamp');
      // Public PII must still remain intact until --strip-public-pii is explicitly passed
      assert.equal(anm.adopterPhone, '+380671112233');

      const privLoc = (await db.doc('animals/legacy_anm_1/private/location').get()).data();
      assert.equal(privLoc.latitude, 50.4501);
      assert.equal(privLoc.longitude, 30.5234);

      const privContacts = (await db.doc('animals/legacy_anm_1/private/contacts').get()).data();
      assert.equal(privContacts.adopterPhone, '+380671112233');
      assert.equal(privContacts.adopterAddress, 'Kyiv, Main St 10');

      const user = (await db.collection('users').doc('legacy_user_1').get()).data();
      assert.deepEqual(user.teamIds, []);

      // Without --recompute-geohash, existing 9-char geohash on long_geo_anm was NOT overwritten
      const longGeo = (await db.collection('animals').doc('long_geo_anm').get()).data();
      assert.equal(longGeo.geohash, 'u8vwz4abc');
      assert.equal(longGeo.teamId, 'team_a');
      assert.equal(longGeo.isPrivate, true);
    });

    // Verify migrated doc without original updatedAt now appears in the "My Team" query
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await db.collection('users').doc('legacy_user_1').update({ teamIds: ['team_a', 'team_b'] });
      await db.collection('animals').doc('legacy_anm_1').update({ teamId: 'team_a' });
    });
    const volDb = testEnv.authenticatedContext('legacy_user_1', {
      email: 'legacy@example.com'
    }).firestore();
    const myTeamSnap = await volDb
      .collection('animals')
      .where('isArchived', '==', false)
      .where('teamId', 'in', ['team_a', 'team_b'])
      .orderBy('updatedAt', 'desc')
      .limit(50)
      .get();
    const returnedIds = myTeamSnap.docs.map((d: any) => d.id);
    assert.ok(returnedIds.includes('legacy_anm_1'), 'Migrated doc should appear in My Team query');

    // 3. IDEMPOTENT RE-RUN without --recompute-geohash: 0 writes
    const rerunStats = await runBackfill(adapter, {
      dryRun: false,
      recomputeGeohash: false,
      stripPublicPii: false,
      batchSize: 500,
      delayMs: 0,
      maxWrites: 18_000,
      logger: () => {}
    });
    assert.equal(rerunStats.plannedWriteOps, 0);
    assert.equal(rerunStats.committedWriteOps, 0);

    // 4. --recompute-geohash shrinks 9-char geohash to 6 chars
    const recomputeStats = await runBackfill(adapter, {
      dryRun: false,
      recomputeGeohash: true,
      stripPublicPii: false,
      batchSize: 500,
      delayMs: 0,
      maxWrites: 18_000,
      logger: () => {}
    });
    assert.equal(recomputeStats.fieldUpdates.animalGeohash, 1);
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const longGeo = (await ctx.firestore().collection('animals').doc('long_geo_anm').get()).data();
      assert.equal(longGeo.geohash.length, 6);
    });

    // 5. --strip-public-pii removes public adopter/foster PII while preserving private/contacts
    const stripStats = await runBackfill(adapter, {
      dryRun: false,
      recomputeGeohash: false,
      stripPublicPii: true,
      batchSize: 500,
      delayMs: 0,
      maxWrites: 18_000,
      logger: () => {}
    });
    assert.equal(stripStats.fieldUpdates.animalStripPublicPii, 1);
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      const anm = (await db.collection('animals').doc('legacy_anm_1').get()).data();
      assert.equal(anm.adopterPhone, '');
      assert.equal(anm.adopterAddress, '');
      const privContacts = (await db.doc('animals/legacy_anm_1/private/contacts').get()).data();
      assert.equal(privContacts.adopterPhone, '+380671112233');
    });
  });
});
