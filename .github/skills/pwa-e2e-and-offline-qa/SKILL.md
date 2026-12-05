---
name: pwa-e2e-and-offline-qa
description: Patterns and templates for PawGuard Web and iPhone PWA automated tests (Vitest and Playwright), iOS Safari/standalone emulation, offline Firestore persistence error verification, uk/en localization, and CSV/PDF exports.
---

# PawGuard Web & iPhone PWA Testing Skill

Apply these rules whenever designing, implementing, or reviewing tests under `pwa/src/__tests__/` or `pwa/e2e/`.

## 1. iPhone PWA & Safari Emulation (Playwright)
- Emulate iPhone viewport and WebKit behavior using `devices['iPhone 14']` for mobile and standalone PWA scenarios (`pwa/src/utils/ios.ts`).
- Verify touch targets respect safe-area insets and do not overlap bottom navigation or iOS Safari toolbars.
- Test standalone PWA detection (`navigator.standalone` / `display-mode: standalone`) separately from standard mobile Safari browser mode.

## 2. Zero-Flake Deterministic Selectors & Assertions
- **Forbidden:** Never use `page.waitForTimeout(...)` or arbitrary `sleep` calls.
- **Required:** Locate interactive controls via `page.getByTestId('<id>')` or accessible roles (`getByRole`), and rely on auto-retrying web-first assertions (`await expect(locator).toBeVisible()`).

## 3. Offline Firestore Persistence & Error Surfacing
- Simulate offline mode via `await context.setOffline(true)` after initial data hydration.
- Trigger a mutation (`pwa/src/firebase/repository.ts`) and assert that a visible UI error/toast surfaces to the user rather than failing silently.
- Restore connectivity (`await context.setOffline(false)`) and verify state recovery.

## 4. Localization & Export Flows
- Verify dynamic switching between `uk` and `en` without full page reload errors.
- For CSV/PDF exports, await the `download` event (`const downloadPromise = page.waitForEvent('download')`) and assert a non-empty filename and valid extension (`.csv` or `.pdf`).