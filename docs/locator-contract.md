# PawGuard Unified Locator Contract

Single source of truth for cross-platform UI automation identifiers shared by:
- **Web / PWA (`pwa/src/`)**: `data-testid="<id>"` (consumed by Playwright `page.getByTestId(...)`)
- **Native Android (`app/src/main/`)**: `Modifier.testTag("<id>")` (consumed by Robolectric Compose UI tests and Maestro `id:`)

## Platform Rules
1. **Naming Convention**: Strict `snake_case`.
   - Buttons / CTAs: `_button` (FABs keep `_fab`, filter chips keep `_chip`, nav tabs keep `nav_tab_<tab>`)
   - Inputs / selects / textareas: `_input`
   - Switches / checkboxes: `_switch`
   - Containers / banners / errors: `_view`, `_card`, `_banner`, `_error`, `_pill`
2. **Compose Resource ID Exposure (Android / Maestro)**:
   - Apply `Modifier.semantics { testTagsAsResourceId = true }` on the root `Surface`/`Scaffold` in `MainActivity.kt`.
   - **Dialog Window Rule**: Jetpack Compose renders `AlertDialog` in a separate window outside the root `Scaffold`, so `Modifier.semantics { testTagsAsResourceId = true }` MUST also be applied directly on the delete confirmation `AlertDialog` in `AnimalDetailScreen.kt` so Maestro can locate `detail_delete_confirm_button` and `detail_delete_cancel_button` by `id`.
3. **Emulator-Only CI Auth Gate**:
   - Production builds render **100% Google Sign-In only** (`google_sign_in_button`).
   - Emulator test login controls (`emulator_login_*`) render **strictly** when:
     - **PWA**: `VITE_FIREBASE_USE_EMULATOR === "true"`
     - **Android**: `BuildConfig.DEBUG` AND explicit emulator launch/build flag is enabled
   - Firebase Emulator ports: **Auth** `127.0.0.1:9099`, **Firestore** `127.0.0.1:8085` (serving named DB `ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e` with `firestore.rules`).
   - Isolated CI accounts: `e2e-web@pawguard.test` (Playwright) and `e2e-android@pawguard.test` (Maestro).
4. **PWA Editor Validation**:
   - `AnimalEditorModal.tsx` uses `<form noValidate>` so custom inline validation (`editor_name_error`) renders deterministically instead of browser-native tooltips.

---

## 1. Auth & Emulator-Gated CI Login

| Locator ID | Platform Scope | Notes |
|---|---|---|
| `auth_screen` | Both | Root authentication container |
| `google_sign_in_button` | Both | Production Google Sign-In CTA |
| `auth_language_en_button` | Both | Switch language to English |
| `auth_language_uk_button` | Both | Switch language to Ukrainian |
| `emulator_login_email_input` | Both (Emulator-only) | CI test email input |
| `emulator_login_password_input` | Both (Emulator-only) | CI test password input |
| `emulator_login_submit_button` | Both (Emulator-only) | Submit emulator Email/Password sign-in |
| `auth_error_banner` | Both | Inline auth error alert |

## 2. Shell, Navigation & Offline Resilience

| Locator ID | Platform Scope | Notes |
|---|---|---|
| `topbar_app_title` | Both | Authenticated shell header title |
| `sync_status_pill` | Both | Live Firestore sync/offline indicator |
| `nav_tab_map` | Both | Rescue Map tab |
| `nav_tab_animals` | Both | Animals List tab |
| `nav_tab_admin` | Both (Admin only) | Admin Dashboard tab |
| `nav_tab_alerts` | Both | Alerts & Profile tab |
| `offline_mode_banner` | Android | Network offline banner |
| `pending_writes_warning_banner` | PWA | Queued offline writes warning |
| `offline_map_fallback_overlay` | PWA | Offline GPS/cards fallback when tiles fail |

## 3. Rescue Map & Animals List (Dashboard)

| Locator ID | Platform Scope | Notes |
|---|---|---|
| `rescue_map_canvas` | Both | Interactive map container |
| `map_add_animal_fab` | Both | Open Create Pet editor from Map |
| `list_add_animal_fab` | Both | Open Create Pet editor from Animals List |
| `animals_search_input` | Both | Search input on Animals List |
| `map_search_input` | Both | Search input on Rescue Map |
| `clear_filters_button` | Both | Reset search query and active filters |
| `urgent_filter_chip` | Both | Filter to urgent rescue records |
| `animal_card_<id>` | Both | Individual pet card in list |
| `animals_empty_state` | Both | Empty search/list state container |
| `map_preview_card` | Both | Selected map pin bottom preview card |

