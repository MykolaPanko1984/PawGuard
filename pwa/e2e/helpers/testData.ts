import { TestInfo } from '@playwright/test';

/**
 * Generates collision-free pet names and suffixes so parallel Chromium (Pixel 7)
 * and WebKit (iPhone 14) workers never interfere in the shared Firestore Emulator.
 */
export function createUniqueTestSuffix(testInfo: TestInfo): string {
  const projectSlug = testInfo.project.name.replace(/[^a-zA-Z0-9]/g, '').slice(0, 6) || 'web';
  const rand = Math.random().toString(36).slice(2, 6);
  return `${projectSlug}-w${testInfo.workerIndex}-${Date.now().toString(36)}-${rand}`;
}
