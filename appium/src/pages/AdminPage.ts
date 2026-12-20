import {
  byTestTag,
  byTestTagMatches,
  isSelectorDisplayed,
  isTestTagDisplayed,
  scrollVerticallyToSelector,
  scrollVerticallyToTestTag,
  typeIntoTestTag,
  waitForTestTag
} from '../support/selectors.js';

function escapeRegex(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

export class AdminPage {
  async waitForAdminDashboard(timeoutMs = 20000): Promise<void> {
    await waitForTestTag('admin_dashboard_screen', timeoutMs);
  }

  async scrollToTeamsSection(): Promise<void> {
    if (await isTestTagDisplayed('admin_teams_section')) {
      return;
    }
    try {
      await scrollVerticallyToTestTag('admin_teams_section', 'down', 6);
    } catch {
      await scrollVerticallyToTestTag('admin_teams_section', 'up', 8);
    }
  }

  async createTeam(name: string, teamId: string): Promise<void> {
    await this.scrollToTeamsSection();
    await scrollVerticallyToTestTag('admin_new_team_name_input', 'down', 4);
    await typeIntoTestTag('admin_new_team_name_input', name);
    await scrollVerticallyToTestTag('admin_new_team_id_input', 'down', 3);
    await typeIntoTestTag('admin_new_team_id_input', teamId);
    const createBtn = await scrollVerticallyToTestTag('admin_create_team_btn', 'down', 3);
    await createBtn.click();
    await scrollVerticallyToTestTag(`admin_team_row_${teamId}`, 'down', 6);
  }

  async getTeamDisplayName(teamId: string): Promise<string> {
    try {
      const el = await scrollVerticallyToTestTag(`admin_team_name_${teamId}`, 'down', 6);
      return (await el.getText()).trim();
    } catch {
      const el = await scrollVerticallyToTestTag(`admin_team_name_${teamId}`, 'up', 8);
      return (await el.getText()).trim();
    }
  }

  async renameTeam(teamId: string, newName: string): Promise<void> {
    let renameBtn: ChainablePromiseElement;
    try {
      renameBtn = await scrollVerticallyToTestTag(`admin_rename_team_${teamId}`, 'down', 6);
    } catch {
      renameBtn = await scrollVerticallyToTestTag(`admin_rename_team_${teamId}`, 'up', 8);
    }
    await renameBtn.click();

    await waitForTestTag('admin_rename_team_dialog', 10000);
    await typeIntoTestTag('admin_rename_team_input', newName);
    const saveBtn = await waitForTestTag('admin_rename_team_save_btn', 10000);
    await saveBtn.click();

    await browser.waitUntil(
      async () => !(await isTestTagDisplayed('admin_rename_team_dialog')),
      {
        timeout: 10000,
        timeoutMsg: 'Rename team dialog did not dismiss after saving'
      }
    );

    await browser.waitUntil(
      async () => (await this.getTeamDisplayName(teamId)) === newName,
      {
        timeout: 15000,
        timeoutMsg: `Expected team "${teamId}" display name to update to "${newName}"`
      }
    );
  }

  async toggleTeamActive(teamId: string): Promise<void> {
    let toggleBtn: ChainablePromiseElement;
    try {
      toggleBtn = await scrollVerticallyToTestTag(`admin_toggle_team_${teamId}`, 'down', 6);
    } catch {
      toggleBtn = await scrollVerticallyToTestTag(`admin_toggle_team_${teamId}`, 'up', 8);
    }
    await toggleBtn.click();
  }

  async waitForTeamInactiveState(teamId: string, expectInactive: boolean): Promise<void> {
    await browser.waitUntil(
      async () => (await isTestTagDisplayed(`admin_team_inactive_badge_${teamId}`)) === expectInactive,
      {
        timeout: 15000,
        timeoutMsg: `Expected inactive badge for team "${teamId}" to be ${expectInactive ? 'visible' : 'hidden'}`
      }
    );
  }

  async searchUserDirectory(email: string): Promise<void> {
    let searchInput: ChainablePromiseElement;
    try {
      searchInput = await scrollVerticallyToTestTag('admin_user_search_input', 'down', 8);
    } catch {
      searchInput = await scrollVerticallyToTestTag('admin_user_search_input', 'up', 8);
    }
    await searchInput.click();
    await typeIntoTestTag('admin_user_search_input', email);
  }

  async openEditTeamsForFilteredUser(): Promise<void> {
    const editBtn = await scrollVerticallyToSelector(
      byTestTagMatches('^admin_edit_teams_btn_.+$'),
      'down',
      5
    );
    await editBtn.click();
    await waitForTestTag('admin_edit_teams_modal', 10000);
  }

  async toggleTeamCheckboxInModal(teamId: string): Promise<void> {
    const row = await waitForTestTag(`admin_team_checkbox_${teamId}`, 10000);
    await row.click();
  }

  async isTeamCheckboxVisibleInModal(teamId: string): Promise<boolean> {
    return isTestTagDisplayed(`admin_team_checkbox_${teamId}`);
  }

  async saveUserTeamsModal(): Promise<void> {
    const saveBtn = await waitForTestTag('admin_save_user_teams_btn', 10000);
    await saveBtn.click();
    await browser.waitUntil(
      async () => !(await isTestTagDisplayed('admin_edit_teams_modal')),
      {
        timeout: 10000,
        timeoutMsg: 'Edit user teams modal did not dismiss after saving'
      }
    );
  }

  async dismissUserTeamsModal(): Promise<void> {
    if (await isTestTagDisplayed('admin_edit_teams_modal')) {
      await driver.back();
      await browser.waitUntil(
        async () => !(await isTestTagDisplayed('admin_edit_teams_modal')),
        {
          timeout: 8000,
          timeoutMsg: 'Edit user teams modal did not dismiss on back press'
        }
      );
    }
  }

  async waitForFilteredUserTeamBadge(teamId: string, expectedLabel: string): Promise<void> {
    const selector = byTestTagMatches(`^admin_user_team_badge_.+_${escapeRegex(teamId)}$`);
    await browser.waitUntil(
      async () => {
        if (!(await isSelectorDisplayed(selector))) {
          return false;
        }
        const badgeContainer = $(selector);
        const labelEl = badgeContainer.$('android.widget.TextView');
        const text = (await labelEl.isExisting())
          ? (await labelEl.getText()).trim()
          : (await badgeContainer.getText()).trim();
        return text === expectedLabel;
      },
      {
        timeout: 15000,
        timeoutMsg: `Expected filtered user row to show badge for team "${teamId}" with label "${expectedLabel}"`
      }
    );
  }

  async waitForFilteredUserTeamBadgeAbsent(teamId: string): Promise<void> {
    const selector = byTestTagMatches(`^admin_user_team_badge_.+_${escapeRegex(teamId)}$`);
    await browser.waitUntil(
      async () => !(await isSelectorDisplayed(selector)),
      {
        timeout: 15000,
        timeoutMsg: `Expected filtered user row NOT to show badge for team "${teamId}"`
      }
    );
  }

  async assertTeamCheckboxTextInModal(teamId: string, expectedSubstring: string): Promise<void> {
    const row = await waitForTestTag(`admin_team_checkbox_${teamId}`, 10000);
    const labelEl = row.$('android.widget.TextView');
    const text = (await labelEl.isExisting())
      ? (await labelEl.getText()).trim()
      : (await row.getText()).trim();
    if (!text.includes(expectedSubstring)) {
      throw new Error(
        `Expected checkbox row for team "${teamId}" to contain "${expectedSubstring}", got "${text}"`
      );
    }
    void byTestTag;
  }
}

export const adminPage = new AdminPage();
