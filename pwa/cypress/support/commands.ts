declare global {
  namespace Cypress {
    interface Chainable {
      getByTestId(
        testId: string,
        options?: Partial<Loggable & Timeoutable & Withinable & Shadow>
      ): Chainable<JQuery<HTMLElement>>;
      signInWithEmail(email: string, password: string): Chainable<void>;
      signOutPawGuard(): Chainable<void>;
      openAdminTab(): Chainable<void>;
    }
  }
}

Cypress.Commands.add(
  'getByTestId',
  (testId: string, options?: Partial<Cypress.Loggable & Cypress.Timeoutable & Cypress.Withinable & Cypress.Shadow>) => {
    return cy.get(`[data-testid="${testId}"]`, options);
  }
);

Cypress.Commands.add('signInWithEmail', (email: string, password: string) => {
  cy.getByTestId('auth_screen').should('be.visible');
  cy.getByTestId('auth_language_en_button').click();
  cy.getByTestId('auth_email_input').clear().type(email);
  cy.getByTestId('auth_password_input').clear().type(password, { log: false });
  cy.getByTestId('auth_email_submit_button').click();
  cy.getByTestId('nav_tab_animals', { timeout: 20_000 }).should('be.visible');
});

Cypress.Commands.add('signOutPawGuard', () => {
  cy.getByTestId('topbar_logout_button').click();
  cy.getByTestId('auth_screen', { timeout: 20_000 }).should('be.visible');
});

Cypress.Commands.add('openAdminTab', () => {
  cy.getByTestId('nav_tab_admin', { timeout: 20_000 }).should('be.visible').click();
  cy.getByTestId('admin_teams_section', { timeout: 20_000 }).should('be.visible');
});

export {};
