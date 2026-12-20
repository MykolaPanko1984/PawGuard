#!/usr/bin/env node
/**
 * Idempotently seeds deterministic baseline animal records into the local Firestore Emulator
 * (port 8085) for the Android Appium E2E filter and search suite.
 *
 * Conforms strictly to `docs/schema-contract.md` (`/animals/{animalId}`).
 */

const FIRESTORE_HOST = process.env.FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085';
const PROJECT_ID = process.env.FIREBASE_PROJECT_ID ?? 'gen-lang-client-0542576536';
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ??
  'ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e';

function normalizeOrigin(host) {
  return host.startsWith('http://') || host.startsWith('https://')
    ? host.replace(/\/$/, '')
    : `http://${host.replace(/\/$/, '')}`;
}

const BASE32 = '0123456789bcdefghjkmnpqrstuvwxyz';
const PUBLIC_COORD_ROUND_STEP = 0.005;
const GEOHASH_PRECISION = 6;

function roundCoord005(value) {
  const stepped = Math.round(value / PUBLIC_COORD_ROUND_STEP) * PUBLIC_COORD_ROUND_STEP;
  const rounded = Math.round(stepped * 1000) / 1000;
  return rounded === 0 ? 0 : rounded;
}

function encodeGeohash6(latitude, longitude) {
  let latMin = -90.0;
  let latMax = 90.0;
  let lngMin = -180.0;
  let lngMax = 180.0;
  let isLng = true;
  let bit = 0;
  let ch = 0;
  let hash = '';

  while (hash.length < GEOHASH_PRECISION) {
    if (isLng) {
      const mid = (lngMin + lngMax) / 2;
      if (longitude >= mid) {
        ch = (ch << 1) | 1;
        lngMin = mid;
      } else {
        ch <<= 1;
        lngMax = mid;
      }
    } else {
      const mid = (latMin + latMax) / 2;
      if (latitude >= mid) {
        ch = (ch << 1) | 1;
        latMin = mid;
      } else {
        ch <<= 1;
        latMax = mid;
      }
    }
    isLng = !isLng;
    bit += 1;
    if (bit === 5) {
      hash += BASE32[ch];
      bit = 0;
      ch = 0;
    }
  }
  return hash;
}

const SEED_ANIMALS = [
  {
    id: 'appium-seed-dog-male',
    name: 'Rex Appium',
    species: 'DOG',
    status: 'ON_STREET',
    shelterName: '',
    age: '4',
    sex: 'MALE',
    sterilizationStatus: 'sterilized',
    tagNumber: 'APPIUM-001',
    tags: ['friendly', 'sterilized'],
    healthNotes: 'Seeded male dog for Appium E2E search and filter tests.',
    vaccinations: ['Rabies'],
    urgentAdoption: false,
    urgentReason: '',
    latitude: 50.4501,
    longitude: 30.5234,
    locationLabel: 'Kyiv Center'
  },
  {
    id: 'appium-seed-cat-female',
    name: 'Luna Appium',
    species: 'CAT',
    status: 'IN_SHELTER',
    shelterName: 'Appium Rescue Shelter',
    age: '2',
    sex: 'FEMALE',
    sterilizationStatus: 'not_sterilized',
    tagNumber: 'APPIUM-002',
    tags: ['shy'],
    healthNotes: 'Seeded female cat for Appium E2E search and filter tests.',
    vaccinations: [],
    urgentAdoption: false,
    urgentReason: '',
    latitude: 50.4547,
    longitude: 30.5238,
    locationLabel: 'Podil District'
  }
];

async function upsertAnimal(firestoreOrigin, animal) {
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DATABASE_ID)}/documents/animals/${encodeURIComponent(animal.id)}`;

  const timestampIso = new Date(Date.now() - 2000).toISOString();
  const roundedLat = roundCoord005(animal.latitude);
  const roundedLng = roundCoord005(animal.longitude);
  const geohash = encodeGeohash6(roundedLat, roundedLng);
  const body = {
    fields: {
      registryScope: { stringValue: 'public_rescue' },
      name: { stringValue: animal.name },
      species: { stringValue: animal.species },
      status: { stringValue: animal.status },
      shelterName: { stringValue: animal.shelterName },
      age: { stringValue: animal.age },
      sex: { stringValue: animal.sex },
      sterilizationStatus: { stringValue: animal.sterilizationStatus },
      tagNumber: { stringValue: animal.tagNumber },
      tags: {
        arrayValue: {
          values: animal.tags.map((tag) => ({ stringValue: tag }))
        }
      },
      healthNotes: { stringValue: animal.healthNotes },
      vaccinations: {
        arrayValue: {
          values: animal.vaccinations.map((v) => ({ stringValue: v }))
        }
      },
      urgentAdoption: { booleanValue: animal.urgentAdoption },
      urgentReason: { stringValue: animal.urgentReason },
      latitude: { doubleValue: roundedLat },
      longitude: { doubleValue: roundedLng },
      geohash: { stringValue: geohash },
      locationLabel: { stringValue: animal.locationLabel },
      teamId: { nullValue: null },
      isPrivate: { booleanValue: false },
      isArchived: { booleanValue: false },
      photoCount: { integerValue: '0' },
      videoCount: { integerValue: '0' },
      createdByApprovedUser: { booleanValue: true },
      createdByUid: { stringValue: 'appium_e2e_seed' },
      createdByName: { stringValue: 'E2E Android Volunteer' },
      updatedByUid: { stringValue: 'appium_e2e_seed' },
      updatedByName: { stringValue: 'E2E Android Volunteer' },
      createdAt: { timestampValue: timestampIso },
      updatedAt: { timestampValue: timestampIso },
      updateHistory: { arrayValue: {} }
    }
  };

  const res = await fetch(docUrl, {
    method: 'PATCH',
    headers: {
      'Content-Type': 'application/json',
      Authorization: 'Bearer owner'
    },
    body: JSON.stringify(body)
  });

  if (!res.ok) {
    throw new Error(
      `Firestore animal upsert failed for ${animal.id} (HTTP ${res.status}): ${await res.text()}`
    );
  }

  console.log(`[seed-appium-animals] Seeded animals/${animal.id} (${animal.name}, ${animal.species}/${animal.sex})`);
}

async function main() {
  const firestoreOrigin = normalizeOrigin(FIRESTORE_HOST);
  for (const animal of SEED_ANIMALS) {
    await upsertAnimal(firestoreOrigin, animal);
  }
  console.log('[seed-appium-animals] Baseline animal seeding complete.');
}

main().catch((err) => {
  console.error('[seed-appium-animals] FATAL:', err);
  process.exit(1);
});
