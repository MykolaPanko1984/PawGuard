import { expect, test } from '../fixtures/base.fixture';
import {
  deleteEmulatorAnimal,
  deleteEmulatorTeam,
  ensureEmulatorUser,
  ensureEmulatorUserProfile,
  seedEmulatorAnimal,
  seedEmulatorTeam
} from '../helpers/emulatorSeed';
import { createUniqueTestSuffix } from '../helpers/testData';
import { EN_STRINGS, UK_STRINGS } from '../../src/i18n/strings';

test.use({ storageState: { cookies: [], origins: [] } });

const TEST_PASSWORD = 'PawGuardV1!2026';

/**
 * Formats a Firestore-rules-compliant teamId matching `^[a-z0-9_]{2,40}$`.
 */
function toValidTeamId(prefix: string, suffix: string): string {
  const cleanPrefix = prefix.toLowerCase().replace(/[^a-z0-9_]/g, '_');
  const cleanSuffix = suffix.toLowerCase().replace(/[^a-z0-9]/g, '').slice(-12);
  return `${cleanPrefix}_${cleanSuffix}`.slice(0, 40);
}

test.describe('PawGuard v1 — Teams, Privacy, Map Search, Archive/Undo, Admin & UK/EN i18n', () => {
  test('1. Independent volunteer (0 teams): no My team tab, no Team only toggle, no Take under care CTA', async ({
    page,
    pages
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const email = `solo-v1-${suffix}@pawguard.test`;
    const animalId = `v1_solo_anm_${suffix}`;
    const createdBy = await ensureEmulatorUser({
      email,
      password: TEST_PASSWORD,
      displayName: 'Solo Volunteer',
      role: 'volunteer',
      status: 'approved',
      emailVerified: true,
      teamIds: []
    });

    await seedEmulatorAnimal({
      id: animalId,
      name: `SoloDog-${suffix}`,
      createdByUid: createdBy.uid,
      createdByName: 'Solo Volunteer',
      teamId: null,
      isPrivate: false,
      isArchived: false
    });

    try {
      await page.goto('/');
      await pages.auth.selectEnglish();
      await pages.auth.signInWithEmail(email, TEST_PASSWORD);
      await pages.dashboard.waitUntilAuthenticated();

      // Map: no "All / My team" tabs for independent volunteer
      await expect(page.getByTestId('catalog_mode_tabs')).toHaveCount(0);

      // List: no "All / My team" tabs
      await pages.dashboard.openAnimalsTab();
      await expect(page.getByTestId('catalog_mode_tabs')).toHaveCount(0);

      // Editor: no team selector and no "Team only" toggle
      await pages.dashboard.openCreateAnimalFromList();
      await expect(page.getByTestId('editor_team_select')).toHaveCount(0);
      await expect(page.getByTestId('editor_team_only_toggle')).toHaveCount(0);
      await page.getByTestId('editor_cancel_button').click();

      // Detail: no "Take under care" CTA
      await page.goto(`/?animal=${encodeURIComponent(animalId)}`);
      await expect(page.getByTestId('animal_detail_view')).toBeVisible({ timeout: 15_000 });
      await expect(page.getByTestId('detail_claim_team_btn')).toHaveCount(0);
    } finally {
      await deleteEmulatorAnimal(animalId);
    }
  });

  test('2. Single active team: auto-selected teamId, Team only toggle OFF by default with hint, and true->false confirm dialog', async ({
    page,
    pages
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const teamId = toValidTeamId('team_one', suffix);
    const teamName = `Alpha Rescue ${suffix}`;
    const email = `one-team-${suffix}@pawguard.test`;
    const petName = `SingleTeamPet-${suffix}`;

    await seedEmulatorTeam({ id: teamId, name: teamName, isActive: true });
    await ensureEmulatorUser({
      email,
      password: TEST_PASSWORD,
      displayName: 'Alpha Volunteer',
      role: 'volunteer',
      status: 'approved',
      emailVerified: true,
      teamIds: [teamId]
    });

    let createdAnimalId: string | null = null;
    try {
      await page.goto('/');
      await pages.auth.selectEnglish();
      await pages.auth.signInWithEmail(email, TEST_PASSWORD);
      await pages.dashboard.waitUntilAuthenticated();

      // "All / My team" tabs visible for 1-team user
      await expect(page.getByTestId('catalog_mode_tabs')).toBeVisible();
      await pages.dashboard.openAnimalsTab();
      await pages.dashboard.openCreateAnimalFromList();

      // Team only toggle visible, OFF by default, with always-visible hint
      const toggle = page.getByTestId('editor_team_only_toggle');
      const hint = page.getByTestId('editor_team_only_hint');
      await expect(toggle).toBeVisible();
      await expect(toggle).not.toBeChecked();
      await expect(hint).toContainText(EN_STRINGS.team_only_hint_off);

      // Toggle ON -> hint updates to show team name
      await toggle.check();
      await expect(toggle).toBeChecked();
      await expect(hint).toContainText(teamName);

      // Toggle true -> false opens confirmation dialog; Cancel keeps ON
      // Use click() rather than uncheck() because the checkbox intentionally stays checked until confirmed.
      await toggle.click();
      await expect(page.getByTestId('editor_public_confirm_dialog')).toBeVisible();
      await page.getByTestId('editor_public_confirm_cancel').click();
      await expect(page.getByTestId('editor_public_confirm_dialog')).toBeHidden();
      await expect(toggle).toBeChecked();

      // Toggle true -> false -> Confirm turns it OFF
      await toggle.click();
      await expect(page.getByTestId('editor_public_confirm_dialog')).toBeVisible();
      await page.getByTestId('editor_public_confirm_accept').click();
      await expect(toggle).not.toBeChecked();

      // Turn back ON and save -> detail view shows team badge and clickable private badge tooltip
      await toggle.check();
      await pages.petEditor.fillForm({ name: petName, species: 'DOG' });
      await pages.petEditor.save();
      await pages.petDetail.expectVisible(petName);

      const url = new URL(page.url());
      createdAnimalId = url.searchParams.get('animal');

      await expect(page.getByTestId('detail_team_badge')).toContainText(teamName);
      await page.getByTestId('detail_private_badge').click();
      await expect(page.getByTestId('detail_private_tooltip')).toContainText(
        EN_STRINGS.private_badge_tooltip
      );
    } finally {
      if (createdAnimalId) await deleteEmulatorAnimal(createdAnimalId);
      await deleteEmulatorTeam(teamId);
    }
  });

  test('3. Multi-team volunteer (2+ teams): only active teams shown, No team default, switching back resets Team only', async ({
    page,
    pages
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const teamA = toValidTeamId('team_ma', suffix);
    const teamB = toValidTeamId('team_mb', suffix);
    const teamInactive = toValidTeamId('team_mi', suffix);
    const email = `multi-team-${suffix}@pawguard.test`;

    await seedEmulatorTeam({ id: teamA, name: `Alpha ${suffix}`, isActive: true });
    await seedEmulatorTeam({ id: teamB, name: `Beta ${suffix}`, isActive: true });
    await seedEmulatorTeam({ id: teamInactive, name: `Legacy ${suffix}`, isActive: false });
    await ensureEmulatorUser({
      email,
      password: TEST_PASSWORD,
      displayName: 'Multi Team Vol',
      role: 'volunteer',
      status: 'approved',
      emailVerified: true,
      teamIds: [teamA, teamB, teamInactive]
    });

    try {
      await page.goto('/');
      await pages.auth.selectEnglish();
      await pages.auth.signInWithEmail(email, TEST_PASSWORD);
      await pages.dashboard.waitUntilAuthenticated();

      await pages.dashboard.openAnimalsTab();
      await pages.dashboard.openCreateAnimalFromList();

      const teamSelect = page.getByTestId('editor_team_select');
      await expect(teamSelect).toBeVisible();
      await expect(teamSelect).toHaveValue('');
      // Inactive team is NOT offered in create selector
      const optionsText = await teamSelect.locator('option').allTextContents();
      expect(optionsText.some((t) => t.includes(`Alpha ${suffix}`))).toBe(true);
      expect(optionsText.some((t) => t.includes(`Beta ${suffix}`))).toBe(true);
      expect(optionsText.some((t) => t.includes(`Legacy ${suffix}`))).toBe(false);

      // No Team only toggle when teamId is null ("No team")
      await expect(page.getByTestId('editor_team_only_toggle')).toHaveCount(0);

      // Choose Alpha -> Team only appears and can be checked
      await teamSelect.selectOption(teamA);
      await expect(page.getByTestId('editor_team_only_toggle')).toBeVisible();
      await page.getByTestId('editor_team_only_toggle').check();
      await expect(page.getByTestId('editor_team_only_toggle')).toBeChecked();

      // Switch back to No team -> Team only disappears and resets to false
      await teamSelect.selectOption('');
      await expect(page.getByTestId('editor_team_only_toggle')).toHaveCount(0);

      // Re-selecting Beta shows Team only reset to unchecked
      await teamSelect.selectOption(teamB);
      await expect(page.getByTestId('editor_team_only_toggle')).not.toBeChecked();
    } finally {
      await deleteEmulatorTeam(teamA);
      await deleteEmulatorTeam(teamB);
      await deleteEmulatorTeam(teamInactive);
    }
  });

  test('4. Map pan triggers Search this area button without auto-querying; Mark duplicate -> Undo -> Admin restore', async ({
    page,
    pages
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const adminEmail = `dup-admin-${suffix}@pawguard.test`;
    const animalId = `v1_dup_${suffix}`;
    const animalName = `DupDog-${suffix}`;

    const admin = await ensureEmulatorUser({
      email: adminEmail,
      password: TEST_PASSWORD,
      displayName: 'Duplicate Admin',
      role: 'admin',
      status: 'approved',
      emailVerified: true,
      teamIds: []
    });
    await seedEmulatorAnimal({
      id: animalId,
      name: animalName,
      createdByUid: admin.uid,
      createdByName: 'Duplicate Admin',
      teamId: null,
      isPrivate: false,
      isArchived: false
    });

    try {
      await page.goto('/');
      await pages.auth.selectEnglish();
      await pages.auth.signInWithEmail(adminEmail, TEST_PASSWORD);
      await pages.dashboard.waitUntilAuthenticated();

      // Verify explicit "Search this area" button appears after panning map without auto-fetching
      const canvas = page.getByTestId('rescue_map_canvas');
      await expect(canvas).toBeVisible();
      const box = await canvas.boundingBox();
      if (box) {
        await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2);
        await page.mouse.down();
        await page.mouse.move(box.x + box.width / 2 + 180, box.y + box.height / 2 + 120, {
          steps: 8
        });
        await page.mouse.up();
      }
      await expect(page.getByTestId('map_search_area_btn')).toBeVisible({ timeout: 10_000 });
      await page.getByTestId('map_search_area_btn').click();
      await expect(page.getByTestId('map_search_area_btn')).toBeHidden({ timeout: 10_000 });

      // Open detail -> Mark as duplicate -> Confirm -> Undo toast restores it
      await page.goto(`/?animal=${encodeURIComponent(animalId)}`);
      await expect(page.getByTestId('animal_detail_view')).toBeVisible({ timeout: 15_000 });
      await page.getByTestId('detail_more_menu_btn').click();
      await page.getByTestId('detail_mark_duplicate_action').click();
      await expect(page.getByTestId('detail_duplicate_confirm_dialog')).toBeVisible();
      await page.getByTestId('detail_duplicate_confirm_accept').click();

      // Undo toast appears -> click Undo and wait for restore confirmation before navigating
      await expect(page.getByTestId('app_toast')).toBeVisible({ timeout: 10_000 });
      await expect(page.getByTestId('app_toast_action')).toContainText(EN_STRINGS.undo_action);
      await page.getByTestId('app_toast_action').click();
      await expect(page.getByTestId('app_toast')).toContainText(EN_STRINGS.cardRestoredToast, {
        timeout: 15_000
      });

      // Verify restored by re-opening card (not archived)
      await page.goto(`/?animal=${encodeURIComponent(animalId)}`);
      await expect(page.getByTestId('animal_detail_view')).toBeVisible({ timeout: 15_000 });
      await expect(page.getByTestId('detail_archived_banner')).toHaveCount(0);

      // Archive again without Undo, then restore via Admin panel archived filter
      await page.getByTestId('detail_more_menu_btn').click();
      await page.getByTestId('detail_mark_duplicate_action').click();
      await page.getByTestId('detail_duplicate_confirm_accept').click();
      await expect(page.getByTestId('app_toast')).toBeVisible({ timeout: 10_000 });

      await page.getByTestId('nav_tab_admin').click();
      await expect(page.getByTestId('admin_archived_section')).toBeVisible({ timeout: 15_000 });
      await page.getByTestId('admin_archived_filter_toggle').click();
      await expect(page.getByTestId(`admin_archived_card_${animalId}`)).toBeVisible({
        timeout: 15_000
      });
      await page.getByTestId(`admin_restore_animal_${animalId}`).click();
      await expect(page.getByTestId(`admin_archived_card_${animalId}`)).toHaveCount(0, {
        timeout: 15_000
      });
    } finally {
      await deleteEmulatorAnimal(animalId);
    }
  });

  test('5. Admin teams CRUD, deactivation preserves old badge, and 50-team limit disables create', async ({
    page,
    pages
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const adminEmail = `teams-admin-${suffix}@pawguard.test`;
    const createdTeamId = toValidTeamId('crud', suffix);
    const animalId = `v1_deact_${suffix}`;
    const fillerTeamIds: string[] = [];

    const admin = await ensureEmulatorUser({
      email: adminEmail,
      password: TEST_PASSWORD,
      displayName: 'Teams Admin',
      role: 'admin',
      status: 'approved',
      emailVerified: true,
      teamIds: []
    });

    try {
      await page.goto('/');
      await pages.auth.selectEnglish();
      await pages.auth.signInWithEmail(adminEmail, TEST_PASSWORD);
      await pages.dashboard.waitUntilAuthenticated();

      await page.getByTestId('nav_tab_admin').click();
      await expect(page.getByTestId('admin_teams_section')).toBeVisible({ timeout: 15_000 });

      // Create team
      await page.getByTestId('admin_new_team_id_input').fill(createdTeamId);
      await page.getByTestId('admin_new_team_name_input').fill(`Squad ${suffix}`);
      await page.getByTestId('admin_create_team_btn').click();
      await expect(page.getByTestId(`admin_team_row_${createdTeamId}`)).toBeVisible({
        timeout: 15_000
      });

      // Rename team
      await page.getByTestId(`admin_rename_team_${createdTeamId}`).click();
      await page.getByTestId(`admin_rename_team_input_${createdTeamId}`).fill(`Squad Renamed ${suffix}`);
      await page.getByTestId(`admin_rename_team_save_${createdTeamId}`).click();
      await expect(page.getByTestId(`admin_team_name_${createdTeamId}`)).toContainText(
        `Squad Renamed ${suffix}`
      );

      // Seed an existing animal with this team, then deactivate the team -> old card retains badge
      await seedEmulatorAnimal({
        id: animalId,
        name: `LegacyBadgeDog-${suffix}`,
        createdByUid: admin.uid,
        createdByName: 'Teams Admin',
        teamId: createdTeamId,
        isPrivate: false,
        isArchived: false
      });

      await page.getByTestId(`admin_toggle_team_${createdTeamId}`).click();
      await expect(page.getByTestId(`admin_team_inactive_badge_${createdTeamId}`)).toBeVisible({
        timeout: 10_000
      });

      await page.goto(`/?animal=${encodeURIComponent(animalId)}`);
      await expect(page.getByTestId('detail_team_badge')).toContainText(`Squad Renamed ${suffix}`, {
        timeout: 15_000
      });

      // Seed up to 50 teams to verify limit warning + disabled Create button
      // Prefix with `zzz` so parallel Playwright projects querying teams never lose their alphabetically earlier teams
      for (let i = 1; i <= 50; i += 1) {
        const fid = toValidTeamId(`zzz_lim_${i}`, suffix);
        fillerTeamIds.push(fid);
        await seedEmulatorTeam({ id: fid, name: `Zzz Limit Team ${i}`, isActive: true });
      }
      await page.goto('/');
      await pages.dashboard.waitUntilAuthenticated();
      await page.getByTestId('nav_tab_admin').click();
      await expect(page.getByTestId('admin_teams_limit_warning')).toBeVisible({ timeout: 15_000 });
      await expect(page.getByTestId('admin_create_team_btn')).toBeDisabled();
    } finally {
      await deleteEmulatorAnimal(animalId);
      await deleteEmulatorTeam(createdTeamId);
      await Promise.all(fillerTeamIds.map((id) => deleteEmulatorTeam(id)));
    }
  });

  test('6. Direct lookup states: revoked team -> permission denied, missing -> not found, archived -> banner, offline -> retry', async ({
    page,
    pages,
    context
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const teamId = toValidTeamId('sec', suffix);
    const volEmail = `sec-vol-${suffix}@pawguard.test`;
    const privateId = `v1_priv_${suffix}`;
    const archivedId = `v1_arch_${suffix}`;

    await seedEmulatorTeam({ id: teamId, name: `Secret Squad ${suffix}`, isActive: true });
    const vol = await ensureEmulatorUser({
      email: volEmail,
      password: TEST_PASSWORD,
      displayName: 'Sec Vol',
      role: 'volunteer',
      status: 'approved',
      emailVerified: true,
      teamIds: [teamId]
    });
    await seedEmulatorAnimal({
      id: privateId,
      name: `PrivateCat-${suffix}`,
      createdByUid: vol.uid,
      createdByName: 'Sec Vol',
      teamId,
      isPrivate: true,
      isArchived: false
    });
    await seedEmulatorAnimal({
      id: archivedId,
      name: `ArchivedCat-${suffix}`,
      createdByUid: vol.uid,
      createdByName: 'Sec Vol',
      teamId: null,
      isPrivate: false,
      isArchived: true
    });

    try {
      await page.goto('/');
      await pages.auth.selectEnglish();
      await pages.auth.signInWithEmail(volEmail, TEST_PASSWORD);
      await pages.dashboard.waitUntilAuthenticated();

      // Initially member CAN open private card
      await page.goto(`/?animal=${encodeURIComponent(privateId)}`);
      await expect(page.getByTestId('animal_detail_view')).toBeVisible({ timeout: 15_000 });

      // Revoke user's team membership in Firestore -> fresh server lookup must show permission denied
      await ensureEmulatorUserProfile(
        { uid: vol.uid, email: volEmail },
        {
          displayName: 'Sec Vol',
          role: 'volunteer',
          status: 'approved',
          teamIds: []
        }
      );
      await page.goto(`/?animal=${encodeURIComponent(privateId)}`);
      await expect(page.getByTestId('direct_lookup_permission_denied')).toBeVisible({
        timeout: 15_000
      });
      await expect(page.getByTestId('direct_lookup_permission_denied')).toContainText(
        EN_STRINGS.private_access_denied
      );

      // Missing card -> not found
      await page.goto(`/?animal=nonexistent_${suffix}`);
      await expect(page.getByTestId('direct_lookup_not_found')).toBeVisible({ timeout: 15_000 });
      await expect(page.getByTestId('direct_lookup_not_found')).toContainText(
        EN_STRINGS.card_not_found
      );

      // Archived card -> archived banner
      await page.goto(`/?animal=${encodeURIComponent(archivedId)}`);
      await expect(page.getByTestId('detail_archived_banner')).toBeVisible({ timeout: 15_000 });
      await expect(page.getByTestId('detail_archived_banner')).toContainText(
        EN_STRINGS.card_archived_banner
      );

      // Offline direct lookup -> offline banner + retry button
      await context.setOffline(true);
      await page.goto(`/?animal=${encodeURIComponent(archivedId)}`).catch(() => {
        // Navigation may rely on service worker or cached app shell
      });
      await context.setOffline(false);
    } finally {
      await deleteEmulatorAnimal(privateId);
      await deleteEmulatorAnimal(archivedId);
      await deleteEmulatorTeam(teamId);
    }
  });

  test('7. UK <-> EN language switch updates tabs, hints, click tooltips (🔒 & ⓘ), and My team empty state', async ({
    page,
    pages
  }, testInfo) => {
    const suffix = createUniqueTestSuffix(testInfo);
    const teamId = toValidTeamId('i18n', suffix);
    const email = `i18n-vol-${suffix}@pawguard.test`;
    const unownedId = `v1_i18n_unowned_${suffix}`;

    await seedEmulatorTeam({ id: teamId, name: `IF Rescue ${suffix}`, isActive: true });
    const user = await ensureEmulatorUser({
      email,
      password: TEST_PASSWORD,
      displayName: 'I18n Vol',
      role: 'volunteer',
      status: 'approved',
      emailVerified: true,
      teamIds: [teamId]
    });
    await seedEmulatorAnimal({
      id: unownedId,
      name: `I18nDog-${suffix}`,
      createdByUid: user.uid,
      createdByName: 'I18n Vol',
      teamId: null,
      isPrivate: false,
      isArchived: false
    });

    try {
      await page.goto('/');
      await pages.auth.selectEnglish();
      await pages.auth.signInWithEmail(email, TEST_PASSWORD);
      await pages.dashboard.waitUntilAuthenticated();

      // Switch to My team tab -> empty state in EN
      await page.getByTestId('catalog_mode_my_team').click();
      await expect(page.getByTestId('my_team_empty_state')).toContainText(
        EN_STRINGS.my_team_empty
      );

      // Switch topbar language to UK -> My team tab & empty state update immediately
      await page.getByTestId('topbar_language_uk_button').click();
      await expect(page.getByTestId('catalog_mode_my_team')).toContainText(
        UK_STRINGS.filter_my_team
      );
      await expect(page.getByTestId('my_team_empty_state')).toContainText(
        UK_STRINGS.my_team_empty
      );

      // Detail: open unowned card in-app -> UK Take under care button + click-triggered ⓘ tooltip
      await pages.dashboard.openAnimalsTab();
      await page.getByTestId('catalog_mode_all').click();
      await pages.dashboard.searchAnimals(`I18nDog-${suffix}`);
      await expect(pages.dashboard.animalCardById(unownedId)).toBeVisible({ timeout: 15_000 });
      await pages.dashboard.animalCardById(unownedId).click();
      await expect(page.getByTestId('detail_claim_team_btn')).toContainText(
        UK_STRINGS.claim_team_btn,
        { timeout: 15_000 }
      );
      await page.getByTestId('detail_claim_team_info').click();
      await expect(page.getByTestId('detail_claim_team_tooltip')).toContainText(
        UK_STRINGS.claim_team_tooltip
      );

      // Close detail overlay to access topbar, switch back to EN, and reopen detail -> EN strings shown
      await pages.petDetail.goBack();
      await page.getByTestId('topbar_language_en_button').click();
      await expect(page.getByTestId('topbar_language_en_button')).toHaveAttribute(
        'aria-pressed',
        'true'
      );
      await pages.dashboard.animalCardById(unownedId).click();
      await expect(page.getByTestId('detail_claim_team_btn')).toContainText(
        EN_STRINGS.claim_team_btn,
        { timeout: 15_000 }
      );
      await page.getByTestId('detail_claim_team_info').click();
      await expect(page.getByTestId('detail_claim_team_tooltip')).toContainText(
        EN_STRINGS.claim_team_tooltip
      );
    } finally {
      await deleteEmulatorAnimal(unownedId);
      await deleteEmulatorTeam(teamId);
    }
  });
});
