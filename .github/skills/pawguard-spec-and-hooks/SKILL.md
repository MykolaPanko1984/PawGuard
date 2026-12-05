---
name: pawguard-spec-and-hooks
description: Specification checklist and deterministic testTag / data-testid naming conventions for PawGuard features, bug fixes, and upfront test design across Web, iPhone PWA, and Native Android.
---

# PawGuard Specification & Testability Hook Convention

Apply this convention in `PM / BA` and `QA Analyst` so `Senior Developer` and `QA Automation` share identical, unambiguous selectors across platforms.

## 1. Unified Hook Naming Pattern
Use `snake_case` following `<domain>_<screen_or_component>_<element_action>`:
- **Android Compose:** `Modifier.testTag("<domain>_<component>_<element>")`
- **Web / iPhone PWA:** `data-testid="<domain>_<component>_<element>"`
- **Examples:**
  - `pet_list_sterilized_filter_toggle`
  - `pet_form_submit_button`
  - `pet_card_offline_sync_badge`
  - `export_dialog_csv_button`

## 2. Mandatory PawGuard Edge-Case Checklist
Before finalizing `AC-01..N` or `TC-01..N`, verify coverage of:
- **Offline Behavior:** What happens when Firestore is offline during read vs. write?
- **RBAC Boundaries:** Difference in UI visibility and backend enforcement between `admin` and `volunteer`.
- **Empty & Error States:** Zero matching filter results, network timeout, or permission denied.
- **iPhone PWA Viewport:** Layout and touch-target behavior on `390x844` (iPhone 14) in standalone PWA mode.
- **Bilingual UI:** Labels and validation messages verified in both `uk` and `en`.