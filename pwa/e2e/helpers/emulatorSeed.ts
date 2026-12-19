import { computePublicGeohash6, roundPublicCoordinates } from '../../src/utils/geoV1';

export interface EmulatorAccount {
  email: string;
  password: string;
  displayName?: string;
  role?: 'admin' | 'volunteer' | 'viewer';
  status?: 'pending' | 'approved' | 'blocked';
  blockReason?: string;
  teamIds?: string[];
  seedFirestoreProfile?: boolean;
  emailVerified?: boolean;
}

export interface SeededEmulatorUser {
  uid: string;
  email: string;
  idToken: string;
}

const DEFAULT_AUTH_HOST = process.env.VITE_FIREBASE_AUTH_EMULATOR_HOST ?? '127.0.0.1:9099';
const DEFAULT_FIRESTORE_HOST = process.env.VITE_FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085';
const DEFAULT_PROJECT_ID = process.env.VITE_FIREBASE_PROJECT_ID ?? 'demo-pawguard';
const DEFAULT_DATABASE_ID =
  process.env.VITE_FIRESTORE_DATABASE_ID ??
  'ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e';
const FAKE_API_KEY = process.env.VITE_FIREBASE_API_KEY ?? 'demo-pawguard-api-key';

function normalizeOrigin(host: string): string {
  return host.startsWith('http://') || host.startsWith('https://')
    ? host.replace(/\/$/, '')
    : `http://${host.replace(/\/$/, '')}`;
}

export function getWebTestCredentials(): Required<
  Pick<EmulatorAccount, 'email' | 'password' | 'displayName'>
> {
  return {
    email: (process.env.E2E_WEB_EMAIL ?? 'e2e-web@pawguard.test').trim(),
    password: process.env.E2E_WEB_PASSWORD ?? 'PawGuardWebE2E!2026',
    displayName: process.env.E2E_WEB_DISPLAY_NAME ?? 'E2E Web Volunteer'
  };
}

export async function assertEmulatorsReachable(): Promise<void> {
  const authOrigin = normalizeOrigin(DEFAULT_AUTH_HOST);
  const firestoreOrigin = normalizeOrigin(DEFAULT_FIRESTORE_HOST);

  try {
    const authRes = await fetch(`${authOrigin}/`);
    if (!authRes.ok && authRes.status >= 500) {
      throw new Error(`HTTP ${authRes.status}`);
    }
  } catch (err) {
    throw new Error(
      `Firebase Auth Emulator is not reachable at ${authOrigin}. Start emulators first with: firebase emulators:start --only auth,firestore (cause: ${String(err)})`
    );
  }

  try {
    const fsRes = await fetch(`${firestoreOrigin}/`);
    if (!fsRes.ok && fsRes.status >= 500) {
      throw new Error(`HTTP ${fsRes.status}`);
    }
  } catch (err) {
    throw new Error(
      `Firebase Firestore Emulator is not reachable at ${firestoreOrigin}. Start emulators first with: firebase emulators:start --only auth,firestore (cause: ${String(err)})`
    );
  }
}

/**
 * Upserts `/users/{uid}` in the local Firestore Emulator using the official Emulator Admin bypass
 * (`Authorization: Bearer owner`) so CI smoke accounts start with the required RBAC role & status.
 */
