---
applyTo: "pwa/**"
---
# Web & iPhone PWA (React / TypeScript) Rules

- **Build & Tests:**
  - Unit / Integration (Vitest): `npm --prefix pwa run test` (`pwa/src/__tests__/`)
  - Production Build: `npm --prefix pwa run build`
  - E2E (Playwright): `node scripts/run-web-e2e.mjs` (`pwa/e2e/`)
- **iPhone PWA & Safari Specifics:** Emulate mobile WebKit (`devices['iPhone 14']`) for iPhone PWA scenarios and verify iOS Safari / standalone PWA behavior (`pwa/src/utils/ios.ts`), safe-area touch targets, and offline Firestore persistence (`pwa/src/firebase/repository.ts`).
- **Localization & Features:** Cover bilingual UI (`uk` / `en`), sterilization/status/map filters, RBAC (`admin` vs. `volunteer`), and CSV/PDF export flows.
- **Testability & Documentation:** Use deterministic `data-testid="<id>"` attributes on interactive controls and write all test suite descriptions (`describe`/`it`/`test`) and inline comments in English.