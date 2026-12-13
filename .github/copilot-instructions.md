# PawGuard Global Engineering & QA Rules

You are working in the **PawGuard** monorepo (`pwa/` Web & iPhone PWA + `app/` Native Android Kotlin/Jetpack Compose + Firebase Auth/Firestore + GitHub Actions CI) on **Windows (PowerShell, JDK 21)**.

## Language & Documentation Standard
- **Strict English Output:** Write all specifications, task files, bug reports, PR descriptions, commit messages, test descriptions (`describe`/`it`/`test` names, Maestro flow titles), KDoc, and inline code comments strictly in clear, idiomatic **English**.

## Untracked Local Task Tracker (`tasks/` Folder)
- The local directory `tasks/` (git-ignored and untracked) stores task records created by `PM / BA` as `tasks/task-<number>-<slug>.md` (e.g., `tasks/task-001-offline-banner.md`).
- **Allowed Status Values:** `backlog` | `open` | `in progress` | `qa` | `blocked` | `done` | `released`
- **Blocked Rule:** Whenever a task's status is set to `blocked`, the agent MUST populate `Blocked Reason:` with a clear English explanation of what is blocking progress.
- **Lifecycle Ownership:**
  - `PM / BA` creates `tasks/task-<number>-<slug>.md` (default status `open`, or `backlog` if deferred) and updates status to `released` or `blocked` when requested.
  - `Senior Developer` updates `Status:` to `in progress` when starting implementation, `qa` when handing off to `QA Automation`, or `blocked` (with `Blocked Reason:`) on technical escalation.
  - `QA Automation` updates `Status:` to `done` after `PR Reviewer` approval and PR creation, or `blocked` (with `Blocked Reason:`) on Hard Stop escalation.
- **Git Hygiene:** NEVER stage or commit `tasks/` files.

## Untracked Local Bug Tracker (`issues/` Folder)
- The local directory `issues/` (git-ignored and untracked) stores discovered bugs as `issues/BUG-XXX-<slug>.md` (`BUG-001`, `BUG-002`, etc.).
- **Creators:** `QA Automation` (when test execution or verification uncovers a defect) and `QA Analyst` (when a codebase audit uncovers a real defect) create new bug files in `issues/` using the next sequential `BUG-XXX` ID.
- **Consumers:** `PM / BA`, `QA Analyst`, and `Senior Developer` read `issues/BUG-XXX*.md` whenever the user references a `BUG-XXX` ID.
- **Required Bug File Format (English):**
  - **Title:** `[app android] <Short Summary>` (Android-only), `[app web] <Short Summary>` (Web/iPhone PWA-only), or `[app] <Short Summary>` (reproducible on both platforms).
  - **Short Description:** Concise summary of expected vs. actual behavior, affected files, and severity (`P0/P1/P2`).
  - **Steps to Reproduce:** Written in **Cucumber (Gherkin)** (`Feature`, `Scenario`, `Given`, `When`, `Then`, `But`).
- **Git Hygiene:** NEVER stage or commit `issues/` files.

## Core Architecture & Security Invariants
1. **Fail-Closed Emulator Isolation:** Production and release builds must NEVER connect to local Firebase emulators (`10.0.2.2` / `localhost`). Debug and test emulator initialization must fail closed if misconfigured.
2. **Offline-First Data Integrity:** Firestore write commit errors must surface cleanly to the UI instead of failing silently.
3. **Supported Stack Only:** Never introduce unsupported frameworks (no Python, Mocha for PWA, or Cypress). Use Vitest, Playwright, Kotlin JUnit4 + Robolectric, Maestro YAML, opt-in Appium 2 + WebdriverIO (`appium/`), and `firestore.test.js`.
4. **Test Integrity:** Never weaken production logic or write vacuous assertions (`assertTrue(true)`) to pass tests.
5. **Repository Hygiene:** Never stage or commit `tasks/`, `issues/`, temporary reports (`*.html`), `__pycache__`, `.aistudio/`, or untracked local artifacts.

## Context & Token Optimization (Windows PowerShell)
- **Response Style & Token Efficiency:** Be concise and direct; skip greetings, filler, and obvious explanations. Output code, commands, and exact error messages accurately. If a task is clear, execute immediately.
- **Code Navigation (Serena MCP):** Prefer `serena` symbolic tools (find/read/replace symbols) over reading entire files.
- **Terminal Output (RTK):** Since this workspace runs in PowerShell (where the Bash auto-rewrite hook doesn't apply), prefix noisy commands with `rtk` (`rtk git diff`, `rtk git status`, `rtk npx playwright test`, `rtk npm test`, etc.). If `rtk` hides a detail needed to debug a failure, re-run that specific command without `rtk`.
- **Fallback Tail Pipe (when `rtk` is unavailable or bypassed):** Pipe verbose build/test output through `Select-Object -Last 40` while preserving exit codes:
  `<command> 2>&1 | Select-Object -Last 40; if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }`

## Circuit Breaker & State Continuity
- **Max 2 Iterations (`Iteration 1/2` -> `2/2`):** Every step-back or `REQUEST CHANGES` increments `Iteration`. At `Iteration 2/2`, if verification or review still fails, **STOP IMMEDIATELY** and report diagnostics to the user.
- **Self-Contained `Pipeline State Block`:** Preserve and update the `Pipeline State Block` at the end of every agent response so the user can open a fresh chat (`Ctrl+L`) at any stage without losing context.