## 4. Create & Edit Animal Form

| Locator ID | Platform Scope | Notes |
|---|---|---|
| `animal_editor_view` | Both | Root editor modal/screen |
| `editor_cancel_button` | Both | Cancel/back button without saving |
| `editor_save_button` | Both | Submit Create or Edit form |
| `editor_form_error` | Both | Top-level save/validation error banner |
| `editor_name_input` | Both | Pet name input (required) |
| `editor_name_error` | Both | Inline validation error when name is blank |
| `editor_species_input` | PWA | `<select>` for `DOG` / `CAT` |
| `editor_species_<dog\|cat>` | Android | FilterChip options for species |
| `editor_sex_input` | PWA | `<select>` for `UNKNOWN` / `MALE` / `FEMALE` |
| `editor_sex_<unknown\|male\|female>` | Android | FilterChip options for sex |
| `editor_status_input` | PWA | `<select>` for rescue status |
| `status_option_<status>` | Android | Status selector chips (`on_street`, `in_shelter`, `in_foster`, `placed`) |
| `editor_shelter_name_input` | Both | Conditional shelter name input (`IN_SHELTER`) |
| `editor_age_input` | Both | Estimated age input |
| `editor_microchip_input` | Both | Microchip / ear-tag ID input |
| `editor_custom_tag_input` | Both | Multi-value hashtag text input |
| `editor_add_tag_button` | Both | Add entered tag(s) to record |
| `editor_tag_error` | Both | Tag limit / validation error text |
| `editor_preset_tag_<slug>` | Both | Quick preset hashtag chip |
| `editor_tag_chip_<tag>` | Both | Selected hashtag chip |
| `editor_location_label_input` | Both | Street / landmark label input |
| `editor_gps_button` | Both | Populate coordinates from device GPS |
| `editor_health_input` | Both | Health notes textarea/input |
| `editor_vaccinations_input` | Both | Vaccinations input |
| `editor_urgent_switch` | Both | Urgent adoption toggle |
| `editor_urgent_reason_input` | Both | Conditional urgent reason input |
| `editor_photo_input` | PWA | `<input type="file" accept="image/*">` (no `capture` attribute) |
| `editor_add_photos_button` | Android | Native Android Photo Picker trigger button |

## 5. Animal Detail & Delete

| Locator ID | Platform Scope | Notes |
|---|---|---|
| `animal_detail_view` | Both | Root pet detail screen |
| `detail_animal_name` | Both | Pet name heading |
| `detail_back_button` | Both | Navigate back to List / Map |
| `detail_share_button` | Both | Share sheet / clipboard action |
| `detail_edit_button` | Both | Open editor for current pet |
| `detail_delete_button` | Both | Trigger delete confirmation |
| `detail_delete_confirm_button` | Android | `AlertDialog` confirm delete (PWA handles native `window.confirm()` via Playwright `page.once('dialog')`) |
| `detail_delete_cancel_button` | Android | `AlertDialog` cancel delete |
| `detail_tag_chip_<tag>` | Both | Clickable tag chip for cross-filtering |
| `detail_history_card` | Both | Chronological update history container |
| `detail_history_latest` | Both | Most recent update entry |
| `detail_history_created` | Both | Initial creation entry |
| `detail_history_expand_button` | Both | Expand/collapse older history entries |

## 6. Alerts / Profile & Logout

| Locator ID | Platform Scope | Notes |
|---|---|---|
| `alerts_profile_view` | Both | Root Alerts & Profile screen |
| `profile_user_email` | Both | Signed-in user's email address |
| `sign_out_button` | Both | Sign out from Alerts & Profile and return to `auth_screen` |
| `topbar_logout_button` | Both | Top-right authenticated header logout button |

## 7. RBAC, Moderation, Blind Drop & Email/Password Auth