export async function ensureEmulatorUserProfile(
  user: Pick<SeededEmulatorUser, 'uid' | 'email'>,
  options: {
    displayName?: string;
    role?: 'admin' | 'volunteer' | 'viewer';
    status?: 'pending' | 'approved' | 'blocked';
    blockReason?: string;
    teamIds?: string[];
    preferredLanguage?: 'en' | 'uk';
  } = {}
): Promise<void> {
  const firestoreOrigin = normalizeOrigin(DEFAULT_FIRESTORE_HOST);
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(DEFAULT_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DEFAULT_DATABASE_ID)}/documents/users/${encodeURIComponent(user.uid)}`;

  // Offset by 1s to guarantee createdAt/updatedAt <= request.time in firestore.rules
  const timestampIso = new Date(Date.now() - 1000).toISOString();
  const role = options.role ?? 'volunteer';
  const status = options.status ?? 'approved';
  const teamIds = options.teamIds ?? [];
  const body = {
    fields: {
      uid: { stringValue: user.uid },
      displayName: { stringValue: options.displayName ?? 'E2E Web Volunteer' },
      email: { stringValue: user.email },
      role: { stringValue: role },
      status: { stringValue: status },
      teamIds: {
        arrayValue: {
          values: teamIds.map((id) => ({ stringValue: id }))
        }
      },
      statusUpdatedBy: { stringValue: 'e2e_emulator_seed' },
      statusUpdatedAt: { timestampValue: timestampIso },
      blockReason: { stringValue: options.blockReason ?? '' },
      preferredLanguage: { stringValue: options.preferredLanguage ?? 'en' },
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
      `Failed to seed Firestore Emulator profile users/${user.uid} (HTTP ${res.status}): ${await res.text()}`
    );
  }
}

/**
 * Idempotently ensures the isolated CI user exists in the Firebase Auth Emulator and has an
 * approved volunteer profile in the Firestore Emulator (unless `seedFirestoreProfile: false`).
 */
export async function ensureEmulatorUser(
  account: EmulatorAccount
): Promise<SeededEmulatorUser> {
  const authOrigin = normalizeOrigin(DEFAULT_AUTH_HOST);
  const signUpUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=${encodeURIComponent(FAKE_API_KEY)}`;

  let seededUser: SeededEmulatorUser;
  const signUpRes = await fetch(signUpUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      email: account.email,
      password: account.password,
      displayName: account.displayName ?? 'E2E Volunteer',
      returnSecureToken: true
    })
  });

  if (signUpRes.ok) {
    const body = (await signUpRes.json()) as {
      localId: string;
      email: string;
      idToken: string;
    };
    seededUser = {
      uid: body.localId,
      email: body.email,
      idToken: body.idToken
    };
  } else {
    const errBody = (await signUpRes.json().catch(() => ({}))) as {
      error?: { message?: string };
    };

    if (errBody.error?.message !== 'EMAIL_EXISTS') {
      throw new Error(
        `Failed to create Auth Emulator user ${account.email}: ${JSON.stringify(errBody)}`
      );
    }

    const signInUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${encodeURIComponent(FAKE_API_KEY)}`;
    const signInRes = await fetch(signInUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        email: account.email,
        password: account.password,
        returnSecureToken: true
      })
    });

    if (!signInRes.ok) {
      const signInErr = await signInRes.text();
      throw new Error(
        `Failed to verify existing Auth Emulator user ${account.email}: ${signInErr}`
      );
    }

    const body = (await signInRes.json()) as {
      localId: string;
      email: string;
      idToken: string;
    };
    seededUser = {
      uid: body.localId,
      email: body.email,
      idToken: body.idToken
    };
  }

  if (typeof account.emailVerified === 'boolean') {
    await setEmulatorEmailVerified(seededUser.uid, account.emailVerified);
  }

  if (account.seedFirestoreProfile !== false) {
    await ensureEmulatorUserProfile(seededUser, {
      displayName: account.displayName ?? 'E2E Web Volunteer',
      role: account.role ?? 'volunteer',
      status: account.status ?? 'approved',
      blockReason: account.blockReason ?? '',
      teamIds: account.teamIds ?? []
    });
  }

  return seededUser;
}

/**
 * Sets `emailVerified` on a Firebase Auth Emulator account using the Emulator Admin bypass
 * (`Authorization: Bearer owner`) so tests can exercise verified-email Firestore rules
 * (such as default admin bootstrapping for `punkfranuk@gmail.com` and `testtraveler23@gmail.com`).
 */
export async function setEmulatorEmailVerified(
  uid: string,
  emailVerified: boolean = true
): Promise<void> {
  const authOrigin = normalizeOrigin(DEFAULT_AUTH_HOST);
  const updateUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/projects/${encodeURIComponent(DEFAULT_PROJECT_ID)}/accounts:update`;

  const res = await fetch(updateUrl, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: 'Bearer owner'
    },
    body: JSON.stringify({
      localId: uid,
      emailVerified
    })
  });

  if (!res.ok) {
    throw new Error(
      `Failed to set emailVerified=${emailVerified} for Auth Emulator user ${uid} (HTTP ${res.status}): ${await res.text()}`
    );
  }
}

