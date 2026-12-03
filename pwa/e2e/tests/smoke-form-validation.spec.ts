import { test, expect } from '../fixtures/base.fixture';

test.describe('PawGuard Smoke — Negative Form Validation @smoke', () => {
  test('blocks blank and whitespace-only pet names with inline editor_name_error and clears on valid input', async ({
    pages
  }) => {
    await pages.dashboard.goto('/');
    await pages.dashboard.waitUntilAuthenticated();

    await pages.dashboard.openCreateAnimalFromList();
    await pages.petEditor.expectVisible();

    // 1. Submit with empty name — custom inline validation renders (noValidate form)
    await pages.petEditor.nameInput.fill('');
    await pages.petEditor.save();

    await expect(pages.petEditor.nameError).toBeVisible();
    await expect(pages.petEditor.formError).toBeVisible();
    await expect(pages.petEditor.root).toBeVisible();
    await expect(pages.petEditor.nameInput).toHaveAttribute('aria-invalid', 'true');

    // 2. Typing clears inline error; submitting whitespace-only re-triggers validation
    await pages.petEditor.nameInput.fill('   ');
    await expect(pages.petEditor.nameError).toBeHidden();
    await pages.petEditor.save();

    await expect(pages.petEditor.nameError).toBeVisible();
    await expect(pages.petEditor.root).toBeVisible();

    // 3. Typing a valid name clears the inline error and canceling exits cleanly
    await pages.petEditor.nameInput.fill('Valid Rescue Name');
    await expect(pages.petEditor.nameError).toBeHidden();
    await expect(pages.petEditor.nameInput).toHaveAttribute('aria-invalid', 'false');

    await pages.petEditor.cancel();
  });
});
