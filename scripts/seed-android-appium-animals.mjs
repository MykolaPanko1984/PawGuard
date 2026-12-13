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

const SEED_ANIMALS = [
  {
    id: 'appium-seed-dog-male',
    name: 'Rex Appium',
    species: 'DOG',
    status: 'ON_STREET',
    shelterName: '',
    age: '4',
    sex: 'MALE',
    sterilizationStatus: 'STERILIZED',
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
    sterilizationStatus: 'NOT_STERILIZED',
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
      latitude: { doubleValue: animal.latitude },
      longitude: { doubleValue: animal.longitude },
      locationLabel: { stringValue: animal.locationLabel },
      photoCount: { integerValue: '0' },
      videoCount: { integerValue: '0' },
      createdByApprovedUser: { booleanValue: true },
      createdByUid: { stringValue: 'appium_e2e_seed' },
      createdByName: { stringValue: 'E2E Android Volunteer' },
      updatedByUid: { stringValue: 'appium_e2e_seed' },
      updatedByName: { stringValue: 'E2E Android Volunteer' },
      createdAt: { timestampValue: timestampIso },
      updatedAt: { timestampValue: timestampIso }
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