/**
 * Seeds an `/animals/{id}` document directly in the Firestore Emulator using the Emulator Admin
 * bypass (`Authorization: Bearer owner`) so E2E tests can deterministically set up multi-volunteer
 * and legacy-record datasets (including records omitting `sterilizationStatus` / `createdByEmail`).
 */
export async function seedEmulatorAnimal(animal: {
  id: string;
  name: string;
  species?: 'DOG' | 'CAT';
  status?: 'ON_STREET' | 'IN_SHELTER' | 'IN_FOSTER' | 'PLACED';
  sterilizationStatus?: 'sterilized' | 'not_sterilized' | 'unknown';
  tags?: string[];
  tagNumber?: string;
  latitude?: number;
  longitude?: number;
  locationLabel?: string;
  teamId?: string | null;
  isPrivate?: boolean;
  isArchived?: boolean;
  createdByUid: string;
  createdByName: string;
  createdByEmail?: string;
  createdByApprovedUser?: boolean;
  timestampOffsetMs?: number;
}): Promise<void> {
  const firestoreOrigin = normalizeOrigin(DEFAULT_FIRESTORE_HOST);
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(DEFAULT_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DEFAULT_DATABASE_ID)}/documents/animals/${encodeURIComponent(animal.id)}`;

  const rawLat = animal.latitude ?? 50.4501;
  const rawLng = animal.longitude ?? 30.5234;
  const rounded = roundPublicCoordinates(rawLat, rawLng);
  const geohash = computePublicGeohash6(rawLat, rawLng);
  const tsIso = new Date(Date.now() - (animal.timestampOffsetMs ?? 5000)).toISOString();
  const fields: Record<string, unknown> = {
    registryScope: { stringValue: 'public_rescue' },
    name: { stringValue: animal.name },
    species: { stringValue: animal.species ?? 'DOG' },
    status: { stringValue: animal.status ?? 'ON_STREET' },
    shelterName: { stringValue: '' },
    age: { stringValue: '2 years' },
    sex: { stringValue: 'UNKNOWN' },
    tagNumber: { stringValue: animal.tagNumber ?? '' },
    tags: {
      arrayValue: {
        values: (animal.tags ?? []).map((t) => ({ stringValue: t }))
      }
    },
    healthNotes: { stringValue: 'Seeded E2E record' },
    vaccinations: { arrayValue: {} },
    urgentAdoption: { booleanValue: false },
    urgentReason: { stringValue: '' },
    latitude: { doubleValue: rounded.latitude },
    longitude: { doubleValue: rounded.longitude },
    geohash: { stringValue: geohash },
    locationLabel: { stringValue: animal.locationLabel ?? 'Kyiv Central' },
    teamId: animal.teamId ? { stringValue: animal.teamId } : { nullValue: null },
    isPrivate: { booleanValue: Boolean(animal.teamId && animal.isPrivate) },
    isArchived: { booleanValue: Boolean(animal.isArchived) },
    photoCount: { integerValue: '0' },
    videoCount: { integerValue: '0' },
    createdByUid: { stringValue: animal.createdByUid },
    createdByName: { stringValue: animal.createdByName },
    createdByApprovedUser: { booleanValue: animal.createdByApprovedUser ?? true },
    updatedByUid: { stringValue: animal.createdByUid },
    updatedByName: { stringValue: animal.createdByName },
    createdAt: { timestampValue: tsIso },
    updatedAt: { timestampValue: tsIso },
    updateHistory: { arrayValue: {} }
  };

  if (animal.sterilizationStatus !== undefined) {
    fields.sterilizationStatus = { stringValue: animal.sterilizationStatus };
  }
  if (animal.createdByEmail !== undefined) {
    fields.createdByEmail = { stringValue: animal.createdByEmail };
  }

  const res = await fetch(docUrl, {
    method: 'PATCH',
    headers: {
      'Content-Type': 'application/json',
      Authorization: 'Bearer owner'
    },
    body: JSON.stringify({ fields })
  });

  if (!res.ok) {
    throw new Error(
      `Failed to seed Firestore Emulator animal animals/${animal.id} (HTTP ${res.status}): ${await res.text()}`
    );
  }
}

/**
 * Deletes `/users/{uid}` in the local Firestore Emulator using Emulator Admin bypass
 * so tests like AUTH-01 / AUTH-02 can verify fresh default-admin profile provisioning
 * even if a prior test created the user document.
 */
export async function deleteEmulatorUserProfile(uid: string): Promise<void> {
  const firestoreOrigin = normalizeOrigin(DEFAULT_FIRESTORE_HOST);
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(DEFAULT_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DEFAULT_DATABASE_ID)}/documents/users/${encodeURIComponent(uid)}`;

  const res = await fetch(docUrl, {
    method: 'DELETE',
    headers: {
      Authorization: 'Bearer owner'
    }
  });
  if (!res.ok && res.status !== 404) {
    throw new Error(
      `Failed to delete Firestore Emulator profile users/${uid} (HTTP ${res.status}): ${await res.text()}`
    );
  }
}

