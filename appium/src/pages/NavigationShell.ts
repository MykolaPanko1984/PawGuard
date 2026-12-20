import { isTestTagDisplayed, waitForTestTag } from '../support/selectors.js';

export type PawGuardNavTab = 'map' | 'animals' | 'admin' | 'alerts';

export class NavigationShell {
  async waitForShell(timeoutMs = 30000): Promise<void> {
    await waitForTestTag('topbar_app_title', timeoutMs);
    await waitForTestTag('nav_tab_animals', timeoutMs);
  }

  async openTab(tab: PawGuardNavTab): Promise<void> {
    const tabButton = await waitForTestTag(`nav_tab_${tab}`, 15000);
    await tabButton.click();
  }

  async waitForMapTab(): Promise<void> {
    await waitForTestTag('rescue_map_canvas', 20000);
  }

  async waitForAnimalsTab(): Promise<void> {
    await waitForTestTag('animals_search_input', 20000);
  }

  async waitForAdminTab(): Promise<void> {
    await waitForTestTag('admin_dashboard_screen', 20000);
  }

  async waitForAlertsTab(): Promise<void> {
    await waitForTestTag('alerts_profile_view', 20000);
  }

  async signOut(): Promise<void> {
    const logoutBtn = await waitForTestTag('topbar_logout_button', 15000);
    await logoutBtn.click();
    await waitForTestTag('auth_screen', 20000);
  }

  async getSignedInProfileEmail(): Promise<string> {
    const el = await waitForTestTag('profile_user_email', 15000);
    return (await el.getText()).trim();
  }

  async isLoggedIn(): Promise<boolean> {
    return isTestTagDisplayed('nav_tab_animals');
  }
}

export const navigationShell = new NavigationShell();
