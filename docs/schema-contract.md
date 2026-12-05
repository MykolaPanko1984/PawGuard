# PawGuard Shared Firestore Schema Contract

This document is the **single source of truth** shared by the **PawGuard Android app** (Kotlin / Jetpack Compose) and the **PawGuard iPhone Companion PWA** (TypeScript / React). Every read and write on both platforms **must** conform to this contract and to the deployed `firestore.rules`.

---

## 1. Firebase Project & Named Database

| Key | Value |
| :--- | :--- |
| Firebase Project ID | `gen-lang-client-0542576536` |
| Firestore Database ID *(non-default!)* | `ai-studio-android-pawguard-3e0ccb54-f0ca-49d5-a00d-a019f3acfb8e` |
| Public Registry Scope Constant | `public_rescue` |
| Permanent Always-Admin Email | `punkfranuk@gmail.com` |
| Bootstrapped Default Admin Emails | `punkfranuk@gmail.com`, `testtraveler23@gmail.com` |

> **CRITICAL:** Both clients **must** connect explicitly to the named Firestore database ID above—never the `(default)` database.

---

## 2. Document ID Validation

Every document ID across all collections must satisfy `isValidId(id)`:
- Type: `string`
- Length: `1..128` characters
- Pattern: `^[a-zA-Z0-9_\-]+$`

---

## 3. Collections & Field Constraints

### 3.1 `/users/{uid}` (`UserProfile`)

**Allowed Keys (exact set on create):** `uid`, `displayName`, `email`, `role`, `status`, `preferredLanguage`, `createdAt`, `updatedAt`

**Optional Audit Keys (set on admin status updates):** `statusUpdatedBy`, `statusUpdatedAt`, `blockReason`

| Field | Type | Constraints |
| :--- | :--- | :--- |
| `uid` | `string` | `1..128` chars; must equal `{uid}` path param and `request.auth.uid` on create; immutable on update. |
| `displayName` | `string` | `1..80` chars. |
| `email` | `string` | `0..150` chars. |
| `role` | `string` | Enum: `"admin" \| "volunteer" \| "viewer"`. **On create:** must be `"volunteer"` (or `"admin"` only when `email_verified == true` and email is `punkfranuk@gmail.com` or `testtraveler23@gmail.com`). |
| `status` | `string` | Enum: `"pending" \| "approved" \| "blocked"`. **On create:** must be `"pending"` (or `"approved"` for verified bootstrapped admins). Legacy docs without `status` are grandfathered as `"approved"`. |
| `statusUpdatedBy` | `string?` | Optional (`1..128` chars); required to equal `request.auth.uid` whenever an admin changes `status`. |
| `statusUpdatedAt` | `Timestamp?` | Optional (`<= request.time`); required via `serverTimestamp()` whenever an admin changes `status`. |
| `blockReason` | `string?` | Optional (`0..300` chars); set when blocking, cleared to `null`/empty when unblocking. |
| `preferredLanguage` | `string` | Enum: `"en" \| "uk"`. |
| `createdAt` | `Timestamp` | `serverTimestamp()`, `<= request.time`, immutable on update. |
| `updatedAt` | `Timestamp` | `serverTimestamp()`, `<= request.time`. |

**Access Rules:**
- `get`: owner (`request.auth.uid == userId`, including pending/blocked users so the client can render status/blockReason) or active `admin`.
- `list`: **active `admin` only** — non-admin clients must never subscribe to `/users`.
- `update`: non-blocked owner may only update `displayName`, `preferredLanguage`, `updatedAt`; verified bootstrapped admins may self-heal their own `role`/`status` to `admin`/`approved`; active `admin` may update another user's `role`/`status`/audit fields (cannot self-demote/self-block, cannot demote/block default admin emails, cannot promote unapproved users to `admin`, and blocking is restricted to `volunteer` accounts).
- `delete`: active `admin` only (cannot delete self or protected default admin emails).

---

### 3.2 `/animals/{animalId}` (`AnimalRecord`)

**Required Keys on Create:** `registryScope`, `name`, `species`, `status`, `age`, `sex`, `tagNumber`, `healthNotes`, `vaccinations`, `urgentAdoption`, `urgentReason`, `latitude`, `longitude`, `locationLabel`, `photoCount`, `videoCount`, `createdByUid`, `createdByName`, `updatedByUid`, `updatedByName`, `createdAt`, `updatedAt`.

