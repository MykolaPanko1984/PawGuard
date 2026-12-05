---
applyTo: "app/**"
---
# Native Android (Kotlin / Jetpack Compose) Rules

- **Build & Unit Tests:** Run `.\gradlew.bat :app:testDebugUnitTest` (JDK 21 on Windows).
- **Robolectric & Compose UI:** Annotate Robolectric tests with `@Config(sdk = [36])`, use `createComposeRule()`, and reuse existing test doubles in `app/src/test/java/com/example/fakes/` (`FakePawGuardRepository`, `FakeAuthIdentityProvider`, `FakeConnectivitySource`).
- **Static State Cleanup:** When testing share intents or `FileProvider`, clear `FileProvider` `sCache` via `context.classLoader` to avoid cross-test pollution.
- **Testability & Documentation:** Expose deterministic `Modifier.testTag("<tag>")` on interactive Compose nodes, preserve `testTagsAsResourceId = true` for Maestro E2E flows (`.maestro/flows/`), and write all KDoc, test names, and inline comments in English.