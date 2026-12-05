import { expect, test } from '../fixtures/base.fixture';
import { ensureEmulatorUser, seedEmulatorAnimal } from '../helpers/emulatorSeed';
import { createUniqueTestSuffix } from '../helpers/testData';

/**
 * Dedicated mobile & iPhone WebKit regression suite covering:
 * 1. Auth screen safe-area layout (no top clipping / horizontal overflow) & popup-first Google Sign-In
 *    trigger on iPhone 14 (WebKit) and Pixel 7 (Chromium).
 * 2. Map page -> Volunteers dropdown showing ALL approved admins and approved volunteers
 *    (including 0-pet accounts) with composite Name (email) labels, while excluding pending/blocked users.
 * 3. Admin Dashboard displaying the "+ Volunteer" role badge for all admins.
 * 4. Non-admin approved volunteer directory read access via Firestore security rules.
 */
test.use({ storageState: { cookies: [], origins: [] } });

test.describe('iPhone Auth & Volunteer Directory Regression Suite', () => {
  test('renders unclipped safe-area Auth screen, validates Ukrainian form errors, and triggers popup-first Google sign-in', async ({
    pages,
    page
  }) => {
    await page.goto('/');
    await pages.auth.expectVisible();

    // 1. Safe-area padding & zero clipping / horizontal overflow on mobile viewport (iPhone 14 / Pixel 7)
    const layoutMetrics = await page.evaluate(() => {
      const root = document.querySelector('[data-testid="auth_screen"]');
      const heading = document.querySelector('[data-testid="auth_screen"] h1');
      const googleBtn = document.querySelector('[data-testid="google_sign_in_button"]');
      const rootStyle = root ? window.getComputedStyle(root) : null;
      const headingRect = heading?.getBoundingClientRect();
      const btnRect = googleBtn?.getBoundingClientRect();
      return {
        paddingTop: rootStyle ? parseFloat(rootStyle.paddingTop) : 0,
        headingTop: headingRect ? headingRect.top : -1,
        headingBottom: headingRect ? headingRect.bottom : -1,
        googleBtnHeight: btnRect ? btnRect.height : 0,
        scrollWidth: document.documentElement.scrollWidth,
        innerWidth: window.innerWidth
      };
    });

    expect(layoutMetrics.paddingTop).toBeGreaterThanOrEqual(20);
    expect(layoutMetrics.headingTop).toBeGreaterThanOrEqual(0);
    expect(layoutMetrics.headingBottom).toBeGreaterThan(layoutMetrics.headingTop);
    expect(layoutMetrics.googleBtnHeight).toBeGreaterThanOrEqual(44);
    expect(layoutMetrics.scrollWidth).toBeLessThanOrEqual(layoutMetrics.innerWidth + 1);

    // 2. Ukrainian localization & inline Sign-Up validation feedback stays visible without breaking layout
    await pages.auth.languageUkButton.click();
    await pages.auth.signUpWithEmail(
      'Tetiana Test',
      'tetiana-short@pawguard.test',
      '123',
      '123'
    );
    await expect(pages.auth.errorBanner).toBeVisible();

    // 3. Tapping Google Sign-In MUST open an OAuth popup first (never force iOS redirect-only flow)
    const popupPromise = page.waitForEvent('popup', { timeout: 10_000 });
    await pages.auth.googleSignInButton.click();
    const popup = await popupPromise;
    expect(popup.url()).toMatch(/emulator\/auth\/handler|127\.0\.0\.1:9099|about:blank/);

    // Closing the popup must recover cleanly and re-enable the Google button without hanging
    await popup.close();
    await expect(pages.auth.googleSignInButton).toBeEnabled({ timeout: 15_000 });
    await expect(pages.auth.root).toBeVisible();
  });

  test('Map volunteers dropdown lists all approved admins & 0-pet volunteers for both admins and volunteers, and Admin shows + Volunteer badges', async ({
    pages,
    page
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const emailTag = `dir${suffix.toLowerCase()}`;
    const password = 'PawGuardDir!2026';

    const adminPrimaryEmail = `nick-primary-${emailTag}@pawguard.test`;
    const adminZeroEmail = `nick-second-${emailTag}@pawguard.test`;
    const volOlehEmail = `oleh-${emailTag}@pawguard.test`;
    const volTetianaEmail = `tetiana-${emailTag}@pawguard.test`;
    const volPendingEmail = `pending-${emailTag}@pawguard.test`;
    const volBlockedEmail = `blocked-${emailTag}@pawguard.test`;

    const adminPrimary = await ensureEmulatorUser({
      email: adminPrimaryEmail,
      password,
      displayName: 'Nick Primary',
      role: 'admin',
      status: 'approved',
      emailVerified: true
    });
    const adminZero = await ensureEmulatorUser({
      email: adminZeroEmail,
      password,
      displayName: 'Nick Second',
      role: 'admin',
      status: 'approved',
      emailVerified: true
    });
    const volOleh = await ensureEmulatorUser({
      email: volOlehEmail,
      password,
      displayName: 'Oleh Brylkovsky',
      role: 'volunteer',
      status: 'approved'
    });
    const volTetiana = await ensureEmulatorUser({
      email: volTetianaEmail,
      password,
      displayName: 'Tetiana Rescuer',
      role: 'volunteer',
      status: 'approved'
    });
    const volPending = await ensureEmulatorUser({
      email: volPendingEmail,
      password,
      displayName: 'Pending Candidate',
      role: 'volunteer',
      status: 'pending'
    });
    const volBlocked = await ensureEmulatorUser({
      email: volBlockedEmail,
      password,
      displayName: 'Blocked Account',
      role: 'volunteer',
      status: 'blocked',
      blockReason: 'Test block'
    });

    // Seed 1 pet owned by adminPrimary with blank legacy createdByEmail -> must inherit email from directory
    const petId = `dir_pet_${suffix}`;
    await seedEmulatorAnimal({
      id: petId,
      name: `DirCat-${suffix}`,
      species: 'CAT',
      latitude: 48.9226,
      longitude: 24.7111,
      locationLabel: 'Ivano-Frankivsk Lake',
      createdByUid: adminPrimary.uid,
      createdByName: 'Nick Primary',
      createdByEmail: ''
    });

    // === Phase A: Sign in as Admin -> verify Map volunteers dropdown + Admin "+ Volunteer" badge ===
    await page.goto('/');
    await pages.auth.expectVisible();
    await pages.auth.selectEnglish();
    await pages.auth.signInWithEmail(adminPrimaryEmail, password);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openMapTab();

    // Map filter window starts minimized by default & topbar EN/УКР language switcher is visible
    await expect(page.getByTestId('map_filters_panel')).toHaveCount(0);
    await expect(pages.dashboard.topBarLanguageEnButton).toBeVisible();
    await expect(pages.dashboard.topBarLanguageUkButton).toBeVisible();
    await pages.dashboard.topBarLanguageUkButton.click();
    await expect(pages.dashboard.topBarLanguageUkButton).toHaveAttribute('aria-pressed', 'true');
    await pages.dashboard.topBarLanguageEnButton.click();
    await expect(pages.dashboard.topBarLanguageEnButton).toHaveAttribute('aria-pressed', 'true');

    // Extend map filters and open Map volunteer dropdown
    await pages.dashboard.expandMapFilters();
    await page.getByTestId('volunteer_filter_button').click();
    await expect(page.getByTestId('volunteer_picker_popover')).toBeVisible();
    await page.getByTestId('volunteer_search_input').fill(emailTag);

    // All 4 approved users (both admins + both 0-pet volunteers) MUST appear with Name (email)
    await expect(page.getByTestId(`volunteer_option_${adminPrimary.uid}`)).toContainText(
      `Nick Primary (${adminPrimaryEmail})`,
      { timeout: 15_000 }
    );
    await expect(page.getByTestId(`volunteer_option_${adminZero.uid}`)).toContainText(
      `Nick Second (${adminZeroEmail})`
    );
    await expect(page.getByTestId(`volunteer_option_${volOleh.uid}`)).toContainText(
      `Oleh Brylkovsky (${volOlehEmail})`
    );
    await expect(page.getByTestId(`volunteer_option_${volTetiana.uid}`)).toContainText(
      `Tetiana Rescuer (${volTetianaEmail})`
    );

    // Pending and blocked users MUST NOT appear
    await expect(page.getByTestId(`volunteer_option_${volPending.uid}`)).toHaveCount(0);
    await expect(page.getByTestId(`volunteer_option_${volBlocked.uid}`)).toHaveCount(0);

    // Search specifically for 0-pet volunteer ("oleh") -> select -> verify empty filter banner & reset
    await page.getByTestId('volunteer_search_input').fill(`oleh-${emailTag}`);
    const olehOption = page.getByTestId(`volunteer_option_${volOleh.uid}`);
    await expect(olehOption).toBeVisible();
    await olehOption.click();
    await expect(page.getByTestId('map_empty_filter_banner')).toBeVisible();
    await page.getByTestId('map_reset_filters_button').click();
    await expect(page.getByTestId('map_empty_filter_banner')).toHaveCount(0);

    // Verify Admin Dashboard displays "+ Volunteer" badge on both admin accounts
    await pages.dashboard.openAdminTab();
    await pages.admin.expectDirectoryVisible();
    await pages.admin.searchUsers(emailTag);
    await expect(page.getByTestId(`admin_also_volunteer_badge_${adminPrimary.uid}`)).toBeVisible({
      timeout: 15_000
    });
    await expect(page.getByTestId(`admin_also_volunteer_badge_${adminZero.uid}`)).toBeVisible();

    // Sign out as Admin
    await pages.dashboard.logoutFromTopBar();
    await pages.auth.expectVisible();

    // === Phase B: Sign in as Approved Non-Admin Volunteer (0 pets) -> verify Map directory access ===
    await pages.auth.signInWithEmail(volOlehEmail, password);
    await pages.dashboard.waitUntilAuthenticated();
    await pages.dashboard.openMapTab();

    await pages.dashboard.expandMapFilters();
    await page.getByTestId('volunteer_filter_button').click();
    await expect(page.getByTestId('volunteer_picker_popover')).toBeVisible();
    await page.getByTestId('volunteer_search_input').fill(emailTag);

    await expect(page.getByTestId(`volunteer_option_${adminPrimary.uid}`)).toContainText(
      `Nick Primary (${adminPrimaryEmail})`,
      { timeout: 15_000 }
    );
    await expect(page.getByTestId(`volunteer_option_${adminZero.uid}`)).toContainText(
      `Nick Second (${adminZeroEmail})`
    );
    await expect(page.getByTestId(`volunteer_option_${volOleh.uid}`)).toContainText(
      `Oleh Brylkovsky (${volOlehEmail})`
    );
    await expect(page.getByTestId(`volunteer_option_${volTetiana.uid}`)).toContainText(
      `Tetiana Rescuer (${volTetianaEmail})`
    );
    await expect(page.getByTestId(`volunteer_option_${volPending.uid}`)).toHaveCount(0);
    await expect(page.getByTestId(`volunteer_option_${volBlocked.uid}`)).toHaveCount(0);
  });
});
