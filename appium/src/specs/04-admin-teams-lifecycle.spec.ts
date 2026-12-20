import { expect } from '@wdio/globals';
import { adminPage } from '../pages/AdminPage.js';
import { authPage } from '../pages/AuthPage.js';
import { navigationShell } from '../pages/NavigationShell.js';
import { ADMIN_ACCOUNT, TEST_ACCOUNT, isTestTagDisplayed, waitForTestTag } from '../support/selectors.js';

describe('04 - Admin Teams Lifecycle & Sign-Out Re-Login E2E', () => {
  const runSuffix = String(Date.now()).slice(-6);
  const teamAId = `e2e_alpha_${runSuffix}`;
  const teamAInitialName = `Alpha Rescue ${runSuffix}`;
  const teamARenamedBeforeAssign = `Alpha Squad ${runSuffix}`;
  const teamARenamedWhileAssigned = `Alpha Prime ${runSuffix}`;

  const teamBId = `e2e_beta_${runSuffix}`;
  const teamBName = `Beta Patrol ${runSuffix}`;

  it('signs in as Admin, signs out, and re-logs in immediately without an eternal loading spinner', async () => {
    await authPage.signInFreshWithEmulatorAccount(ADMIN_ACCOUNT.email, ADMIN_ACCOUNT.password);
    await navigationShell.waitForShell();
    await waitForTestTag('nav_tab_admin', 20000);

    // Sign out back to auth_screen
    await navigationShell.signOut();

    // First login right after exit with the exact same Admin account must NOT hang on account_loading_state
    await authPage.signInFreshWithEmulatorAccount(ADMIN_ACCOUNT.email, ADMIN_ACCOUNT.password);
    await navigationShell.waitForShell();
    await waitForTestTag('nav_tab_admin', 20000);
    expect(await isTestTagDisplayed('account_loading_state')).toBe(false);
  });

  it('creates teams, edits team name, assigns to user, renames while assigned, multi-assigns, unassigns, and soft-deletes (deactivates)', async () => {
    await navigationShell.openTab('admin');
    await adminPage.waitForAdminDashboard();

    // 1. Create Team A and Team B
    await adminPage.createTeam(teamAInitialName, teamAId);
    expect(await adminPage.getTeamDisplayName(teamAId)).toBe(teamAInitialName);

    await adminPage.createTeam(teamBName, teamBId);
    expect(await adminPage.getTeamDisplayName(teamBId)).toBe(teamBName);

    // 2. Edit (rename) Team A
    await adminPage.renameTeam(teamAId, teamARenamedBeforeAssign);
    expect(await adminPage.getTeamDisplayName(teamAId)).toBe(teamARenamedBeforeAssign);

    // 3. Assign Team A to volunteer account
    await adminPage.searchUserDirectory(TEST_ACCOUNT.email);
    await adminPage.openEditTeamsForFilteredUser();
    await adminPage.toggleTeamCheckboxInModal(teamAId);
    await adminPage.saveUserTeamsModal();
    await adminPage.waitForFilteredUserTeamBadge(teamAId, teamARenamedBeforeAssign);

    // 4. Edit (rename) Team A WHILE already assigned to user -> assignment remains valid with updated label
    await adminPage.renameTeam(teamAId, teamARenamedWhileAssigned);
    expect(await adminPage.getTeamDisplayName(teamAId)).toBe(teamARenamedWhileAssigned);
    await adminPage.searchUserDirectory(TEST_ACCOUNT.email);
    await adminPage.waitForFilteredUserTeamBadge(teamAId, teamARenamedWhileAssigned);

    // 5. Multi-assign: add Team B alongside already-assigned Team A -> both badges visible
    await adminPage.openEditTeamsForFilteredUser();
    await adminPage.assertTeamCheckboxTextInModal(teamAId, teamARenamedWhileAssigned);
    await adminPage.toggleTeamCheckboxInModal(teamBId);
    await adminPage.saveUserTeamsModal();
    await adminPage.waitForFilteredUserTeamBadge(teamAId, teamARenamedWhileAssigned);
    await adminPage.waitForFilteredUserTeamBadge(teamBId, teamBName);

    // 6. Unassign Team A -> Team B remains valid; then unassign Team B -> no team badges remain
    await adminPage.openEditTeamsForFilteredUser();
    await adminPage.toggleTeamCheckboxInModal(teamAId);
    await adminPage.saveUserTeamsModal();
    await adminPage.waitForFilteredUserTeamBadgeAbsent(teamAId);
    await adminPage.waitForFilteredUserTeamBadge(teamBId, teamBName);

    await adminPage.openEditTeamsForFilteredUser();
    await adminPage.toggleTeamCheckboxInModal(teamBId);
    await adminPage.saveUserTeamsModal();
    await adminPage.waitForFilteredUserTeamBadgeAbsent(teamBId);

    // 7. Soft-delete (deactivate) Team B per PawGuard v1 rules (no hard delete) and verify Inactive badge + reactivate
    await adminPage.toggleTeamActive(teamBId);
    await adminPage.waitForTeamInactiveState(teamBId, true);

    await adminPage.toggleTeamActive(teamBId);
    await adminPage.waitForTeamInactiveState(teamBId, false);
  });
});