export async function seedEmulatorTeam(team: {
  id: string;
  name: string;
  isActive?: boolean;
}): Promise<void> {
  const firestoreOrigin = normalizeOrigin(DEFAULT_FIRESTORE_HOST);
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(DEFAULT_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DEFAULT_DATABASE_ID)}/documents/teams/${encodeURIComponent(team.id)}`;
  const tsIso = new Date(Date.now() - 1000).toISOString();
  const res = await fetch(docUrl, {
    method: 'PATCH',
    headers: {
      'Content-Type': 'application/json',
      Authorization: 'Bearer owner'
    },
    body: JSON.stringify({
      fields: {
        name: { stringValue: team.name },
        isActive: { booleanValue: team.isActive ?? true },
        createdAt: { timestampValue: tsIso },
        updatedAt: { timestampValue: tsIso }
      }
    })
  });
  if (!res.ok) {
    throw new Error(
      `Failed to seed Firestore Emulator team teams/${team.id} (HTTP ${res.status}): ${await res.text()}`
    );
  }
}

export async function deleteEmulatorTeam(teamId: string): Promise<void> {
  const firestoreOrigin = normalizeOrigin(DEFAULT_FIRESTORE_HOST);
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(DEFAULT_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DEFAULT_DATABASE_ID)}/documents/teams/${encodeURIComponent(teamId)}`;
  const res = await fetch(docUrl, {
    method: 'DELETE',
    headers: { Authorization: 'Bearer owner' }
  });
  if (!res.ok && res.status !== 404) {
    throw new Error(
      `Failed to delete Firestore Emulator team teams/${teamId} (HTTP ${res.status}): ${await res.text()}`
    );
  }
}

export async function deleteEmulatorAnimal(animalId: string): Promise<void> {
  const firestoreOrigin = normalizeOrigin(DEFAULT_FIRESTORE_HOST);
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(DEFAULT_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DEFAULT_DATABASE_ID)}/documents/animals/${encodeURIComponent(animalId)}`;
  const res = await fetch(docUrl, {
    method: 'DELETE',
    headers: { Authorization: 'Bearer owner' }
  });
  if (!res.ok && res.status !== 404) {
    throw new Error(
      `Failed to delete Firestore Emulator animal animals/${animalId} (HTTP ${res.status}): ${await res.text()}`
    );
  }
}



