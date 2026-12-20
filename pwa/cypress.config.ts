import { defineConfig } from 'cypress';

const AUTH_HOST = process.env.VITE_FIREBASE_AUTH_EMULATOR_HOST ?? '127.0.0.1:9099';
const FIRESTORE_HOST = process.env.VITE_FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085';
const PROJECT_ID = process.env.VITE_FIREBASE_PROJECT_ID ?? 'demo-pawguard';
const DATABASE_ID =
  process.env.VITE_FIRESTORE_DATABASE_ID ??
  'ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e';
const FAKE_API_KEY = process.env.VITE_FIREBASE_API_KEY ?? 'demo-pawguard-api-key';

function normalizeOrigin(host: string): string {
  return host.startsWith('http://') || host.startsWith('https://')
    ? host.replace(/\/$/, '')
    : `http://${host.replace(/\/$/, '')}`;
}

interface SeedUserInput {
  email: string;
  password: string;
  displayName: string;
  role: 'admin' | 'volunteer' | 'viewer';
  status?: 'pending' | 'approved' | 'blocked';
  teamIds?: string[];
  emailVerified?: boolean;
}

async function seedEmulatorUser(input: SeedUserInput): Promise<{ uid: string; email: string }> {
  const authOrigin = normalizeOrigin(AUTH_HOST);
  const signUpUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=${encodeURIComponent(FAKE_API_KEY)}`;

  let uid: string;
  const signUpRes = await fetch(signUpUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      email: input.email,
      password: input.password,
      displayName: input.displayName,
      returnSecureToken: true
    })
  });

  if (signUpRes.ok) {
    const body = (await signUpRes.json()) as { localId: string };
    uid = body.localId;
  } else {
    const errBody = (await signUpRes.json().catch(() => ({}))) as { error?: { message?: string } };
    if (errBody.error?.message !== 'EMAIL_EXISTS') {
      throw new Error(`Auth Emulator signUp failed for ${input.email}: ${JSON.stringify(errBody)}`);
    }
    const signInUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${encodeURIComponent(FAKE_API_KEY)}`;
    const signInRes = await fetch(signInUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        email: input.email,
        password: input.password,
        returnSecureToken: true
      })
    });
    if (!signInRes.ok) {
      throw new Error(`Auth Emulator signIn failed for ${input.email}: ${await signInRes.text()}`);
    }
    const body = (await signInRes.json()) as { localId: string };
    uid = body.localId;
  }

  if (input.emailVerified !== false) {
    const updateUrl = `${authOrigin}/identitytoolkit.googleapis.com/v1/projects/${encodeURIComponent(PROJECT_ID)}/accounts:update`;
    const updateRes = await fetch(updateUrl, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer owner'
      },
      body: JSON.stringify({
        localId: uid,
        emailVerified: true
      })
    });
    if (!updateRes.ok) {
      throw new Error(`Failed to verify email for ${uid}: ${await updateRes.text()}`);
    }
  }

  const firestoreOrigin = normalizeOrigin(FIRESTORE_HOST);
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DATABASE_ID)}/documents/users/${encodeURIComponent(uid)}`;
  const timestampIso = new Date(Date.now() - 1000).toISOString();
  const teamIds = input.teamIds ?? [];

  const profileRes = await fetch(docUrl, {
    method: 'PATCH',
    headers: {
      'Content-Type': 'application/json',
      Authorization: 'Bearer owner'
    },
    body: JSON.stringify({
      fields: {
        uid: { stringValue: uid },
        displayName: { stringValue: input.displayName },
        email: { stringValue: input.email },
        role: { stringValue: input.role },
        status: { stringValue: input.status ?? 'approved' },
        teamIds: {
          arrayValue: {
            values: teamIds.map((id) => ({ stringValue: id }))
          }
        },
        statusUpdatedBy: { stringValue: 'cypress_seed' },
        statusUpdatedAt: { timestampValue: timestampIso },
        blockReason: { stringValue: '' },
        preferredLanguage: { stringValue: 'en' },
        createdAt: { timestampValue: timestampIso },
        updatedAt: { timestampValue: timestampIso }
      }
    })
  });

  if (!profileRes.ok) {
    throw new Error(`Failed to seed Firestore profile users/${uid}: ${await profileRes.text()}`);
  }

  return { uid, email: input.email };
}

async function getEmulatorUserTeamIds(uid: string): Promise<string[]> {
  const firestoreOrigin = normalizeOrigin(FIRESTORE_HOST);
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DATABASE_ID)}/documents/users/${encodeURIComponent(uid)}`;
  const res = await fetch(docUrl, {
    headers: { Authorization: 'Bearer owner' }
  });
  if (!res.ok) {
    throw new Error(`Failed to read Firestore profile users/${uid}: ${await res.text()}`);
  }
  const doc = (await res.json()) as {
    fields?: {
      teamIds?: { arrayValue?: { values?: Array<{ stringValue?: string }> } };
    };
  };
  return (doc.fields?.teamIds?.arrayValue?.values ?? [])
    .map((v) => v.stringValue)
    .filter((v): v is string => typeof v === 'string');
}

async function deleteEmulatorTeam(teamId: string): Promise<null> {
  const firestoreOrigin = normalizeOrigin(FIRESTORE_HOST);
  const docUrl =
    `${firestoreOrigin}/v1/projects/${encodeURIComponent(PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DATABASE_ID)}/documents/teams/${encodeURIComponent(teamId)}`;
  const res = await fetch(docUrl, {
    method: 'DELETE',
    headers: { Authorization: 'Bearer owner' }
  });
  if (!res.ok && res.status !== 404) {
    throw new Error(`Failed to delete Firestore team teams/${teamId}: ${await res.text()}`);
  }
  return null;
}

export default defineConfig({
  e2e: {
    baseUrl: process.env.CYPRESS_BASE_URL ?? 'http://127.0.0.1:4174',
    specPattern: 'cypress/e2e/**/*.cy.ts',
    supportFile: 'cypress/support/e2e.ts',
    viewportWidth: 412,
    viewportHeight: 915,
    defaultCommandTimeout: 15_000,
    requestTimeout: 15_000,
    video: false,
    screenshotOnRunFailure: true,
    setupNodeEvents(on) {
      on('task', {
        seedEmulatorUser(input: SeedUserInput) {
          return seedEmulatorUser(input);
        },
        getEmulatorUserTeamIds(uid: string) {
          return getEmulatorUserTeamIds(uid);
        },
        deleteEmulatorTeam(teamId: string) {
          return deleteEmulatorTeam(teamId);
        }
      });
    }
  }
});