**Optional Allowed Keys:** `shelterName`, `adopterName`, `adopterPhone`, `adopterAddress`, `fosterName`, `fosterPhone`, `fosterAddress`, `tags`, `medicalCardName`, `medicalCardMimeType`, `medicalCardSummary`, `coverPhotoBase64`, `videoLink`, `updateHistory`.

| Field | Type | Constraints |
| :--- | :--- | :--- |
| `registryScope` | `string` | Must equal `"public_rescue"`; immutable on update. Queries **must** filter `where("registryScope", "==", "public_rescue")`. |
| `name` | `string` | `1..80` chars. |
| `species` | `string` | Enum: `"DOG" \| "CAT"`. |
| `status` | `string` | Enum: `"ON_STREET" \| "IN_SHELTER" \| "IN_FOSTER" \| "PLACED"`. Once `PLACED`, only `admin` can update the record. |
| `shelterName` | `string?` | Optional, `<= 150` chars (prompted when `status == "IN_SHELTER"`). |
| `adopterName` | `string?` | Optional, `<= 120` chars (new owner full name when `status == "PLACED"`). |
| `adopterPhone` | `string?` | Optional, `<= 40` chars (new owner phone number when `status == "PLACED"`). |
| `adopterAddress` | `string?` | Optional, `<= 250` chars (new owner address when `status == "PLACED"`). |
| `fosterName` | `string?` | Optional, `<= 120` chars (foster carer full name when `status == "IN_FOSTER"`). |
| `fosterPhone` | `string?` | Optional, `<= 40` chars (foster carer phone number when `status == "IN_FOSTER"`). |
| `fosterAddress` | `string?` | Optional, `<= 250` chars (foster carer address when `status == "IN_FOSTER"`). |
| `age` | `string` | `<= 40` chars. |
| `sex` | `string` | Enum: `"MALE" \| "FEMALE" \| "UNKNOWN"`. |
| `tagNumber` | `string` | Optional ID/microchip/ear-tag string, `<= 60` chars. |
| `tags` | `string[]?` | **Max 15 items**, each trimmed, leading `#` stripped, whitespace collapsed, case-insensitively deduplicated, `1..32` chars. |
| `healthNotes` | `string` | `<= 2000` chars. |
| `vaccinations` | `string[]` | **Max 30 items** of `string`. |
| `urgentAdoption` | `boolean` | Required boolean. |
| `urgentReason` | `string` | `<= 300` chars. |
| `latitude` | `number` | `-90..90` (default Kyiv `50.4501` if unset). |
| `longitude` | `number` | `-180..180` (default Kyiv `30.5234` if unset). |
| `locationLabel` | `string` | `<= 200` chars. |
| `medicalCardName` | `string?` | Optional, `<= 150` chars. |
| `medicalCardMimeType` | `string?` | Optional, `<= 80` chars. |
| `medicalCardSummary` | `string?` | Optional, `<= 3000` chars. |
| `coverPhotoBase64` | `string?` | Optional raw base64 JPEG (no `data:` prefix). **Rule ceiling: `<= 180,000` chars.** PWA target: **`<= 60,000` chars** (`<= 480px`) to minimize cellular egress. |
| `photoCount` | `int` | `0..20` (app UI caps pet photos at **3**). |
| `videoCount` | `int` | `0..10`. |
| `videoLink` | `string?` | Optional, `<= 500` chars. |
| `createdByApprovedUser` | `boolean` | Required on new creates (`true` for approved users/admins, `false` for `pending` blind-drop submissions); optional on legacy docs (defaults to `true`). |
| `createdByUid` / `createdByName` | `string` | `1..128` / `1..80` chars; **immutable on update**. |
| `updatedByUid` / `updatedByName` | `string` | `1..128` / `1..80` chars; `updatedByUid` must equal `request.auth.uid` on write. |
| `createdAt` | `Timestamp` | `serverTimestamp()`, `<= request.time`, **immutable on update**. |
| `updatedAt` | `Timestamp` | `serverTimestamp()`, `<= request.time`. |
| `updateHistory` | `RecordDateEntry[]?` | **Max 50 entries**. Each entry has **exact 4 keys**: `{ timestamp: Timestamp, updatedByUid: string(1..128), updatedByName: string(1..80), action: "CREATED" \| "UPDATED" \| "STATUS_CHANGED" }`. Before updating `updatedAt`, archive the prior `updatedAt` (or `createdAt`) and prior editor into `updateHistory`. |

