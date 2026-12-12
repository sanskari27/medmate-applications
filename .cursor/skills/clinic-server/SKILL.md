---
name: clinic-server
description: >-
  Guides the clinic_server identity module, doctorconsole, and bruno/clinic-server.
  Use when editing apps/clinic_server, apps/doctorconsole, or bruno/clinic-server,
  or when the user mentions clinic accounts, clinic OTP, clinic PIN, or clinic JWT.
  Clinic is a different app from pharmacy. Do not read or follow pharmacy unless
  the user specifically says to.
---

# clinic_server

Clinic is a different app from pharmacy and the agent must not read or follow pharmacy unless the user specifically says to. Do not open `apps/pharmacy_server`, `bruno/pharmacy-server`, or `.cursor/skills/medmate-server` for clinic work.

Java 21, Spring Boot 3.5, one deployable at `apps/clinic_server`. Package `in.medmate.clinic_server`. Port 8081. Database `clinic_server` on the local Postgres `127.0.0.1:5433`. Identity is the package `in.medmate.clinic_server.identity`. Do not add a Maven module. Clinic access and switching are a later module. Do not add clinic tables until a later request.

## Accounts

Account type `admin` is a platform operator. Insert it by hand. It has no role and no master. The product has no create-admin route.

Account type `user` has one role: `master`, `admin`, `reception`, `nurse`, `lab`, or `accounts`.

Registration creates `user` role `master`. `master_id` is that account's own id. A master creates the other five roles under their own id. There is no request field for a different master. `user:admin` is staff under a master, not the platform admin.

```sql
INSERT INTO account (id, phone, email, display_name, account_type, role, master_id, disabled, created_at)
VALUES ('00000000-0000-0000-0000-000000000001', '+919876543210', 'admin@example.com', 'Platform admin', 'admin', NULL, NULL, FALSE, now());
```

## Auth

Login is OTP, or PIN when `pin_credential` exists. OTP stays available after a PIN is set. The signed-in account sets their own PIN. SMS is Telinfy at `https://hub.telinfy.com/unified/developer/api/v1` (`TelinfySmsSender`). A blank API key uses `RecordingSmsSender`.

Bearer access token lasts 180 seconds. Refresh token lasts 1800 seconds and is stored as a SHA-256 hash. Refresh revokes the old row and returns a new pair. Sign-out revokes the row.

Doctorconsole calls `POST /auth/refresh` once when the problem `code` is `access_token_expired`, saves both tokens, and retries the original request once. A failed refresh clears the session.

## HTTP

JSON objects only. Phone on the wire is E.164. Requests may send E.164 or a 10-digit Indian mobile. Unknown request properties are rejected.

Account fields, always present: `id`, `accountType`, `role`, `phone`, `email`, `displayName`, `masterId`, `pinConfigured`. `role` and `masterId` are JSON `null` for a platform admin.

Session fields: `accessToken`, `tokenType` (`Bearer`), `expiresIn` (180), `refreshToken`, `refreshExpiresIn` (1800), `account`.

OTP send fields: `phone`, `purpose`, `expiresIn`, `pinConfigured`.

Sign-out fields: `accountId`, `revoked` (`true`).

`GET /` returns `{ "name": "clinic-server" }`.

Routes:

- `POST /auth/signup/otp` `{ displayName, email, phone }`
- `POST /auth/signup/verify` `{ phone, code }` returns a session and creates the master
- `POST /auth/login/otp` `{ phone }`
- `POST /auth/login/verify` `{ phone, code }`
- `POST /auth/login/pin` `{ phone, pin }`
- `POST /auth/pin` Bearer `{ pin }` returns the account
- `POST /auth/refresh` `{ refreshToken }`
- `POST /auth/sign-out` `{ refreshToken }`
- `POST /users` Bearer `{ displayName, email, phone, role }` returns 201 and the account. Caller is `user:master`. `role` is `admin`, `reception`, `nurse`, `lab`, or `accounts`.

Errors are one problem document: `type`, `title`, `status`, `detail`, `code`, `requestId`. Validation adds `fields` of `{ name, detail }`. Branch on `code`. The sentence a person reads is `detail` (and each field `detail`). Name what failed and what to do. Never use a generic sentence such as "Request failed", "Something went wrong", or "Unexpected error". A 500 detail stays a fixed sentence; log the exception with the request id.

Codes: `validation_failed`, `phone_invalid`, `role_not_allowed` (400); `unauthorized`, `access_token_expired`, `otp_not_accepted`, `otp_expired`, `otp_too_many_attempts`, `pin_not_accepted`, `refresh_token_rejected` (401); `forbidden` (403); `account_not_found` (404); `phone_taken`, `email_taken`, `pin_not_configured` (409); `otp_unavailable` (503); `unexpected_error` (500).

Later clinic routes use this Account, Session, and problem document.

## Tests and Bruno

Rules that do not need Spring are JUnit. HTTP and database tests are `*IT` on Failsafe. JaCoCo line coverage of `in.medmate.clinic_server.identity` is 100% on `mvn verify`.

Bruno collection: `bruno/clinic-server/`. Environment `local` uses `http://127.0.0.1:8081`.

From `apps/clinic_server`: `mvn -B spotless:check`, `mvn -B -DskipTests compile`, `mvn -B test`, `mvn -B verify`.
