---
name: firebase-rules-and-emulator
description: Security rules testing matrix and fail-closed emulator isolation checklist for PawGuard Firebase Auth and Firestore (firestore.rules, firestore.test.js, Emulator Suite ports 8085/9099).
---

# PawGuard Firebase Rules & Emulator Isolation Skill

Apply these rules whenever modifying or reviewing `firestore.rules`, `firestore.test.js`, or Firebase initialization code in `app/` and `pwa/`.

## 1. RBAC Security Test Matrix (`firestore.test.js`)
Every new collection, field, or mutation rule in `firestore.rules` must be verified against three contexts on the local Firestore Emulator (`0.0.0.0:8085` / Auth `0.0.0.0:9099`):
1. **Unauthenticated (`null` auth):** Deny all unauthorized reads/writes (`assertFails`).
2. **Volunteer role (`volunteer`):** Allow permitted reads and scoped volunteer actions; deny admin-only mutations (such as role escalation or restricted deletion).
3. **Admin role (`admin`):** Allow authorized administrative reads/writes (`assertSucceeds`) while still enforcing schema/field validation rules.

## 2. Fail-Closed Emulator Configuration Audit
- **Release / Production Safety:** Confirm production build variants and release bundles can NEVER resolve `10.0.2.2`, `localhost`, or `0.0.0.0` emulator hosts.
- **Fail-Closed Debug/Test Setup:** If emulator mode is explicitly enabled in debug/test configuration, missing or invalid emulator host/port settings must throw an explicit initialization error rather than silently falling back to live production Firebase.