**Access Rules:**
- `get` / `list`: **approved** signed-in users (or bootstrapped admins) where `registryScope == "public_rescue"`. Both `pending` and `blocked` users are denied reads at the rules level.
- `create`: approved `admin`/`volunteer` (must set `createdByApprovedUser: true`), OR `pending` `volunteer` (blind drop — must set `createdByApprovedUser: false`).
- `update`: approved `admin` or `volunteer` (`PLACED` updates restricted to `admin`).
- `delete`: approved `admin`, or approved `volunteer` who originally created the record (`createdByUid == request.auth.uid`).

---

### 3.3 `/animals/{animalId}/media/{mediaId}` (`AnimalMedia`)

**Required Keys:** `animalId`, `registryScope`, `mediaType`, `fileName`, `mimeType`, `uploadedByUid`, `createdAt`.
**Optional Allowed Keys:** `dataBase64`, `externalUrl`, `localUri`, `durationSec`.

| Field | Type | Constraints |
| :--- | :--- | :--- |
| `animalId` | `string` | Must equal `{animalId}` path param (`1..128` chars). |
| `registryScope` | `string` | Must equal `"public_rescue"`. |
| `mediaType` | `string` | Enum: `"PHOTO" \| "VIDEO" \| "MEDICAL_CARD"`. |
| `fileName` | `string` | `1..150` chars. |
| `mimeType` | `string` | `1..100` chars (e.g., `"image/jpeg"`). |
| `dataBase64` | `string?` | Optional raw base64 (no `data:` prefix). **Rule ceiling: `<= 220,000` chars.** App budget: **`<= 205,000` chars** (`<= 1024px` JPEG, max 3 photos/animal). |
| `externalUrl` / `localUri` | `string?` | Optional, `<= 500` chars each. |
| `durationSec` | `int?` | Optional, `0..3600`. |
| `uploadedByUid` | `string` | Must equal `request.auth.uid` (`1..128` chars). |
| `createdAt` | `Timestamp` | `serverTimestamp()`, `<= request.time`. |

**Access Rules:**
- `create`: `admin` or `volunteer`, **and parent `/animals/{animalId}` must exist (`existsAfter`)** — always commit initial photos in the same `WriteBatch` as a newly created animal!
- `update`: **forbidden** (`false`).
- `delete`: `admin`, or `volunteer` who uploaded the media or created the parent animal.

---

### 3.4 `/activity_logs/{logId}` (`ActivityLog`)

**Exact Required Keys (append-only; update/delete forbidden):** `actorUid`, `actorName`, `actorRole`, `action`, `targetId`, `targetName`, `details`, `createdAt`.

| Field | Type | Constraints |
| :--- | :--- | :--- |
| `actorUid` | `string` | Must equal `request.auth.uid` (`1..128` chars). |
| `actorName` | `string` | `1..80` chars. |
| `actorRole` | `string` | Enum: `"admin" \| "volunteer" \| "viewer"`. |
| `action` | `string` | Exact enum: `"ANIMAL_CREATED" \| "ANIMAL_UPDATED" \| "STATUS_CHANGED" \| "ANIMAL_DELETED" \| "MEDICAL_PARSED" \| "MEDIA_ADDED" \| "ROLE_UPDATED" \| "REPORT_EXPORTED" \| "USER_APPROVED" \| "USER_BLOCKED" \| "USER_UNBLOCKED"`. |
| `targetId` | `string` | `0..128` chars. |
| `targetName` | `string` | `0..120` chars. |
| `details` | `string` | `0..500` chars. |
| `createdAt` | `Timestamp` | `serverTimestamp()`, `<= request.time`. |

**Access Rules:**
- `list`: active `admin` may list all logs; non-blocked non-admins MUST query with `where("actorUid", "==", request.auth.uid)`. Blocked users are denied all access.
- `update` / `delete`: always `false`.

---

## 4. Shared Preset Tags & Search Scopes

- **Quick-Add Preset Tags:** `friendly`, `shy`, `needs vet`, `sterilized`, `vaccinated`, `puppy/kitten`, `injured`, `collar` (stored cleanly as strings in `tags[]`).
- **Unified Search Scopes:** `ALL`, `TAG` (matches `tags[]` and `tagNumber`), `NAME` (matches `name`), `LOCATION` (matches `locationLabel` and `shelterName`).
