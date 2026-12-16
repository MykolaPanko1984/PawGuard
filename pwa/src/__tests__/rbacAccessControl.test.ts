import { describe, expect, it } from 'vitest';
import { Timestamp } from 'firebase/firestore';
import {
  AnimalRecord,
  INITIAL_FILTER_STATE,
  PERMANENT_ADMIN_EMAIL,
  REGISTRY_SCOPE_PUBLIC,
  UserProfile,
  canUserWriteAnimals,
  isActiveAdmin,
  isBootstrappedAdminEmail,
  isPermanentAdminEmail,
  isProtectedAdminEmail,
  matchesAnimalFilter,
  resolveInitialSignupRole,
  resolveInitialSignupStatus,
  resolveUserStatus
} from '../types/models';
import { mapEmailAuthError, resolveSameOriginAuthDomain } from '../firebase/config';
import { clusterAnimalsByZoom, spreadOverlappingPins } from '../utils/mapPinLayout';

function makeProfile(overrides: Partial<UserProfile> = {}): UserProfile {
  return {
    id: 'uid_1',
    uid: 'uid_1',
    displayName: 'Test Volunteer',
    email: 'volunteer@example.org',
    role: 'volunteer',
    status: 'approved',
    statusUpdatedBy: null,
    statusUpdatedAt: null,
    blockReason: null,
    preferredLanguage: 'en',
    createdAt: Timestamp.fromMillis(1_700_000_000_000),
    updatedAt: Timestamp.fromMillis(1_700_000_000_000),
    ...overrides
  };
}

function makeAnimal(overrides: Partial<AnimalRecord> = {}): AnimalRecord {
  return {
    id: 'animal_rbac_1',
    registryScope: REGISTRY_SCOPE_PUBLIC,
    name: 'Patron',
    species: 'DOG',
    status: 'ON_STREET',
    shelterName: '',
    adopterName: '',
    adopterPhone: '',
    adopterAddress: '',
    fosterName: '',
    fosterPhone: '',
    fosterAddress: '',
    age: '2 years',
    sex: 'MALE',
    sterilizationStatus: 'unknown',
    tagNumber: '',
    tags: [],
    healthNotes: '',
    vaccinations: [],
    urgentAdoption: false,
    urgentReason: '',
    latitude: 50.4501,
    longitude: 30.5234,
    locationLabel: 'Kyiv',
    medicalCardName: null,
    medicalCardMimeType: null,
    medicalCardSummary: null,
    coverPhotoBase64: null,
    photoCount: 0,
    videoCount: 0,
    videoLink: null,
    createdByUid: 'uid_1',
    createdByName: 'Volunteer',
    createdByEmail: 'volunteer@example.org',
    createdByApprovedUser: true,
    updatedByUid: 'uid_1',
    updatedByName: 'Volunteer',
    createdAt: Timestamp.fromMillis(1_700_000_000_000),
    updatedAt: Timestamp.fromMillis(1_700_000_000_000),
    updateHistory: [],
    ...overrides
  };
}

