# PawGuard Global Engineering & QA Rules

You are working in the **PawGuard** monorepo (`pwa/` Web & iPhone PWA + `app/` Native Android Kotlin/Jetpack Compose + Firebase Auth/Firestore + GitHub Actions CI) on **Windows (PowerShell, JDK 21)**.

## Language & Documentation Standard
- **Strict English Output:** Write all specifications, PR descriptions, commit messages, test descriptions (`describe`/`it`/`test` names, Maestro flow titles), KDoc, and inline code comments strictly in clear, idiomatic **English**.

## Core Architecture & Security Invariants
1. **Fail-Closed Emulator Isolation:** Production and release builds must NEVER connect to local Firebase emulators (`10.0.2.2` / `localhost`). Debug and test emulator initialization must fail closed if misconfigured.
2. **Offline-First Data Integrity:** Firestore write commit errors must surface cleanly to the UI instead of failing silently.
3. **Supported Stack Only:** Never introduce unsupported frameworks (no Python, Mocha, Cypress, or Appium). Use only Vitest, Playwright, Kotlin JUnit4 + Robolectric, Maestro YAML, and `firestore.test.js`.
4. **Test Integrity:** Never weaken production logic or write vacuous assertions (`assertTrue(true)`) to pass tests.
5. **Repository Hygiene:** Never stage or commit temporary reports (`*.html`), `__pycache__`, `.aistudio/`, or untracked local artifacts.

## Token-Efficient Command Execution (Windows PowerShell)
- Always pipe verbose build/test output through `Select-Object -Last 40` while preserving exit codes:
  `<command> 2>&1 | Select-Object -Last 40; if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }`

## Circuit Breaker & State Continuity
- **Max 2 Iterations (`Iteration 1/2` -> `2/2`):** Every step-back or `REQUEST CHANGES` increments `Iteration`. At `Iteration 2/2`, if verification or review still fails, **STOP IMMEDIATELY** and report diagnostics to the user.
- **Self-Contained `Pipeline State Block`:** Preserve and update the `Pipeline State Block` at the end of every agent response so the user can open a fresh chat (`Ctrl+L`) at any stage without losing context.