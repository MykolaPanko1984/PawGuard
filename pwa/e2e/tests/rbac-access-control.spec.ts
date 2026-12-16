import { expect, test } from '../fixtures/base.fixture';
import {
  deleteEmulatorUserProfile,
  ensureEmulatorUser,
  ensureEmulatorUserProfile,
  seedEmulatorAnimal
} from '../helpers/emulatorSeed';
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

    // First-time signup displays the localized verification email modal -> assert & dismiss
    await pages.dashboard.dismissWelcomeVerificationModal(volunteerEmail);

    // Pending volunteers must NOT see the Admin tab
    await expect(pages.dashboard.adminTab).toHaveCount(0);

    // 3. Pure blind-drop isolation on Animals List & Map
    await pages.dashboard.openAnimalsTabAsPending();
    await expect(pages.dashboard.syncStatusPill).toHaveCount(0);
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
    await page.goto('/');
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
    await expect(pages.dashboard.syncStatusPill).toHaveCount(0);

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
    await page.goto('/');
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
    await pages.dashboard.expandListFilters();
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
    await page.goto('/');
    await pages.auth.expectVisible();

    // 7. Blocked volunteer signs in -> forced onto Blocked Account screen with reason & no catalog
    await pages.auth.signInWithEmail(volunteerEmail, volunteerPassword);
    await pages.blocked.expectVisible(blockReason);
    await expect(pages.dashboard.syncStatusPill).toHaveCount(0);
    await expect(pages.dashboard.animalsTab).toHaveCount(0);
    await pages.blocked.logout();
    await pages.auth.expectVisible();
    await page.goto('/');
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
    await page.goto('/');
    await pages.auth.expectVisible();

    // 9. Unblocked volunteer signs in and now has full approved catalog access
    await pages.auth.signInWithEmail(volunteerEmail, volunteerPassword);
    await pages.dashboard.waitUntilAuthenticated();
    await expect(pages.dashboard.syncStatusPill).toHaveCount(1);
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

  test('AUTH-02 & ADM-07: punkfranuk@gmail.com bootstraps as default admin and cannot block or demote testtraveler23@gmail.com', async ({
    pages,
    page
  }) => {
    const founderPassword = 'PawGuardAdmin!2026';
    const secondAdminPassword = 'PawGuardBootstrap!2026';

    const founder = await ensureEmulatorUser({
      email: 'punkfranuk@gmail.com',
      password: founderPassword,
      displayName: 'PawGuard Founder',
      emailVerified: true,
      seedFirestoreProfile: false
    });
    // Ensure fresh profile provisioning from scratch (AUTH-02 precondition)
    await deleteEmulatorUserProfile(founder.uid);

    const coAdmin = await ensureEmulatorUser({
      email: 'testtraveler23@gmail.com',
      password: secondAdminPassword,
      displayName: 'Default Admin Traveler',
      role: 'admin',
      status: 'approved',
      emailVerified: true
    });

    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail('punkfranuk@gmail.com', founderPassword);
    await pages.dashboard.waitUntilAuthenticated();

    // Immediately receives Admin tab & full catalog without manual approval
    await expect(pages.dashboard.adminTab).toBeVisible({ timeout: 15_000 });
    await pages.dashboard.openAnimalsTab();
    await expect(pages.dashboard.animalsSearchInput).toBeVisible();

    // ADM-07: Attempt to block or demote testtraveler23@gmail.com -> disabled/hidden in UI
    await pages.dashboard.openAdminTab();
    await pages.admin.expectDirectoryVisible();
    await pages.admin.searchUsers('testtraveler23@gmail.com');
    await expect(pages.admin.userCard(coAdmin.uid)).toBeVisible({ timeout: 15_000 });
    await expect(pages.admin.roleDropdown(coAdmin.uid)).toBeDisabled();
    await expect(pages.admin.blockButton(coAdmin.uid)).toHaveCount(0);
  });

  test('PND-02, PND-05 & ADM-04: pending user zero network leakage, live admin approval unlock, and direct pending-to-blocked transition', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo).toLowerCase();
    const password = 'PawGuardPendingSpec!2026';
    const pendingApproveEmail = `pnd-approve-${suffix}@pawguard.test`;
    const pendingDirectBlockEmail = `pnd-directblock-${suffix}@pawguard.test`;
    const adminEmail = `pnd-admin-${suffix}@pawguard.test`;
    const secretVolunteerEmail = `secret-owner-${suffix}@pawguard.test`;
    const secretPetName = `SecretCatalogPet-${suffix}`;

    const admin = await ensureEmulatorUser({
      email: adminEmail,
      password,
      displayName: 'QA Moderator Admin',
      role: 'admin',
      status: 'approved',
      emailVerified: true
    });
    const secretOwner = await ensureEmulatorUser({
      email: secretVolunteerEmail,
      password,
      displayName: 'Secret Approved Owner',
      role: 'volunteer',
      status: 'approved'
    });
    const pendingToApprove = await ensureEmulatorUser({
      email: pendingApproveEmail,
      password,
      displayName: 'Pending Unlock Volunteer',
      role: 'volunteer',
      status: 'pending'
    });
    const pendingToBlock = await ensureEmulatorUser({
      email: pendingDirectBlockEmail,
      password,
      displayName: 'Pending Spam Candidate',
      role: 'volunteer',
      status: 'pending'
    });

    await seedEmulatorAnimal({
      id: `secret_pet_${suffix}`,
      name: secretPetName,
      species: 'DOG',
      sterilizationStatus: 'sterilized',
      createdByUid: secretOwner.uid,
      createdByName: 'Secret Approved Owner',
      createdByEmail: secretVolunteerEmail
    });

    // Capture Firestore network payloads while signed in as a pending user (PND-02)
    const leakedPayloads: string[] = [];
    const onResponse = async (response: { url: () => string; text: () => Promise<string> }) => {
      const url = response.url();
      if (!url.includes('127.0.0.1:8085') && !url.includes('firestore.googleapis.com')) return;
      try {
        const body = await response.text();
        if (body.includes(secretPetName) || body.includes(secretVolunteerEmail)) {
          leakedPayloads.push(`${url}: ${body.slice(0, 200)}`);
        }
      } catch {
        // Streaming or aborted responses are ignored
      }
    };
    page.on('response', onResponse);

    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail(pendingApproveEmail, password);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTabAsPending();
    await page.reload();
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTabAsPending();

    expect(leakedPayloads, 'Pending user network responses must not leak other pets or emails').toEqual([]);
    page.off('response', onResponse);

    // PND-05: Admin approves the volunteer -> catalog unlocks in List & Map
    await ensureEmulatorUserProfile(pendingToApprove, {
      displayName: 'Pending Unlock Volunteer',
      role: 'volunteer',
      status: 'approved'
    });
    await expect(pages.dashboard.pendingAnimalsEmptyState).toHaveCount(0, { timeout: 15_000 });
    await expect(pages.dashboard.animalsSearchInput).toBeVisible({ timeout: 15_000 });
    await expect(pages.dashboard.syncStatusPill).toHaveCount(1);
    await pages.dashboard.searchAnimals(secretPetName);
    await expect(pages.dashboard.animalCardById(`secret_pet_${suffix}`)).toBeVisible({
      timeout: 15_000
    });
    await pages.dashboard.openMapTab();
    await expect(page.getByTestId(`map_pin_secret_pet_${suffix}`)).toBeVisible({ timeout: 15_000 });

    await pages.dashboard.logoutFromTopBar();
    await pages.auth.expectVisible();
    await page.goto('/');
    await pages.auth.expectVisible();

    // ADM-04: Admin blocks a pending volunteer directly without passing through approved
    await pages.auth.signInWithEmail(adminEmail, password);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAdminTab();
    await pages.admin.expectDirectoryVisible();
    await pages.admin.selectStatusFilter('pending');
    await pages.admin.searchUsers(pendingDirectBlockEmail);
    await expect(pages.admin.userCard(pendingToBlock.uid)).toBeVisible({ timeout: 15_000 });
    await pages.admin.blockUser(pendingToBlock.uid, 'Blocked directly from pending queue');
    await pages.admin.selectStatusFilter('blocked');
    await expect(pages.admin.userCard(pendingToBlock.uid)).toBeVisible({ timeout: 15_000 });
    expect(admin.uid).toBeTruthy();
  });

  test('BLK-02, BLK-03, OUT-01, OUT-02 & OUT-03: real-time block revocation, deep-link guard, top-right logout placement, cache cleanup, and back-nav guard', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo).toLowerCase();
    const password = 'PawGuardSession!2026';
    const liveBlockEmail = `live-block-${suffix}@pawguard.test`;
    const adminEmail = `logout-admin-${suffix}@pawguard.test`;
    const pendingEmail = `logout-pending-${suffix}@pawguard.test`;
    const liveReason = 'Emergency live revocation during shift';

    const liveVol = await ensureEmulatorUser({
      email: liveBlockEmail,
      password,
      displayName: 'Active Field Volunteer',
      role: 'volunteer',
      status: 'approved'
    });
    await ensureEmulatorUser({
      email: adminEmail,
      password,
      displayName: 'Session Cleanup Admin',
      role: 'admin',
      status: 'approved',
      emailVerified: true
    });
    await ensureEmulatorUser({
      email: pendingEmail,
      password,
      displayName: 'Fresh Pending User',
      role: 'volunteer',
      status: 'pending'
    });

    await seedEmulatorAnimal({
      id: `blk_pet_${suffix}`,
      name: `GuardPet-${suffix}`,
      createdByUid: liveVol.uid,
      createdByName: 'Active Field Volunteer',
      createdByEmail: liveBlockEmail
    });

    // 1. Approved volunteer actively browsing catalog
    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail(liveBlockEmail, password);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAnimalsTab();
    await expect(pages.dashboard.animalsSearchInput).toBeVisible();

    // OUT-01: Top-right Logout button is visibly anchored in top-right quadrant without overlap
    const logoutBox = await pages.dashboard.topBarLogoutButton.boundingBox();
    const viewport = page.viewportSize();
    expect(logoutBox).not.toBeNull();
    expect(viewport).not.toBeNull();
    if (logoutBox && viewport) {
      expect(logoutBox.x + logoutBox.width).toBeGreaterThan(viewport.width * 0.55);
      expect(logoutBox.y).toBeLessThan(100);
    }

    // BLK-02: Admin blocks active volunteer in backend -> real-time listener revokes session WITHOUT reload
    await ensureEmulatorUserProfile(liveVol, {
      displayName: 'Active Field Volunteer',
      role: 'volunteer',
      status: 'blocked',
      blockReason: liveReason
    });
    await pages.blocked.expectVisible(liveReason);
    await expect(pages.dashboard.animalsTab).toHaveCount(0);
    await expect(pages.dashboard.syncStatusPill).toHaveCount(0);

    // BLK-03: Direct URL / deep-link bypass attempts stay locked on Blocked Account screen
    await page.goto(`/?animal=blk_pet_${suffix}`);
    await pages.blocked.expectVisible(liveReason);
    await expect(pages.petDetail.root).toHaveCount(0);
    await expect(pages.dashboard.animalsSearchInput).toHaveCount(0);

    await page.goto('/admin');
    await pages.blocked.expectVisible(liveReason);
    await expect(pages.dashboard.adminTab).toHaveCount(0);

    await pages.blocked.logout();
    await pages.auth.expectVisible();
    await page.goto('/');
    await pages.auth.expectVisible();

    // OUT-02: Admin signs in, opens directory & catalog, logs out -> immediately sign in as pending user -> zero residual admin data
    await pages.auth.signInWithEmail(adminEmail, password);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openAdminTab();
    await pages.admin.expectDirectoryVisible();
    await pages.dashboard.openAnimalsTab();
    await expect(pages.dashboard.animalsSearchInput).toBeVisible();

    await pages.dashboard.logoutFromTopBar();
    await pages.auth.expectVisible();
    await page.goto('/');
    await pages.auth.expectVisible();

    // OUT-03: Browser Back navigation after logout cannot re-enter protected catalog
    await page.goBack().catch(() => {
      // Single-page history may have no prior entry; verify auth screen stays enforced
    });
    await pages.auth.expectVisible();
    await expect(pages.dashboard.animalsSearchInput).toHaveCount(0);
    await expect(pages.dashboard.adminTab).toHaveCount(0);

    // Sign in as pending user in the same browser context -> zero admin tab, zero catalog leak
    await pages.auth.signInWithEmail(pendingEmail, password);
    await pages.dashboard.waitUntilAuthenticated();
    await expect(pages.dashboard.adminTab).toHaveCount(0);
    await pages.dashboard.openAnimalsTabAsPending();
    await expect(pages.dashboard.syncStatusPill).toHaveCount(0);
    await expect(pages.dashboard.animalsSearchInput).toHaveCount(0);
    await expect(page.locator('[data-testid^="animal_card_"]')).toHaveCount(0);
  });

  test('pending user pet submission is visible on map for all confirmed users and admins', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo).toLowerCase();
    const password = 'PawGuardMapVis!2026';
    const pendingEmail = `pending-map-${suffix}@pawguard.test`;
    const confirmedVolEmail = `confirmed-vol-${suffix}@pawguard.test`;
    const confirmedViewerEmail = `confirmed-viewer-${suffix}@pawguard.test`;
    const adminEmail = `confirmed-admin-${suffix}@pawguard.test`;
    const pendingPetName = `PendingMapPet-${suffix}`;

    await ensureEmulatorUser({
      email: pendingEmail,
      password,
      displayName: 'Pending Map Submitter',
      role: 'volunteer',
      status: 'pending'
    });
    await ensureEmulatorUser({
      email: confirmedVolEmail,
      password,
      displayName: 'Confirmed Field Volunteer',
      role: 'volunteer',
      status: 'approved'
    });
    await ensureEmulatorUser({
      email: confirmedViewerEmail,
      password,
      displayName: 'Confirmed Viewer',
      role: 'viewer',
      status: 'approved'
    });
    await ensureEmulatorUser({
      email: adminEmail,
      password,
      displayName: 'Confirmed Coordinator Admin',
      role: 'admin',
      status: 'approved',
      emailVerified: true
    });

    // 1. Pending (not confirmed) user signs in and submits a pet from the Map tab
    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail(pendingEmail, password);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openCreateAnimalFromMap();
    await pages.petEditor.expectVisible();
    await pages.petEditor.fillForm({
      name: pendingPetName,
      species: 'CAT',
      status: 'ON_STREET',
      age: '1 year',
      locationLabel: 'Lviv Rynok Square'
    });
    await pages.petEditor.save();
    await expect(pages.petEditor.root).toBeHidden({ timeout: 15_000 });

    // Pending user signs out cleanly (waits for pending writes)
    await pages.dashboard.logoutFromTopBar();
    await pages.auth.expectVisible();

    const verifyVisibleOnMapForRole = async (email: string) => {
      await page.goto('/');
      await pages.auth.expectVisible();
      await pages.auth.selectEnglish();
      await pages.auth.signInWithEmail(email, password);
      await pages.dashboard.waitUntilAuthenticated();
      await pages.dashboard.openMapTab();

      // Search for the pending user's pet on the map so Leaflet fits directly to its pin
      await pages.dashboard.mapSearchInput.fill(pendingPetName);
      const pin = page.locator('[data-testid^="map_pin_"][data-unverified="true"]').first();
      await expect(pin).toBeVisible({ timeout: 15_000 });

      // Map results sheet lists the pending pet with the Unverified badge and opens the preview card
      await page.getByTestId('map_results_sheet_toggle').click();
      const resultRow = page.locator('[data-testid^="map_result_item_"]', { hasText: pendingPetName }).first();
      await expect(resultRow).toBeVisible({ timeout: 15_000 });
      await expect(resultRow.getByTestId('unverified_submission_badge')).toBeVisible();

      await resultRow.click();
      const previewCard = page.getByTestId('map_preview_card');
      await expect(previewCard).toBeVisible({ timeout: 10_000 });
      await expect(previewCard).toContainText(pendingPetName);
      await expect(previewCard.getByTestId('unverified_submission_badge')).toBeVisible();

      await pages.dashboard.logoutFromTopBar();
      await pages.auth.expectVisible();
    };

    // 2. Confirmed non-admin volunteer sees the pending user's pet on the map
    await verifyVisibleOnMapForRole(confirmedVolEmail);

    // 3. Confirmed viewer sees the pending user's pet on the map
    await verifyVisibleOnMapForRole(confirmedViewerEmail);

    // 4. Admin sees the pending user's pet on the map
    await verifyVisibleOnMapForRole(adminEmail);
  });
});
