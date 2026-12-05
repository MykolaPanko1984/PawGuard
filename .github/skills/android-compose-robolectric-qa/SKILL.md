---
name: android-compose-robolectric-qa
description: Boilerplate and best practices for PawGuard Native Android JVM unit/UI tests (Kotlin JUnit4, Robolectric SDK 36, Jetpack Compose createComposeRule), existing fakes reuse, FileProvider static cache cleanup, and Maestro E2E YAML flows.
---

# PawGuard Native Android Testing Skill

Apply these rules whenever designing, implementing, or reviewing Android code and tests under `app/src/test/` or `.maestro/flows/`.

## 1. Robolectric + Compose UI Test Boilerplate
- Annotate Robolectric UI tests with `@RunWith(RobolectricTestRunner::class)` and `@Config(sdk = [36])`.
- Use `@get:Rule val composeTestRule = createComposeRule()` and query nodes via `onNodeWithTag("<tag>", useUnmergedTree = true)` or semantic roles.

## 2. Reuse Existing Test Doubles (Do Not Duplicate Fakes)
- Always reuse the test doubles in `app/src/test/java/com/example/fakes/`:
  - `FakePawGuardRepository` (configure success, empty lists, or simulated write/sync exceptions)
  - `FakeAuthIdentityProvider` (switch between `admin`, `volunteer`, and signed-out states)
  - `FakeConnectivitySource` (toggle online/offline network states deterministically)

## 3. Static State Cleanup for Share / FileProvider Tests
- When testing share intents or exported files backed by `androidx.core.content.FileProvider`, reset its static `sCache` map via `context.classLoader` in `@Before` and `@After` to prevent cross-test leakage.

## 4. Maestro YAML E2E Flows (`.maestro/flows/`)
- Ensure Compose screens expose `Modifier.testTag("<tag>")` and root semantics preserve `testTagsAsResourceId = true` so Maestro can target elements deterministically by `id: "<tag>"`.