describe('RBAC, Admin Bootstrapping & Pending Blind-Drop Helpers', () => {
  it('enforces punkfranuk@gmail.com as permanent admin and both default emails as protected admins', () => {
    expect(PERMANENT_ADMIN_EMAIL).toBe('punkfranuk@gmail.com');
    expect(isPermanentAdminEmail('punkfranuk@gmail.com')).toBe(true);
    expect(isPermanentAdminEmail('  PUNKFRANUK@GMAIL.COM ')).toBe(true);
    expect(isPermanentAdminEmail('testtraveler23@gmail.com')).toBe(false);

    expect(isProtectedAdminEmail('punkfranuk@gmail.com')).toBe(true);
    expect(isProtectedAdminEmail('testtraveler23@gmail.com')).toBe(true);
    expect(isProtectedAdminEmail('TESTTRAVELER23@GMAIL.COM')).toBe(true);
    expect(isProtectedAdminEmail('someone@example.com')).toBe(false);
  });

  it('requires verified email for default admin bootstrap and defaults others to pending volunteer', () => {
    expect(isBootstrappedAdminEmail('punkfranuk@gmail.com', true)).toBe(true);
    expect(isBootstrappedAdminEmail('punkfranuk@gmail.com', false)).toBe(false);
    expect(isBootstrappedAdminEmail('testtraveler23@gmail.com', true)).toBe(true);
    expect(isBootstrappedAdminEmail('testtraveler23@gmail.com', false)).toBe(false);

    expect(resolveInitialSignupRole('punkfranuk@gmail.com', true)).toBe('admin');
    expect(resolveInitialSignupStatus('punkfranuk@gmail.com', true)).toBe('approved');
    expect(resolveInitialSignupRole('testtraveler23@gmail.com', true)).toBe('admin');
    expect(resolveInitialSignupStatus('testtraveler23@gmail.com', true)).toBe('approved');

    expect(resolveInitialSignupRole('new.rescuer@example.org', true)).toBe('volunteer');
    expect(resolveInitialSignupStatus('new.rescuer@example.org', true)).toBe('pending');
    expect(resolveInitialSignupRole('punkfranuk@gmail.com', false)).toBe('volunteer');
    expect(resolveInitialSignupStatus('punkfranuk@gmail.com', false)).toBe('pending');
  });

  it('grandfathers legacy user docs without status as approved and keeps protected admins approved', () => {
    expect(resolveUserStatus(undefined, 'legacy@example.org')).toBe('approved');
    expect(resolveUserStatus(null, 'legacy@example.org')).toBe('approved');
    expect(resolveUserStatus('', 'legacy@example.org')).toBe('approved');
    expect(resolveUserStatus('pending', 'new@example.org')).toBe('pending');
    expect(resolveUserStatus('blocked', 'bad@example.org')).toBe('blocked');
    // Protected admin always resolves to approved even if stale status was written
    expect(resolveUserStatus('blocked', 'punkfranuk@gmail.com')).toBe('approved');
    expect(resolveUserStatus('pending', 'testtraveler23@gmail.com')).toBe('approved');
  });

  it('computes isActiveAdmin and canUserWriteAnimals accurately across roles and statuses', () => {
    const approvedAdmin = makeProfile({ role: 'admin', status: 'approved' });
    const pendingAdmin = makeProfile({ role: 'admin', status: 'pending' });
    const blockedAdmin = makeProfile({ role: 'admin', status: 'blocked' });
    const permanentAdminStale = makeProfile({
      email: 'punkfranuk@gmail.com',
      role: 'volunteer',
      status: 'blocked'
    });
    const pendingVolunteer = makeProfile({ role: 'volunteer', status: 'pending' });
    const pendingViewer = makeProfile({ role: 'viewer', status: 'pending' });
    const approvedVolunteer = makeProfile({ role: 'volunteer', status: 'approved' });
    const blockedVolunteer = makeProfile({ role: 'volunteer', status: 'blocked' });
    const approvedViewer = makeProfile({ role: 'viewer', status: 'approved' });

    expect(isActiveAdmin(approvedAdmin)).toBe(true);
    expect(isActiveAdmin(pendingAdmin)).toBe(false);
    expect(isActiveAdmin(blockedAdmin)).toBe(false);
    expect(isActiveAdmin(permanentAdminStale)).toBe(true);
    expect(isActiveAdmin(approvedVolunteer)).toBe(false);

    // Blind drop: pending volunteers can still submit (create) pets, pending viewers & blocked users cannot
    expect(canUserWriteAnimals(approvedAdmin)).toBe(true);
    expect(canUserWriteAnimals(approvedVolunteer)).toBe(true);
    expect(canUserWriteAnimals(pendingVolunteer)).toBe(true);
    expect(canUserWriteAnimals(pendingViewer)).toBe(false);
    expect(canUserWriteAnimals(blockedVolunteer)).toBe(false);
    expect(canUserWriteAnimals(approvedViewer)).toBe(false);
    expect(canUserWriteAnimals(null)).toBe(false);
  });

  it('includes unverified pending-user pets in map clusters, spread pins, and default filters for confirmed users', () => {
    const verifiedPet = makeAnimal({
      id: 'pet_v',
      latitude: 50.4501,
      longitude: 30.5234,
      createdByApprovedUser: true
    });
    const unverifiedPet = makeAnimal({
      id: 'pet_u',
      latitude: 49.8397,
      longitude: 24.0297,
      createdByApprovedUser: false
    });

    expect(matchesAnimalFilter(verifiedPet, { ...INITIAL_FILTER_STATE, unverifiedOnly: true })).toBe(false);
    expect(matchesAnimalFilter(unverifiedPet, { ...INITIAL_FILTER_STATE, unverifiedOnly: true })).toBe(true);
    expect(matchesAnimalFilter(verifiedPet, { ...INITIAL_FILTER_STATE, unverifiedOnly: false })).toBe(true);
    expect(matchesAnimalFilter(unverifiedPet, { ...INITIAL_FILTER_STATE, unverifiedOnly: false })).toBe(true);

    const clusters = clusterAnimalsByZoom([verifiedPet, unverifiedPet], 12);
    const clusteredIds = clusters.flatMap((c) => c.animals.map((a) => a.id));
    expect(clusteredIds).toContain('pet_u');
    expect(clusteredIds).toContain('pet_v');

    const placements = spreadOverlappingPins([verifiedPet, unverifiedPet], 16);
    expect(placements.map((p) => p.animal.id)).toContain('pet_u');
    expect(placements.map((p) => p.animal.id)).toContain('pet_v');
  });

  it('maps Firebase Email/Password auth error codes to clear localized user-facing messages', () => {
    expect(mapEmailAuthError({ code: 'auth/operation-not-allowed' })).toContain('Firebase Console');
    expect(mapEmailAuthError({ code: 'auth/operation-not-allowed' })).toContain('Sign in with Google');
    expect(mapEmailAuthError({ code: 'auth/operation-not-allowed' }, 'uk')).toContain(
      'Увійти через Google'
    );
    expect(mapEmailAuthError({ code: 'auth/invalid-credential' })).toContain('Invalid email or password');
    expect(mapEmailAuthError({ code: 'auth/email-already-in-use' })).toContain('already exists');
    expect(mapEmailAuthError({ code: 'auth/weak-password' })).toContain('6 characters');
    expect(mapEmailAuthError({ code: 'auth/invalid-email' })).toContain('valid email');
  });

  it('keeps authorized firebaseapp.com authDomain on web.app (preventing redirect_uri_mismatch) and matches same-origin on firebaseapp.com', () => {
    expect(
      resolveSameOriginAuthDomain(
        'gen-lang-client-0542576536.firebaseapp.com',
        false,
        'gen-lang-client-0542576536.web.app'
      )
    ).toBe('gen-lang-client-0542576536.firebaseapp.com');
    expect(
      resolveSameOriginAuthDomain(
        'custom.firebaseapp.com',
        false,
        'gen-lang-client-0542576536.firebaseapp.com'
      )
    ).toBe('gen-lang-client-0542576536.firebaseapp.com');
    expect(
      resolveSameOriginAuthDomain(
        'gen-lang-client-0542576536.firebaseapp.com',
        false,
        'localhost:5173'
      )
    ).toBe('gen-lang-client-0542576536.firebaseapp.com');
    expect(
      resolveSameOriginAuthDomain(
        'gen-lang-client-0542576536.firebaseapp.com',
        true,
        'gen-lang-client-0542576536.firebaseapp.com'
      )
    ).toBe('gen-lang-client-0542576536.firebaseapp.com');
  });
});
