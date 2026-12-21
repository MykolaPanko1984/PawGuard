declare global {
  namespace Cypress {
    interface Chainable {
      getByTestId(
        testId: string,
        options?: Partial<Loggable & Timeoutable & Withinable & Shadow>
      ): Chainable<JQuery<HTMLElement>>;
      signInWithEmail(email: string, password: string): Chainable<void>;
      signOutPawGuard(): Chainable<void>;
      ensureSignedOut(): Chainable<void>;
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

Cypress.Commands.add('ensureSignedOut', () => {
  // Firebase Auth persists sessions in IndexedDB (firebaseLocalStorageDb), which Cypress does not
  // clear between tests. Wait for either auth_screen or the authenticated topbar logout button,
  // and sign out if a previous test left an active session.
  cy.get('[data-testid="auth_screen"], [data-testid="topbar_logout_button"]', {
    timeout: 20_000
  })
    .should('be.visible')
    .then(($el) => {
      if ($el.filter('[data-testid="topbar_logout_button"]').length > 0) {
        cy.getByTestId('topbar_logout_button').click();
      }
    });
  cy.getByTestId('auth_screen', { timeout: 20_000 }).should('be.visible');
});

Cypress.Commands.add('signInWithEmail', (email: string, password: string) => {
  cy.ensureSignedOut();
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
