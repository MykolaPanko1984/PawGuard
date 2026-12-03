import { test as base, expect } from '@playwright/test';
import { PageManager } from '../pages/PageManager';

interface PawGuardFixtures {
  pages: PageManager;
}

export const test = base.extend<PawGuardFixtures>({
  pages: async ({ page }, use) => {
    await use(new PageManager(page));
  }
});

export { expect };
