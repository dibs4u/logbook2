# Medhanta LEAD Mobile — API Reference

Version 1.3 · 5 Dec 2026

This document covers every API the Medhanta LEAD mobile app uses:

| # | API | Base URL | Auth | Purpose |
|---|---|---|---|---|
| A | **Logbook API** (our PHP service) | `https://taxizee.com/lb/api` | JWT Bearer | Login, equipment list/detail, QR resolve, voice → English |
| B | **Medhanta LEAD backend** | `https://logbook.demo.187-126-126-5.sslip.io` | Medhanta session cookie | Equipment, status, entries, log types, **saving signed log entries** |
| C | **Sarvam AI** (called by A only) | `https://api.sarvam.ai` | API key (server only) | Speech → English text |

Reads come from the Logbook API (A) or the Medhanta backend (B). Writes always go to the Medhanta backend (B). A log entry is a 21 CFR Part 11 electronic signature, and only Medhanta can create one. The Logbook API's database account (`viewer_rahul`) is read-only and never writes.

---

## Contents

1. [Conventions](#1-conventions)
2. [Logbook API (A)](#2-logbook-api-a)
   - [GET /health](#21-get-health)
   - [POST /login](#22-post-login)
   - [GET /me](#23-get-me)
   - [GET /equipment](#24-get-equipment)
   - [GET /equipment/{code}](#25-get-equipmentcode)
   - [GET /qr/{token}](#26-get-qrtoken)
   - [POST /voice/transcribe](#27-post-voicetranscribe)
   - [GET /activity-schema](#28-get-activity-schema)
   - [GET /lookups](#29-get-lookups)
   - [Error codes](#210-error-codes)
3. [Medhanta LEAD backend (B)](#3-medhanta-lead-backend-b)
   - [Session](#31-session)
   - [Reads](#32-reads)
   - [Saving a log entry (check → sign → commit)](#33-saving-a-log-entry)
   - [The /sign e-signature handshake](#34-the-sign-e-signature-handshake)
   - [Complete / correct / verify](#35-complete--correct--verify)
   - [Logbook types and the data payload](#36-logbook-types-and-the-data-payload)
   - [Error codes](#37-error-codes)
4. [Sarvam AI (C)](#4-sarvam-ai-c)
5. [End-to-end app flows](#5-end-to-end-app-flows)
6. [Server deployment & configuration](#6-server-deployment--configuration)
7. [Security notes](#7-security-notes)
8. [Troubleshooting](#8-troubleshooting)

---

## 1. Conventions

- All traffic is HTTPS. The Logbook API returns `403 https_required` for plain HTTP unless `debug` is on.
- Bodies are JSON (`Content-Type: application/json`), except voice upload, which is `multipart/form-data`.
- Timestamps are ISO-8601. Medhanta expects UTC, for example `2026-12-05T04:48:00.000Z`.
- Logbook API responses always include `ok`:

```json
{ "ok": true, ...data }
{ "ok": false, "error": { "code": "invalid_credentials", "message": "Invalid login or password." } }
```

- The Logbook API sends `Cache-Control: no-store` on every response.

---

## 2. Logbook API (A)

**Base URL:** `https://taxizee.com/lb/api`
**Auth:** `Authorization: Bearer <token>` from `POST /login`. Every endpoint needs it except `/health` and `/login`.

### Data sources

| Data | Source (DB `identity` / `logbook`, read-only via SSH tunnel) |
|---|---|
| Employees, password hashes | `identity.public` / `platform` employee tables |
| Permissions | `product = 'logbook'` and (`code LIKE 'logbook.entry.%'` OR `code = 'logbook.voice_note.record'`) |
| Equipment | `logbook.report.equipment_v1` |
| Status | `logbook.report.equipment_status_v1` |
| Last calibration | `logbook.report.calibration_v1` |
| Open/overdue items | `logbook.report.overdue_v1` |
| Entries | `logbook.report.entry_v1` |

---

### 2.1 GET /health

No auth. Use it as a liveness check.

```json
200 { "ok": true, "service": "logbook-api", "time": "2026-12-05T05:30:00+00:00" }
```

---

### 2.2 POST /login

Verifies the employee's password against the stored scrypt hash and checks Logbook permission. On success it issues a JWT.

**Request**

```http
POST /login
Content-Type: application/json

{ "login": "superadmin", "password": "••••••••" }
```

| Field | Type | Required | Notes |
|---|---|---|---|
| `login` | string | yes | Case-insensitive; trimmed |
| `password` | string | yes | Max 1024 chars |

**Response 200**

```json
{
  "ok": true,
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "token_type": "Bearer",
  "expires_in": 43200,
  "employee": { "id": "4f0c…", "login": "superadmin", "name": "Super Admin (demo)" },
  "must_change_password": false,
  "permissions": ["logbook.entry.record_general", "logbook.entry.record_cleaning", "…"]
}
```

**JWT:** HS256, issuer `logbook-api`, lifetime 12 h (`jwt.ttl`). Claims are `sub` (employee id), `login`, `name`, `perms`, `iat`, `exp`, and `iss`.

**Password hashes:** the format is `scrypt$N$r$p$<base64 salt>$<base64 key>` (for example N=131072 or 16384, r=8, p=1, 16-byte salt, 64-byte key). They're verified in constant time with python3 `hashlib.scrypt`. Node and the PECL scrypt extension are fallbacks. Hashes are never returned or logged.

**Throttling:** after 8 failed attempts per login + client IP within 15 minutes, the API returns `429 too_many_attempts` with `Retry-After`.

**Errors:** `400 missing_fields`, `401 invalid_credentials` (the same message whether the login or the password is wrong), `403 account_inactive`, `403 account_locked`, `403 password_expired`, `403 no_logbook_access`, `429 too_many_attempts`.

---

### 2.3 GET /me

Checks that a stored token is still valid. Permissions are re-read from the database, so a revoked grant takes effect immediately.

```json
200 {
  "ok": true,
  "employee": { "id": "4f0c…", "login": "superadmin", "name": "Super Admin (demo)" },
  "permissions": ["logbook.entry.record_general", "…"]
}
```

**Errors:** `401 no_token`, `401 invalid_token`, `403 no_logbook_access`.

---

### 2.4 GET /equipment

Searchable, paginated equipment list with current status.

| Query | Default | Notes |
|---|---|---|
| `q` | — | Search code, name and location |
| `kind` | — | `equipment` \| `instrument` \| `area` |
| `all` | — | `1` includes inactive equipment |
| `limit` | 50 | 1–200 |
| `offset` | 0 | |

```http
GET /equipment?q=balance&kind=instrument&limit=20
Authorization: Bearer <token>
```

```json
200 {
  "ok": true,
  "total": 3, "limit": 20, "offset": 0,
  "items": [
    {
      "id": 119,
      "code": "BAL-201-01",
      "name": "Dispensing balance 32 kg (sterile dispensing booth)",
      "kind": "instrument",
      "location": "RM-201 Sterile dispensing booth",
      "active": true,
      "needs_calibration": true,
      "sop_refs": ["SOP-QC-021"],
      "status": {
        "state": "available",
        "fit_for_use": true,
        "blockers": [], "warnings": [],
        "in_use_batch": null,
        "cleaned_at": "2026-11-16T14:37:00Z", "clean_until": null,
        "calibration_due": "2027-05-15",
        "qualification": null, "sterile_valid_until": null,
        "room_code": "RM-201"
      }
    }
  ]
}
```

`id` is the **Medhanta equipment id**. The save call in §3.3 needs it.

**Errors:** `400 bad_kind`, `401`.

---

### 2.5 GET /equipment/{code}

Full detail for one piece of equipment, by code (for example `BAL-201-01`).

```json
200 {
  "ok": true,
  "equipment": {
    "...all list fields...": "",
    "cleaned_by": "Ramesh Yadav", "checked_at": null,
    "last_decontamination": null, "last_glove_test": null,
    "only_product": null, "moved_at": null,
    "reserved_from": null, "reserved_until": null,
    "reserved_for_batch": null, "reserved_by": null, "reserved_purpose": null
  },
  "calibration": {
    "performed_at": "2026-11-16T13:37:00Z", "result": "pass",
    "next_due": "2027-05-15", "certificate_ref": "per certificate"
  },
  "open_items": [
    { "event_id": 12, "kind": "pm_overdue", "due_at": "…", "detected_at": "…",
      "title": "…", "description": "…", "immediate_action": "…",
      "impact_notes": "…", "decision": "pending", "sent_at": null }
  ],
  "recent_entries": [
    {
      "entry_id": 2051, "version": 1,
      "type": "general_log", "change": "created",
      "activity_start": "2026-12-05T04:48:00Z", "activity_end": "2026-12-05T04:48:00Z",
      "product_code": null, "batch": null,
      "data": { "remarks": "…", "comment": "…" },
      "entered_by": "Super Admin (demo)", "entered_at": "2026-12-05T04:48:10Z",
      "late": false,
      "signed": ["performed"]
    }
  ]
}
```

- `recent_entries` holds the latest version of each entry, newest activity first, up to 50.
- `calibration` is `null` if the equipment has never been calibrated.

**Errors:** `400 missing_code`, `404 not_found`, `401`.

---

### 2.6 GET /qr/{token}

Resolves a scanned QR token to the same payload as §2.5.

The portal's QR codes encode `https://logbook.demo.187-126-126-5.sslip.io/e/<token>`. Send only the `<token>` part.

```http
GET /qr/k9Xq2…
Authorization: Bearer <token>
```

**Errors:** `404 qr_not_found` (unknown or inactive), `401`.

---

### 2.7 POST /voice/transcribe

Converts a voice note in any supported Indian language, or English, into English text using Sarvam. The Sarvam key stays on the server.

```http
POST /voice/transcribe
Authorization: Bearer <token>
Content-Type: multipart/form-data; boundary=…

audio = <file: note.wav, audio/wav>
```

| Field | Notes |
|---|---|
| `audio` | WAV recommended: 16 kHz mono PCM, under ~30 s. Max 10 MB. |

```json
200 { "ok": true, "text": "Balance cleaned and verified with standard weight.", "language": "hi-IN" }
```

**Errors:** `400 no_audio`, `400 bad_upload`, `413 too_large`, `422 empty_transcript` (no speech heard), `502 sarvam_failed` (the message holds Sarvam's reason), `401`.

---

### 2.8 GET /activity-schema

Lists, for every log type, the fields the portal stores. The app reads it to send each form field under the portal's own key. It's learned from `logbook.public.logbook_settings` and `public.entries` (read-only), and cached for 10 minutes in `~/logbook_runtime/activity_schema.json`. Add `?refresh=1` to rebuild the cache.

```json
200 {
  "ok": true, "cached": false,
  "types": {
    "maintenance": {
      "settings": { "sopRef": "SOP-ENG-004", "checklist": [], "limits": {}, "...": "" },
      "settings_version": 1,
      "entries": 22,
      "top": { "product": 0, "batch": 0, "ended": 20 },
      "keys": {
        "failureCategory": { "n": 15, "type": "string", "values": ["electrical", "mechanical"] },
        "doneBy":          { "n": 22, "type": "number", "sample": 7 },
        "parts":           { "n": 22, "type": "array",  "sample": [{ "name": "Belt", "qty": 1 }] }
      }
    }
  }
}
```

- `values` lists the distinct stored values of short text keys (up to 15). The app uses it for pick-lists.
- `sample` is one stored value of an array, object, number or boolean key. The app uses it to match the shape (for example, a person as an id or a name).

### 2.9 GET /lookups

Returns the pick-lists for one piece of equipment, for the activity forms.

```http
GET /lookups?equipment_id=119
Authorization: Bearer <token>
```

```json
200 {
  "ok": true,
  "equipment": { "id": 119, "code": "BAL-201-01", "kind": "instrument", "sterile": true,
                 "room_code": "RM-201", "in_use_batch": null, "...": "" },
  "products": [{ "id": 4, "code": "PRD-004", "name": "…" }],
  "batches":  [{ "batch": "B24001", "product_id": 4, "product_code": "PRD-004",
                 "product_name": "…", "used_here": true }],
  "rooms":    [{ "id": 201, "code": "RM-201", "name": "Sterile dispensing booth" }],
  "people":   [{ "id": 7, "name": "Ramesh Yadav" }]
}
```

| List | Source (logbook DB, read-only) |
|---|---|
| products | `public.products` (active) |
| batches | Batches in `public.entries` and `public.reservations`, newest first, max 300. `used_here` marks batches used on this equipment. |
| rooms | Active `public.equipment` rows with `kind = 'area'` |
| people | Signers in `public.signatures` (user id and printed name) |

**Errors:** `400 missing_equipment`, `401`.

### 2.10 Error codes

| HTTP | code | Meaning |
|---|---|---|
| 400 | `bad_json` | Body is not valid JSON |
| 400 | `missing_fields` | `login`/`password` missing |
| 400 | `bad_kind` | `kind` not equipment/instrument/area |
| 400 | `missing_code` | No equipment code |
| 400 | `missing_equipment` | `/lookups` without `equipment_id` |
| 400 | `no_audio` / `bad_upload` | Voice file missing/invalid |
| 401 | `no_token` | No `Authorization: Bearer` header |
| 401 | `invalid_token` | Bad signature, wrong issuer, or expired |
| 401 | `invalid_credentials` | Wrong login or password |
| 403 | `https_required` | Plain HTTP used |
| 403 | `account_inactive` / `account_locked` / `password_expired` | Account state |
| 403 | `no_logbook_access` | No qualifying Logbook permission |
| 404 | `not_found` / `qr_not_found` | Unknown route, equipment or QR |
| 405 | `method_not_allowed` | Wrong HTTP method |
| 413 | `too_large` | Audio over 10 MB |
| 422 | `empty_transcript` | No speech detected |
| 429 | `too_many_attempts` | Login throttled; see `retry_after` |
| 500 | `server_error` / `config_missing` | Server problem (details only when `debug` = true) |
| 502 | `sarvam_failed` | Sarvam call failed |

---

## 3. Medhanta LEAD backend (B)

**Base URL:** `https://logbook.demo.187-126-126-5.sslip.io`
**SSO:** `https://demo.187-126-126-5.sslip.io` (OIDC)
**Auth:** Medhanta session cookie, the same one the web portal uses.

The Logbook API's JWT is **not** accepted here, and the Medhanta cookie isn't accepted by the Logbook API.

### 3.1 Session

| Method | Path | Notes |
|---|---|---|
| GET | `/api/session` | `{ "me": { "id", "username", "fullName", "permissions": [...] } }`. A missing `me` (or 401) means signed out. |
| POST | `/api/logout` | Ends the session |

**How the app signs in:** the user types a username and password on the native screen. The app then:

1. calls `POST /login` on the Logbook API to get the JWT;
2. signs in to Medhanta SSO in a hidden WebView with the same credentials, which sets the session cookie;
3. polls `/api/session` until `me` is present (up to ~24 s).

The cookie lives in Android's WebView `CookieManager` and is shared with OkHttp. Credentials are kept in `EncryptedSharedPreferences` for background signing and erased on logout.

### 3.2 Reads

| Method | Path | Returns |
|---|---|---|
| GET | `/api/equipment` | Array of equipment: `id, code, name, kind, location, room, group, qrUrl, …` (about 221 items in the demo) |
| GET | `/api/equipment/status` | Array of status for all equipment, keyed by `equipmentId` |
| GET | `/api/equipment/{id}/status` | Status for one item (state, due dates, blockers) |
| GET | `/api/equipment/{id}/entries` | Array of entries: `entryId, version, logbookType, change, activityStart, activityEnd, productCode, batch, data, enteredBy, enteredAt, late, signed[], awaitingVerification` |
| GET | `/api/equipment/{id}/history` | Full version history |
| GET | `/api/logbook-types` | Array of 15 log types with in-force `settings` (`checklist[]`, `sopRef`, `pressurePoints[]`, `limits`), `appliesTo`, `alwaysVerified`, `mayRecord` |
| GET | `/api/workorders?equipmentId={id}` | Work orders |

### 3.3 Saving a log entry

`POST /api/equipment/{equipmentId}/entries` is called **twice**, and the e-signature is obtained between the two calls. **Build the body once and send exactly the same body both times.** The signature is bound to the content hash, so any change between the two calls returns `content_changed`.

**Step 1 — validate**

```http
POST /api/equipment/119/entries
Content-Type: application/json
Cookie: <medhanta session>

{
  "activityStart": "2026-12-05T04:48:00.000Z",
  "activityEnd":   "2026-12-05T04:48:00.000Z",
  "logbookType":   "general_log",
  "data": {
    "remarks":     "Balance cleaned and verified with 20 kg standard weight.",
    "comment":     "Balance cleaned and verified with 20 kg standard weight.",
    "notes":       "Balance cleaned and verified with 20 kg standard weight.",
    "description": "Balance cleaned and verified with 20 kg standard weight.",
    "workDone":    "Balance cleaned and verified with 20 kg standard weight."
  },
  "check": true
}
```

→ `{"ok": true}` means the entry is valid.

> **Why the text is sent under five keys:** each log type's form keeps only the free-text field it knows, and drops the rest. `general_log` doesn't keep `remarks`. Sending the text under every free-text key means the portal's **Details** column always shows it. If a type ever rejects the extra keys, the app retries the check with `remarks` only. This is app v1.2 behaviour.

**Step 2 — sign:** get a proof for meaning `performed` (§3.4).

**Step 3 — commit:** send the same body without `check`, with the signature added:

```json
{
  "activityStart": "2026-12-05T04:48:00.000Z",
  "activityEnd":   "2026-12-05T04:48:00.000Z",
  "logbookType":   "general_log",
  "data": { "...identical to step 1...": "" },
  "lateReason": "…only if the entry is late…",
  "signature": { "proof": "<proof from /sign>" }
}
```

→ `{"ok": true}`. For `alwaysVerified` types, the entry is now **Awaiting verification**.

### 3.4 The /sign e-signature handshake

```
GET /sign?meanings=performed        (comma-separate several meanings)
```

The page asks for the user's password, then posts a message to `window.opener`:

- success: `{ "signProof": "<proof>" }`
- failure: `{ "signError": "<message>" }`

The web portal accepts the message only from its own origin and from the popup it opened. Closing the window without a message means the user cancelled.

| Action | Meaning |
|---|---|
| New entry / complete | `performed` |
| Correction | `corrected` |
| Second-person verification | `verified` |
| Voice note confirmation | `voice_confirmed` |
| Batch release | `released` |

**How the mobile app handles it (no visible page):**

1. It opens `/sign?meanings=performed` in an invisible 1-dp WebView, with a 35 s timeout.
2. Before any page script runs (`WebViewCompat.addDocumentStartJavaScript`), it installs a shim. The shim defines `window.opener.postMessage` and `window.close` and forwards both to the native bridge `AndroidSign`.
3. It fills the stored username and password and submits.
4. When the proof arrives, step 3 (commit) runs. If no stored credentials exist, the app shows a visible fallback dialog with the same page.

> **Compliance:** background signing uses the password the user signed in with. It doesn't re-prompt for each signature. Confirm this fits your Part 11 / quality procedures. The alternative is to re-enable the visible signing dialog.

### 3.5 Complete / correct / verify

| Method | Path | Body | Signature meaning |
|---|---|---|---|
| POST | `/api/entries/{id}/complete` | `{ activityEnd, data, lateReason?, check?, trainedTyped?, voiceNotes?, signature }` | `performed` |
| POST | `/api/entries/{id}/correct` | `{ ...changed fields, reason, signature }`. `reason` is required; this creates a new version. | `corrected` |
| POST | `/api/entries/{id}/verify` | `{ contentHash, signature }` | `verified` |

Saved entries can't be edited, only corrected. Each correction is a new signed version.

### 3.6 Logbook types and the data payload

Every `data` object can carry `checklist` (an object of exact checklist label → `true`/`false`) and free text. Other fields depend on the type. Use the type's `key` as `logbookType`.

| key | Label | Applies to | Always verified | SOP | Type-specific fields | In app |
|---|---|---|---|---|---|---|
| `general_log` | General equipment log | equip/instr/area | no | SOP-PRD-001 | free text only | ✅ default |
| `equipment_cleaning` | Equipment cleaning | equip/instr | yes | SOP-PRD-012 | `cleaningType`: `batch_to_batch` \| `product_change` \| `major` | ✅ |
| `area_cleaning` | Area cleaning | area | yes | SOP-PRD-015 | `cleaningType`, checklist | ✅ |
| `change_over` | Change over | all | yes | SOP-PRD-018 | checklist | ✅ |
| `requalification` | Requalification | all | yes | SOP-VAL-001 | checklist | ✅ |
| `calibration` | Calibration / check | equip/instr | yes | SOP-QC-021 | `result` (pass/fail), `nextDue` (date), `certificateRef` | ✅ |
| `equipment_use` | Equipment use | all | no | SOP-PRD-010 | top-level `productId`, `batch` | — |
| `maintenance` | Maintenance / breakdown | all | yes | SOP-ENG-004 | `workDone`, `rootCause`, `parts`, `serviceReportRef`, … | — |
| `steriliser_cycle` | Sterilisation cycle | equip | yes | SOP-STR-004 | `cycleId`, `programme`, `load`, `indicators`, … | — |
| `steriliser_test` | Steriliser test | equip | yes | SOP-STR-005 | `test`, `testPackLot`, … | — |
| `glove_integrity` | Glove integrity | equip | no | SOP-STR-011 | `port`, `method`, … | — |
| `pressure_reading` | Pressure reading | area | no | SOP-STR-014 | one value per `pressurePoints[]` | — |
| `room_move` | Move to another room | equip/instr | no | SOP-PRD-001 | destination room | — |

Types marked "—" aren't offered in the app yet because they need product, batch or engineering fields.

**Permission → type:** `logbook.entry.record_general` → general_log/room_move, `record_cleaning` → cleaning types, `record_calibration` → calibration, `record_requalification` → requalification, `record_use` → use, `record_maintenance` → maintenance, `record_sterile` → steriliser_cycle, `record_steriliser_test` → steriliser_test, `entry.verify` → verify, `entry.correct_others` → correct.

### 3.7 Error codes

| code | Meaning | App behaviour |
|---|---|---|
| `late_reason_required` | Activity time is in the past beyond the allowed window | Shows a "Reason for late entry" field |
| `wrong_credentials` | Password not accepted at `/sign` | "Sign in again" |
| `not_allowed` | The user's role can't record/sign this type | Shows the message |
| `content_changed` | Body differs from what was signed | Rebuilds and re-signs |
| HTTP 409 + message | Business rule (e.g. "Equipment use needs product and batch") | Shows the message as-is |

---

## 4. Sarvam AI (C)

Only the Logbook API calls Sarvam. The app never does.

```http
POST https://api.sarvam.ai/speech-to-text-translate
api-subscription-key: <from server config>
Content-Type: multipart/form-data

file  = <audio>
model = saaras:v2.5
```

```json
200 { "transcript": "English text…", "language_code": "hi-IN" }
```

It auto-detects the spoken language and returns English text.

---

## 5. End-to-end app flows

### Sign in

```
Login screen (username, password)
  → POST {A}/login                    → JWT (kept in memory)
  → hidden WebView: Medhanta SSO      → session cookie
  → GET  {B}/api/session              → me
  → credentials saved (encrypted)     → Equipment list
```

On app restart, the Splash screen reads the saved credentials, checks `{B}/api/session`, and silently re-issues the JWT.

### Find equipment

- **List:** `GET {B}/api/equipment` + `/api/equipment/status`, with on-device search and kind filter.
- **QR:** scan → `…/e/<token>` → match `qrUrl` in the list (or `GET {A}/qr/<token>`).

### Typed log

```
Detail → New log → choose activity (default General log) → type remarks → Save log
  → {B} POST entries (check:true)
  → hidden /sign → proof
  → {B} POST entries (signature.proof)
  → "Log saved" page → View logbook
```

### Voice log

```
Detail → Voice log → tap mic (timer) → tap stop
  → POST {A}/voice/transcribe (WAV, Bearer JWT) → English text (editable; typing also allowed)
  → Save log → same check → sign → commit as above
```

---

## 6. Server deployment & configuration

### File layout (Hostinger)

```
~/logbook_config.php          ← secrets + settings (outside web root)
~/logbook_app/                ← PHP classes and endpoints (outside web root)
   bootstrap.php, tunnel.php, Db.php, Scrypt.php, Jwt.php, Throttle.php,
   Auth.php, Equipment.php, Sarvam.php, http.php, endpoints/*.php
~/logbook_runtime/            ← tunnel socket, throttle files (auto-created)
public_html/lb/api/
   index.php                  ← front controller (router)
   .htaccess                  ← rewrites /lb/api/* → index.php?_route=*
```

### Config keys (`~/logbook_config.php`)

| Key | Purpose |
|---|---|
| `ssh.host / port / user / password` | SSH jump to the DB server (port 22) |
| `db.remote_host` | Must be the literal `127.0.0.1` (the SSH server only permits `127.0.0.1:5432`) |
| `db.remote_port / name / user / password` | `identity` DB, read-only user |
| `logbook_db.*` | `logbook` DB, read-only user |
| `jwt.secret` | Long random string (≥ 32 bytes). Rotating it invalidates all tokens. |
| `jwt.issuer / ttl` | `logbook-api`, 43200 s |
| `throttle.*` | Login attempt limits |
| `medhanta.base` | Medhanta LEAD base URL |
| `sarvam.key / endpoint / model` | Sarvam API key, `https://api.sarvam.ai/speech-to-text-translate`, `saaras:v2.5` |
| `debug` | `false` in production |

### Database connection

Port 5432 isn't reachable from Hostinger, so PHP opens an SSH tunnel:
`ssh -f -N -M -S <ctl.sock> -L <unix socket>:127.0.0.1:5432 user@187.126.126.5`

The control socket lets later requests reuse the same tunnel (`ssh -O check`). If a connection fails, the tunnel is rebuilt once automatically. Each DB session is set to read-only.

---

## 7. Security notes

- DB credentials, the JWT secret and the Sarvam key exist only in `~/logbook_config.php`. They aren't in `public_html`, the app, or the git repo.
- All SQL uses prepared statements. The DB user is read-only, and the API never writes to the database.
- Password hashes are never returned, and login errors don't reveal whether a username exists.
- Logins are throttled per username + IP.
- The app keeps the JWT in memory only. Credentials for background signing are in Android `EncryptedSharedPreferences` (AES-256) and wiped on logout.
- The release APK is signed with `medhanta-release.jks` (alias `medhanta`). Add `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD` and `KEY_ALIAS` as GitHub Actions secrets so every build uses the same key. Keep the `.jks` backed up: without it, the app can't be updated in place.
- Rotate the Sarvam key if it has been shared in chat or email.

---

## 8. Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `server_error` / PDO `08006` | SSH tunnel stale; it self-heals on retry. Check SSH credentials. |
| "administratively prohibited" | `db.remote_host` isn't `127.0.0.1` |
| `401 invalid_token` | JWT expired (12 h) or `jwt.secret` changed. Sign in again. |
| `502 sarvam_failed` | Sarvam key missing or invalid in config, or quota exceeded |
| Voice "session not valid" | Old `voice_transcribe.php` on the server; deploy the JWT version |
| Save shows "Equipment use needs product/batch" | That type needs product fields; use General log |
| Entry saved but Details shows "—" | App older than v1.2; update the app |
| Android "App not installed" on update | APK signed with a different key; uninstall first, or set the signing secrets |

### Postman

Import `postman/Logbook-API.postman_collection.json`. Set `base_url` = `https://taxizee.com/lb/api`. Running **Login** stores `{{token}}` for the other requests.
