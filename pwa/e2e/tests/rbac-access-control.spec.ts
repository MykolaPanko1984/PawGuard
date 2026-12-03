import { expect, test } from '../fixtures/base.fixture';
import { ensureEmulatorUser } from '../helpers/emulatorSeed';
import { createUniqueTestSuffix } from '../helpers/testData';

/**
 * Every test in this suite exercises multi-role authentication transitions (Sign-Up, Pending,
 * Admin Moderation, Blocked Lockout, Bootstrapped Admin, Top-Bar Logout), so we isolate browser
 * storage completely and never share or mutate the smoke suite's cached session.
 */
test.use({ storageState: { cookies: [], origins: [] } });

test.describe('RBAC, Moderation & Email/Password Auth', () => {
  test('email sign-up validation, pending blind-drop submission, and top-right logout', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const volunteerEmail = `pending-vol-${suffix}@pawguard.test`;
    const password = 'PawGuardUser!2026';
    const blindDropPetName = `BlindDropDog-${suffix}`;

    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();

    // 1. Password mismatch validation blocks sign-up and shows inline auth error banner
    await pages.auth.signUpWithEmail(
      'Pending Volunteer',
      volunteerEmail,
      password,
      'WrongConfirm!2026'
    );
    await expect(pages.auth.errorBanner).toBeVisible();
    await expect(pages.auth.root).toBeVisible();

    // 2. Valid Email/Password Sign-Up creates a new pending volunteer account
    await pages.auth.signUpWithEmail('Pending Volunteer', volunteerEmail, password, password);
    await pages.dashboard.waitUntilAuthenticated();

    // Pending volunteers must NOT see the Admin tab
    await expect(pages.dashboard.adminTab).toHaveCount(0);

    // 3. Pure blind-drop isolation on Animals List & Map
    await pages.dashboard.openAnimalsTabAsPending();
    await expect(pages.dashboard.pendingApprovalBanner).toBeVisible();
    await expect(pages.dashboard.pendingSubmitPetCta).toBeVisible();
    await expect(pages.dashboard.animalsSearchInput).toHaveCount(0);

    await pages.dashboard.openMapTab();
    await expect(pages.dashboard.pendingApprovalBanner).toBeVisible();
    await expect(pages.dashboard.mapSearchInput).toHaveCount(0);

    // 4. Submit a new pet from the Pending empty-state CTA -> blind drop without opening detail
    await pages.dashboard.openAnimalsTabAsPending();
    await pages.dashboard.pendingSubmitPetCta.click();
    await pages.petEditor.expectVisible();
    await pages.petEditor.fillForm({
      name: blindDropPetName,
      species: 'DOG',
      locationLabel: 'Podil Blind Drop Station',
      healthNotes: 'Submitted by pending volunteer via blind drop'
    });
    await pages.petEditor.save();
    await expect(pages.petEditor.root).toBeHidden({ timeout: 15_000 });

    // Detail view must NOT open and catalog remains strictly locked
    await expect(pages.petDetail.root).toHaveCount(0);
    await expect(pages.dashboard.pendingAnimalsEmptyState).toBeVisible();
    await expect(pages.dashboard.animalsSearchInput).toHaveCount(0);

    // 5. Top-right Logout button clears session and persists across reload
    await pages.dashboard.logoutFromTopBar();
    await pages.auth.expectVisible();
    await page.reload();
    await pages.auth.expectVisible();
  });

  test('admin moderation lifecycle: guards, approve, unverified badge/filter, role promotion, block, lockout, and unblock', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const adminPassword = 'PawGuardAdmin!2026';
    const volunteerPassword = 'PawGuardVol!2026';
    const adminEmail = `rbac-admin-${suffix}@pawguard.test`;
    const volunteerEmail = `rbac-vol-${suffix}@pawguard.test`;
    const unverifiedPetName = `UnverifiedStray-${suffix}`;
    const blockReason = 'Repeated spam submissions during rescue shift';

    // Seed isolated admin + pending volunteer + read-only protected default admin
    const seededAdmin = await ensureEmulatorUser({
      email: adminEmail,
      password: adminPassword,
      displayName: 'Shift Coordinator Admin',
      role: 'admin',
      status: 'approved',
      emailVerified: true
    });
    const seededVolunteer = await ensureEmulatorUser({
      email: volunteerEmail,
      password: volunteerPassword,
      displayName: 'Field Volunteer Candidate',
      role: 'volunteer',
      status: 'pending'
    });
    const protectedAdmin = await ensureEmulatorUser({
      email: 'punkfranuk@gmail.com',
      password: adminPassword,
      displayName: 'PawGuard Founder',
      role: 'admin',
      status: 'approved',
      emailVerified: true
    });

    // 1. Pending volunteer signs in via Email/Password and submits an unverified pet
    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail(volunteerEmail, volunteerPassword);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTabAsPending();

    await pages.dashboard.pendingSubmitPetCta.click();
    await pages.petEditor.expectVisible();
    await pages.petEditor.fillForm({
      name: unverifiedPetName,
      species: 'CAT',
      locationLabel: 'Obolon Yard',
      healthNotes: 'Blind-drop unverified entry'
    });
    await pages.petEditor.save();
    await expect(pages.petEditor.root).toBeHidden({ timeout: 15_000 });
    await expect(pages.dashboard.pendingAnimalsEmptyState).toBeVisible();
    await pages.dashboard.logoutFromTopBar();
    await pages.auth.expectVisible();

    // 2. Approved admin signs in and inspects User Directory guards
    await pages.auth.signInWithEmail(adminEmail, adminPassword);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAdminTab();
    await pages.admin.expectDirectoryVisible();

    // Self-lockout protection: own role dropdown disabled & no Block button
    await pages.admin.searchUsers(adminEmail);
    await expect(pages.admin.userCard(seededAdmin.uid)).toBeVisible({ timeout: 15_000 });
    await expect(pages.admin.roleDropdown(seededAdmin.uid)).toBeDisabled();
    await expect(pages.admin.blockButton(seededAdmin.uid)).toHaveCount(0);

    // Protected default admin guard: punkfranuk@gmail.com cannot be demoted or blocked
    await pages.admin.searchUsers('punkfranuk@gmail.com');
    await expect(pages.admin.userCard(protectedAdmin.uid)).toBeVisible({ timeout: 15_000 });
    await expect(pages.admin.roleDropdown(protectedAdmin.uid)).toBeDisabled();
    await expect(pages.admin.blockButton(protectedAdmin.uid)).toHaveCount(0);

    // 3. Approve pending volunteer from Pending filter
    await pages.admin.clearSearch();
    await pages.admin.selectStatusFilter('pending');
    await pages.admin.searchUsers(volunteerEmail);
    await expect(pages.admin.userCard(seededVolunteer.uid)).toBeVisible({ timeout: 15_000 });
    await pages.admin.approveUser(seededVolunteer.uid);

    // 4. Verify unverified pet badge & filter on Animals List
    await pages.dashboard.openAnimalsTab();
    await pages.dashboard.unverifiedFilterChip.click();
    await pages.dashboard.searchAnimals(unverifiedPetName);
    const unverifiedCard = pages.dashboard.animalCardByName(unverifiedPetName).first();
    await expect(unverifiedCard).toBeVisible({ timeout: 20_000 });
    await expect(
      unverifiedCard.locator('[data-testid="unverified_submission_badge"]')
    ).toBeVisible();

    // 5. Promote approved volunteer to Admin (Block button hides), then demote back to Volunteer
    await pages.dashboard.openAdminTab();
    await pages.admin.expectDirectoryVisible();
    await pages.admin.selectStatusFilter('approved');
    await pages.admin.searchUsers(volunteerEmail);
    await expect(pages.admin.userCard(seededVolunteer.uid)).toBeVisible({ timeout: 15_000 });

    await pages.admin.changeUserRole(seededVolunteer.uid, 'admin');
    await expect(pages.admin.blockButton(seededVolunteer.uid)).toHaveCount(0);

    await pages.admin.changeUserRole(seededVolunteer.uid, 'volunteer');
    await expect(pages.admin.blockButton(seededVolunteer.uid)).toBeVisible({ timeout: 15_000 });

    // 6. Block volunteer with a custom reason
    await pages.admin.blockUser(seededVolunteer.uid, blockReason);
    await pages.admin.selectStatusFilter('blocked');
    await expect(pages.admin.userCard(seededVolunteer.uid)).toBeVisible({ timeout: 15_000 });
    await expect(pages.admin.unblockButton(seededVolunteer.uid)).toBeVisible();

    // Admin signs out via top-right Logout button
    await pages.dashboard.logoutFromTopBar();
    await pages.auth.expectVisible();

    // 7. Blocked volunteer signs in -> forced onto Blocked Account screen with reason & no catalog
    await pages.auth.signInWithEmail(volunteerEmail, volunteerPassword);
    await pages.blocked.expectVisible(blockReason);
    await expect(pages.dashboard.animalsTab).toHaveCount(0);
    await pages.blocked.logout();
    await pages.auth.expectVisible();

    // 8. Admin signs back in and unblocks volunteer
    await pages.auth.signInWithEmail(adminEmail, adminPassword);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAdminTab();
    await pages.admin.expectDirectoryVisible();
    await pages.admin.selectStatusFilter('blocked');
    await pages.admin.searchUsers(volunteerEmail);
    await pages.admin.unblockUser(seededVolunteer.uid);
    await pages.dashboard.logoutFromTopBar();
    await pages.auth.expectVisible();

    // 9. Unblocked volunteer signs in and now has full approved catalog access
    await pages.auth.signInWithEmail(volunteerEmail, volunteerPassword);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTab();
    await expect(pages.dashboard.animalsSearchInput).toBeVisible();
    await expect(pages.dashboard.pendingAnimalsEmptyState).toHaveCount(0);
  });

  test('email sign-in rejects invalid credentials and bootstraps verified default admin', async ({
    pages,
    page
  }) => {
    const bootstrapPassword = 'PawGuardBootstrap!2026';

    // Ensure testtraveler23@gmail.com exists in Auth Emulator with emailVerified=true
    // WITHOUT pre-seeding Firestore so the app & Firestore rules execute the default admin bootstrap.
    await ensureEmulatorUser({
      email: 'testtraveler23@gmail.com',
      password: bootstrapPassword,
      displayName: 'Default Admin Traveler',
      emailVerified: true,
      seedFirestoreProfile: false
    });

    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();

    // 1. Invalid password shows user-friendly auth error banner
    await pages.auth.signInWithEmail('testtraveler23@gmail.com', 'TotallyWrongPass!999');
    await expect(pages.auth.errorBanner).toBeVisible({ timeout: 15_000 });

    // 2. Correct credentials bootstrap directly as an approved Admin with Admin tab & full catalog
    await pages.auth.signInWithEmail('testtraveler23@gmail.com', bootstrapPassword);
    await pages.dashboard.waitUntilAuthenticated();
    await expect(pages.dashboard.adminTab).toBeVisible({ timeout: 15_000 });
    await pages.dashboard.openAnimalsTab();
    await expect(pages.dashboard.animalsSearchInput).toBeVisible();
    await pages.dashboard.openAdminTab();
    await pages.admin.expectDirectoryVisible();
  });
});
