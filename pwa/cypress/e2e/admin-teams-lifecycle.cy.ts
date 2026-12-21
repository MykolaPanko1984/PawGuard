/**
 * PawGuard Admin Teams Lifecycle & Re-Login E2E suite (Cypress).
 *
 * Covers:
 * - Sign-out -> immediate first re-login with the same account (no stuck loading spinner)
 * - Create team (Team A & Team B)
 * - Edit (rename) team
 * - Assign team to user
 * - Edit (rename) a team that is already assigned to a user & verify assignment stays valid
 * - Multi-assign (assign multiple teams simultaneously to one user)
 * - Unassign team (partial & complete)
 * - Soft-delete (deactivate) team per PawGuard v1 rules + verify Inactive badge + reactivate
 */

const TEST_PASSWORD = 'PawGuardCy!2026';

function toValidTeamId(prefix: string, suffix: string): string {
  const cleanPrefix = prefix.toLowerCase().replace(/[^a-z0-9_]/g, '_');
  const cleanSuffix = suffix.toLowerCase().replace(/[^a-z0-9]/g, '').slice(-8);
  return `${cleanPrefix}_${cleanSuffix}`.slice(0, 40);
}

describe('Admin Teams Lifecycle & Sign-Out Re-Login (Cypress E2E)', () => {
  const suffix = String(Date.now()).slice(-7);
  const adminEmail = `cy-admin-${suffix}@pawguard.test`;
  const volunteerEmail = `cy-vol-${suffix}@pawguard.test`;
  const teamAId = toValidTeamId('cy_alpha', suffix);
  const teamBId = toValidTeamId('cy_beta', suffix);

  const teamAInitialName = `Alpha Rescue ${suffix}`;
  const teamARenamedBeforeAssign = `Alpha Squad ${suffix}`;
  const teamARenamedWhileAssigned = `Alpha Prime ${suffix}`;
  const teamBName = `Beta Patrol ${suffix}`;

  let volunteerUid = '';

  before(() => {
    cy.task('seedEmulatorUser', {
      email: adminEmail,
      password: TEST_PASSWORD,
      displayName: 'Cypress Admin',
      role: 'admin',
      status: 'approved',
      teamIds: [],
      emailVerified: true
    });

    cy.task<{ uid: string; email: string }>('seedEmulatorUser', {
      email: volunteerEmail,
      password: TEST_PASSWORD,
      displayName: 'Cypress Volunteer',
      role: 'volunteer',
      status: 'approved',
      teamIds: [],
      emailVerified: true
    }).then((user) => {
      volunteerUid = user.uid;
    });
  });

  after(() => {
    cy.task('deleteEmulatorTeam', teamAId);
    cy.task('deleteEmulatorTeam', teamBId);
  });

  it('signs out and immediately re-logs in as the same user without an eternal spinner', () => {
    cy.visit('/');
    cy.signInWithEmail(adminEmail, TEST_PASSWORD);
    cy.getByTestId('nav_tab_admin').should('be.visible');

    // Exit (sign out)
    cy.signOutPawGuard();

    // First login immediately after exit with the exact same account must render shell cleanly
    cy.signInWithEmail(adminEmail, TEST_PASSWORD);
    cy.getByTestId('nav_tab_admin').should('be.visible');
    cy.getByTestId('account_loading_state').should('not.exist');

    // Leave session signed out cleanly before the next test
    cy.signOutPawGuard();
  });

  it('covers create, edit, assign, edit-while-assigned, multi-assign, unassign, and soft-delete (deactivate)', () => {
    cy.visit('/');
    cy.signInWithEmail(adminEmail, TEST_PASSWORD);
    cy.openAdminTab();

    // 1. Create Team A and Team B
    cy.getByTestId('admin_new_team_id_input').should('not.be.disabled').clear().type(teamAId);
    cy.getByTestId('admin_new_team_name_input').should('not.be.disabled').clear().type(teamAInitialName);
    cy.getByTestId('admin_create_team_btn').should('not.be.disabled').click();
    cy.getByTestId(`admin_team_row_${teamAId}`).should('be.visible');
    cy.getByTestId(`admin_team_name_${teamAId}`).should('contain.text', teamAInitialName);

    cy.getByTestId('admin_new_team_id_input').should('not.be.disabled').clear().type(teamBId);
    cy.getByTestId('admin_new_team_name_input').should('not.be.disabled').clear().type(teamBName);
    cy.getByTestId('admin_create_team_btn').should('not.be.disabled').click();
    cy.getByTestId(`admin_team_row_${teamBId}`).should('be.visible');
    cy.getByTestId(`admin_team_name_${teamBId}`).should('contain.text', teamBName);

    // 2. Edit (rename) Team A before assignment
    cy.getByTestId(`admin_rename_team_${teamAId}`).should('not.be.disabled').click();
    cy.getByTestId(`admin_rename_team_input_${teamAId}`).clear().type(teamARenamedBeforeAssign);
    cy.getByTestId(`admin_rename_team_save_${teamAId}`).should('not.be.disabled').click();
    cy.getByTestId(`admin_team_name_${teamAId}`).should('contain.text', teamARenamedBeforeAssign);

    // 3. Assign Team A to the volunteer
    cy.getByTestId('admin_user_search_input').clear().type(volunteerEmail);
    cy.getByTestId(`admin_edit_teams_${volunteerUid}`).should('be.visible').click();
    cy.getByTestId('admin_edit_teams_modal').should('be.visible');
    cy.getByTestId(`admin_user_team_checkbox_${teamAId}`).should('not.be.checked').check();
    cy.getByTestId('admin_save_user_teams_btn').click();
    cy.getByTestId('admin_edit_teams_modal').should('not.exist');

    cy.getByTestId(`admin_user_teams_${volunteerUid}`).should(
      'contain.text',
      teamARenamedBeforeAssign
    );
    cy.task<string[]>('getEmulatorUserTeamIds', volunteerUid).should('deep.equal', [teamAId]);

    // 4. Edit (rename) Team A WHILE it is already assigned to the volunteer -> assignment stays valid
    cy.getByTestId(`admin_rename_team_${teamAId}`).should('not.be.disabled').click();
    cy.getByTestId(`admin_rename_team_input_${teamAId}`).clear().type(teamARenamedWhileAssigned);
    cy.getByTestId(`admin_rename_team_save_${teamAId}`).should('not.be.disabled').click();
    cy.getByTestId(`admin_team_name_${teamAId}`).should('contain.text', teamARenamedWhileAssigned);

    // Verify user badge immediately reflects the new team name and assignment persists in Firestore
    cy.getByTestId(`admin_user_teams_${volunteerUid}`).should(
      'contain.text',
      teamARenamedWhileAssigned
    );
    cy.getByTestId(`admin_user_teams_${volunteerUid}`).should(
      'not.contain.text',
      teamARenamedBeforeAssign
    );
    cy.task<string[]>('getEmulatorUserTeamIds', volunteerUid).should('deep.equal', [teamAId]);

    // 5. Multi-assign: keep Team A checked (confirming renamed assignment is still valid) and also assign Team B
    cy.getByTestId(`admin_edit_teams_${volunteerUid}`).click();
    cy.getByTestId('admin_edit_teams_modal').should('be.visible');
    cy.getByTestId(`admin_user_team_checkbox_${teamAId}`).should('be.checked');
    cy.getByTestId(`admin_user_team_checkbox_${teamBId}`).should('not.be.checked').check();
    cy.getByTestId('admin_save_user_teams_btn').click();
    cy.getByTestId('admin_edit_teams_modal').should('not.exist');

    cy.getByTestId(`admin_user_teams_${volunteerUid}`)
      .should('contain.text', teamARenamedWhileAssigned)
      .and('contain.text', teamBName);
    cy.task<string[]>('getEmulatorUserTeamIds', volunteerUid).then((ids) => {
      expect([...ids].sort()).to.deep.equal([teamAId, teamBId].sort());
    });

    // 6. Unassign Team A -> Team B remains assigned; then unassign Team B -> no teams remain
    cy.getByTestId(`admin_edit_teams_${volunteerUid}`).click();
    cy.getByTestId(`admin_user_team_checkbox_${teamAId}`).should('be.checked').uncheck();
    cy.getByTestId('admin_save_user_teams_btn').click();
    cy.getByTestId('admin_edit_teams_modal').should('not.exist');

    cy.getByTestId(`admin_user_teams_${volunteerUid}`)
      .should('not.contain.text', teamARenamedWhileAssigned)
      .and('contain.text', teamBName);
    cy.task<string[]>('getEmulatorUserTeamIds', volunteerUid).should('deep.equal', [teamBId]);

    cy.getByTestId(`admin_edit_teams_${volunteerUid}`).click();
    cy.getByTestId(`admin_user_team_checkbox_${teamBId}`).should('be.checked').uncheck();
    cy.getByTestId('admin_save_user_teams_btn').click();
    cy.getByTestId('admin_edit_teams_modal').should('not.exist');

    cy.getByTestId(`admin_user_teams_${volunteerUid}`)
      .should('not.contain.text', teamBName)
      .and('contain.text', 'No team');
    cy.task<string[]>('getEmulatorUserTeamIds', volunteerUid).should('deep.equal', []);

    // 7. Soft-delete (deactivate) Team B per PawGuard v1 rules (hard delete is forbidden in firestore.rules)
    cy.getByTestId(`admin_toggle_team_${teamBId}`).should('not.be.disabled').click();
    cy.getByTestId(`admin_team_inactive_badge_${teamBId}`).should('be.visible');

    // Deactivated team is no longer offered for new assignments
    cy.getByTestId(`admin_edit_teams_${volunteerUid}`).click();
    cy.getByTestId('admin_edit_teams_modal').should('be.visible');
    cy.getByTestId(`admin_user_team_checkbox_${teamBId}`).should('not.exist');
    cy.getByTestId(`admin_user_team_checkbox_${teamAId}`).should('exist');
    cy.getByTestId('admin_edit_teams_modal').contains('button', 'Cancel').click();

    // Reactivate Team B -> Inactive badge disappears and team is selectable again
    cy.getByTestId(`admin_toggle_team_${teamBId}`).should('not.be.disabled').click();
    cy.getByTestId(`admin_team_inactive_badge_${teamBId}`).should('not.exist');
  });
});