| Locator ID | Platform Scope | Notes |
|---|---|---|
| `auth_tab_sign_in` | Both | Switch Email/Password auth card to Sign-In mode |
| `auth_tab_sign_up` | Both | Switch Email/Password auth card to Sign-Up mode |
| `auth_name_input` / `email_auth_name_input` | PWA / Android | Full name field in Sign-Up mode |
| `auth_email_input` / `email_auth_email_input` | PWA / Android | Email field for Email/Password auth |
| `auth_password_input` / `email_auth_password_input` | PWA / Android | Password field for Email/Password auth |
| `auth_confirm_password_input` / `email_auth_confirm_password_input` | PWA / Android | Confirm password field in Sign-Up mode |
| `auth_email_submit_button` / `email_sign_in_submit_button` / `email_sign_up_submit_button` | PWA / Android | Submit Email/Password Sign-In or Sign-Up |
| `auth_forgot_password_button` / `forgot_password_button` | PWA / Android | Trigger password reset email |
| `pending_approval_banner` | Both | Pending account notice banner on Animals List and Rescue Map |
| `pending_animals_empty_state` | Both | Blind-drop empty catalog state for `pending` users |
| `pending_submit_pet_cta` | Both | Primary CTA allowing `pending` users to submit a new pet record |
| `unverified_filter_chip` | Both | Filter chip on Animals List to show only unverified submissions |
| `unverified_submission_badge` | Both | Badge on pet cards created by unapproved (`pending`) users |
| `blocked_account_screen` | Both | Full-screen lockout view rendered immediately for `blocked` users |
| `blocked_reason_box` | Both | Admin-supplied block reason container (hidden when blank) |
| `blocked_logout_button` | Both | Logout action on `blocked_account_screen` |
| `admin_user_directory_section` | Both | Admin Dashboard User Directory & Moderation section |
| `admin_user_search_input` | Both | Search users by name or email |
| `admin_user_filter_all` / `_pending` / `_approved` / `_blocked` | Both | User status filter pills in Admin User Directory |
| `admin_user_card_<uid>` | Both | Individual user moderation card |
| `user_role_dropdown_<uid>` | Both | Role selector (`admin`/`volunteer`/`viewer`), disabled for self & protected default admins |
| `admin_approve_user_<uid>` | Both | One-click Approve action for `pending` users |
| `admin_block_user_<uid>` | Both | Open Block Reason dialog for `volunteer` users (hidden for admins & self) |
| `admin_unblock_user_<uid>` | Both | One-click Unblock action for `blocked` users |
| `block_reason_input` | Both | Optional block reason text input inside Block User dialog (`testTagsAsResourceId = true` on Android) |
| `confirm_block_user_btn` | Both | Confirm block button inside Block User dialog |

## 8. Volunteer Search, Sorting, Sterilization & Synchronized Map Sheet

| Locator ID | Platform Scope | Notes |
|---|---|---|
| `editor_sterilization_<sterilized\|not_sterilized\|unknown>` | Both | 3-option Sterilization Status selector in Pet Create/Edit form |
| `sterilization_badge_<sterilized\|not_sterilized\|unknown>` | Both | Sterilization status badge on List cards, Detail header, Map preview card, and Map sorted results |
| `animal_card_volunteer_<id>` | Both | Composite `Name (email)` volunteer attribution on Animals List cards |
| `detail_volunteer_attribution` | Both | Composite `Name (email)` volunteer attribution on Animal Detail screen |
| `volunteer_filter_button` | Both | Opens searchable volunteer picker (popover on Web, ModalBottomSheet on Android) |
| `volunteer_picker_popover` / `volunteer_picker_sheet` | PWA / Android | Searchable volunteer selector container (hidden for `pending` users) |
| `volunteer_search_input` | Both | Partial volunteer name or email search input inside volunteer picker |
| `volunteer_option_all` | Both | Clear volunteer filter option |
| `volunteer_option_<uid>` | Both | Unique volunteer row displaying `Name (email)` + pet count |
| `my_pets_filter_chip` | Both | One-tap `"My Pets"` toggle (`createdByUid == currentUserId`) |
| `sterilization_filter_<all\|sterilized\|not_sterilized\|unknown>` | Both | 4-option Sterilization filter chips synchronized across List & Map |
| `sort_select` / `sort_dropdown_button` | PWA / Android | Sort mode selector (`newest`, `oldest`, `volunteer_asc`, `volunteer_desc`) |
| `sort_option_<newest\|oldest\|volunteer_asc\|volunteer_desc>` | Android | Individual sort menu item inside Android sort `DropdownMenu` |
| `filter_results_count` | Both | Synchronized `"Showing X of Y"` result counter |
| `map_results_sheet` | Both | Collapsible Sorted Results Sheet anchored on Rescue Map (hidden for `pending` users) |
| `map_results_sheet_toggle` | Both | Expand/collapse toggle bar for `map_results_sheet` |
| `map_results_sheet_list` | Both | Scrollable sorted results list inside `map_results_sheet` |
| `map_result_item_<id>` | Both | Tappable pet row in `map_results_sheet` that pans map and opens `map_preview_card` |
| `map_empty_filter_banner` | Both | Synchronized empty-filter state banner on Rescue Map |
| `map_reset_filters_button` / `clear_filters_button` | PWA / Android | One-tap reset filters CTA inside `map_empty_filter_banner` |
