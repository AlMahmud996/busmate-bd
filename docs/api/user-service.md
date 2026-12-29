# User Service API contract

Status: APPROVED on 2026-11-23. Based on SRS v0.5, diagrams 05 v2 and 10, and the API conventions (docs/api/conventions.md).

Legend: [SRS] is a confirmed requirement. [REC] is a recommendation, not in the SRS. Decisions are in section 9.

## 1. Scope

User Service owns accounts, login, tokens and driver accounts [SRS FR-P1, FR-O9, FR-D1]. It uses two tables, `users` and `refresh_tokens` (diagram 05 section 5.1). It calls no other service. Trip Service calls it once, to check a driver (section 6).

Operator accounts are created by a seed script, not by an endpoint [SRS section 2].

## 2. Tokens

| Token | Form | Lifetime | Where it lives |
|---|---|---|---|
| Access token | JWT, RS256, claims as in the conventions (section 4) | 15 minutes | In the JavaScript memory of the app. Never in local storage. |
| Refresh token | 256 random bits, base64url, opaque | 7 days [REC] | In an `HttpOnly`, `Secure`, `SameSite=Strict` cookie named `refresh_token`, path `/api/v1/auth`. Stored in the database only as a SHA-256 hash. |

Rules:

- Refresh tokens rotate. Each refresh revokes the old one and issues a new one.
- If a revoked refresh token is presented again, it is treated as a theft. All refresh tokens of that user are revoked, and the caller gets 401. The one exception is a token that was rotated less than 10 seconds ago (the grace window, UC-29): it gets a new token and nothing is revoked. This covers a page that was reloaded while the first refresh was running.
- Logging out revokes that refresh token. Changing the password revokes all of them.
- Signing keys carry a `kid`. The JWKS endpoint can publish two keys at once, so a key can be replaced without logging everybody out.
- On localhost the browser sends the cookie across ports. In production the apps and the gateway need to share a site for `SameSite=Strict` to work.

## 3. Endpoints

All paths start with `/api/v1`. "Public" means no access token.

| Method and path | Who | Purpose | Success |
|---|---|---|---|
| `POST /auth/register` | Public | Create a passenger account [SRS FR-P1] | 201 |
| `POST /auth/login` | Public | Get an access token and a refresh cookie | 200 |
| `POST /auth/refresh` | Public, needs the cookie | Rotate the refresh token, get a new access token | 200 |
| `POST /auth/logout` | Public, needs the cookie | Revoke the refresh token | 204 |
| `GET /auth/jwks.json` | Public | The public keys that verify access tokens | 200 |
| `GET /users/me` | Any logged-in user | Own profile | 200 |
| `PATCH /users/me` | Any logged-in user | Change the name | 200 |
| `POST /users/me/password` | Any logged-in user | Change the password | 204 |
| `POST /users/drivers` | Operator | Create a driver account [SRS FR-O9] | 201 |
| `GET /users/drivers` | Operator | List own drivers | 200 |
| `PATCH /users/drivers/{id}` | Operator | Change a driver's name or status | 200 |

Internal, not reachable through the gateway: `GET /internal/v1/drivers/{id}/validate` (section 6).

## 4. Details

### POST /auth/register

Request:

```json
{
  "full_name": "Rahim Uddin",
  "phone": "01712345678",
  "email": "rahim@example.com",
  "password": "a long passphrase"
}
```

At least one of `phone` and `email` is required [SRS FR-P1]. The role is always PASSENGER. The caller cannot choose it. A phone or email that is empty or only spaces counts as not given (UC-10). When neither is given, the 422 lists the problem on both fields (UC-11). A missing phone or email is `null` in the response, and `created_at` has whole seconds (UC-17).

Response 201:

```json
{
  "id": "2f6b1c0e-5a3d-4e0b-9c1a-7d8e4f1b2a33",
  "role": "PASSENGER",
  "full_name": "Rahim Uddin",
  "phone": "+8801712345678",
  "email": "rahim@example.com",
  "status": "ACTIVE",
  "created_at": "2026-11-23T10:15:30Z"
}
```

Errors: 422 `VALIDATION_FAILED`, 409 `ACCOUNT_EXISTS` (the phone or the email is already used). One 422 lists every field problem, in field order. The unique constraints on phone and email are the only duplicate check, also when two requests race. No tokens are returned. The app calls login next (UC-2).

### POST /auth/login

Request:

```json
{ "identifier": "01712345678", "password": "a long passphrase" }
```

`identifier` is a phone number or an email. A missing or empty identifier or password gives 422. Response 200, plus a `Set-Cookie` header for the refresh token (`HttpOnly`, `SameSite=Strict`, path `/api/v1/auth`, 7 days, `Secure` by default, UC-15). A new login keeps older refresh tokens valid, so a user can be logged in on several devices (UC-14):

```json
{
  "access_token": "eyJhbGciOi...",
  "token_type": "Bearer",
  "expires_in": 900,
  "user": { "id": "2f6b1c0e-5a3d-4e0b-9c1a-7d8e4f1b2a33", "role": "PASSENGER", "full_name": "Rahim Uddin" }
}
```

Errors: 401 `INVALID_CREDENTIALS`. It is the same answer for an unknown identifier, a wrong password and a disabled account, so the response does not tell anyone which accounts exist. A password over 72 bytes is just a wrong password (UC-13). 429 `RATE_LIMITED` from the gateway.

### POST /auth/refresh

No body. The cookie carries the token. Response 200 with a new `access_token` and `expires_in`, and a new cookie. Errors: 401 `REFRESH_INVALID` (missing, expired, revoked or reused). A failed refresh does not clear the cookie (UC-16). The response has no user object, so the app reads `GET /users/me`. A token that was rotated less than 10 seconds ago and comes back is not theft: it is answered like a first use, with a new token (UC-29).

### POST /auth/logout

No body. Response 204. It always succeeds, even if the cookie is missing, and it clears the cookie.

### GET /auth/jwks.json

Standard JWKS with `kid`, `kty`, `alg`, `use`, `n`, `e` for each active key. The gateway and the services cache it and re-fetch it when they meet an unknown `kid`. The response is `application/json` with `Cache-Control: public, max-age=300`, so it may be cached for 5 minutes (UC-20).

### GET /users/me and PATCH /users/me

Response is the same shape as the register response. `PATCH` accepts `{ "full_name": "..." }`. `full_name` is required, and other fields are ignored (UC-22). Phone and email cannot be changed in v1, because there is no way to verify a new one (UC-5).

### POST /users/me/password

```json
{ "current_password": "...", "new_password": "..." }
```

Response 204. Revokes all refresh tokens of the user. The current access token keeps working until it expires. Errors: 401 `INVALID_CREDENTIALS` if the current password is wrong, 422 for a weak new one. The checks run in this order: required fields (422), current password (401), rules for the new password (422, field `new_password`). A new password equal to the current one is accepted (UC-23).

### POST /users/drivers (operator)

```json
{ "full_name": "Karim Mia", "phone": "01812345678", "password": "initial password" }
```

Creates a DRIVER account with `created_by_user_id` set to the calling operator. Response 201 with the driver (id, role, full_name, phone, status, created_at). The operator gives the initial password to the driver. Errors: 403 `FORBIDDEN` for non-operators, 409 `ACCOUNT_EXISTS`, 422.

### GET /users/drivers (operator)

A page of the operator's own drivers, as in the conventions. Query: `page`, `size`, optional `status`. Defaults: page 0, size 20, newest first. A page or size out of range gives 422 on that field, and a non-numeric value gives 400 (UC-24).

### PATCH /users/drivers/{id} (operator)

```json
{ "full_name": "Karim Mia", "status": "DISABLED" }
```

Both fields are optional. `{}` gives 200 and changes nothing. Setting `"status": "DISABLED"` always revokes the driver's refresh tokens (UC-25). A driver that does not belong to the caller and a driver that does not exist give the same 404 (UC-26). A malformed id gives 400 `MALFORMED_REQUEST` (UC-27).

## 5. Validation rules

| Field | Rule |
|---|---|
| `full_name` | 2 to 100 characters, trimmed. |
| `phone` | A Bangladesh mobile number: `01XXXXXXXXX` (11 digits, second part 3 to 9), or `+8801XXXXXXXXX`, or `8801XXXXXXXXX`. Stored as `+8801XXXXXXXXX`. Spaces and dashes are ignored, so `01712-345 678` is accepted (UC-28). |
| `email` | Looks like `name@domain.tld`, with no spaces. Lower-cased, at most 254 characters (UC-12). |
| `password` | At least 8 characters and at most 72 bytes in UTF-8. No composition rules, but it must not be the phone, the email or a very common password (UC-4). The limit of 72 bytes is a BCrypt limit. Most characters use 1 byte, a Bengali letter uses 3. |
| `status` | `ACTIVE` or `DISABLED`. |

## 6. Internal endpoint for Trip Service

`GET /internal/v1/drivers/{driver_id}/validate?operator_user_id={operator_user_id}`

Called by Trip Service when an operator assigns a driver to a trip (diagram 10, Q6 from diagram 05). The call has a 1 second timeout and no retry.

```json
{ "valid": true }
```

`valid` is true only if the user exists, has the role DRIVER, is ACTIVE, and was created by that operator. Otherwise `{ "valid": false }`. It never returns a name or any personal data.

## 7. Security notes

- Passwords are hashed with BCrypt at cost 12 (UC-1). The password is never logged and never returned.
- Login answers take about the same time for an unknown account as for a wrong password, so timing does not reveal which accounts exist.
- A user who is DISABLED cannot log in or refresh. Existing access tokens work until they expire, at most 15 minutes.
- Register and login are rate limited at the gateway [conventions section 8].
- The seed script creates operator accounts with a generated password that is printed once and must be changed.
- CORS allows the origins in `busmate.cors.allowed-origins` (UC-19).
- Hibernate's JDBC error log is off, because it prints the phone or email of a duplicate (UC-21).
- `/api/v1/auth/**` ignores an `Authorization` header. Any other unknown path needs a token (UC-18).

## 8. Errors specific to this service

| Code | Status | When |
|---|---|---|
| `ACCOUNT_EXISTS` | 409 | The phone or the email is already registered. |
| `INVALID_CREDENTIALS` | 401 | Login failed, or the current password is wrong. |
| `REFRESH_INVALID` | 401 | The refresh token is missing, expired, revoked or reused. |

Registering shows that an account exists. That is a known trade-off, because a passenger needs to be told why registration failed (UC-3).

## 9. Decisions taken on 2026-11-23, all accepted as recommended

| ID | Question | Decision |
|---|---|---|
| UC-1 | Password hashing: BCrypt or Argon2id? | BCrypt cost 12. It is in Spring Security with no extra library. Argon2id needs a Bouncy Castle dependency. |
| UC-2 | Does register log the user in? | No. Register returns the user, then the app calls login. It keeps each endpoint simple. |
| UC-3 | Tell a registering user that the phone or email exists (409)? | Yes. The alternative hides it but leaves the user confused. Login stays generic. |
| UC-4 | Check new passwords against a list of common passwords? | Yes, a small built-in list of the most common few thousand. |
| UC-5 | Can phone or email be changed? | Not in v1. There is no verification by SMS or email. |
| UC-6 | Refresh token in a cookie, or in the response body? | Cookie, `HttpOnly`, so a script cannot steal it. |
| UC-7 | Refresh token lifetime. | 7 days, rotating, with theft detection as in section 2. |
| UC-8 | Does a driver have to change the initial password? | Not enforced in v1. Mention it in the driver app later. |
| UC-9 | Lock an account after repeated failed logins? | No lock in v1. The gateway rate limit slows guessing. A lock would let someone block a victim's account on purpose. |

## 10. Decisions taken on 2026-12-17 and 2026-12-20, all accepted

UC-10 to UC-27 were accepted on 2026-12-17, UC-28 on 2026-12-20.

| ID | Question | Decision |
|---|---|---|
| UC-10 | A phone or email that is empty or only spaces? | It counts as not given. |
| UC-11 | Neither phone nor email given? | One 422 lists the problem on both fields, `phone` and `email`. |
| UC-12 | What is a valid email? | Anything that looks like something@domain.tld, without spaces. No stricter check. |
| UC-13 | Login with a missing field, or with a long password? | A missing or empty identifier or password gives 422. Every other failure gives the same 401 `INVALID_CREDENTIALS`. A password over 72 bytes is just a wrong password. |
| UC-14 | Does a new login end older sessions? | No. Older refresh tokens stay valid, so one user can be logged in on several devices. |
| UC-15 | Is the refresh cookie `Secure`? | Yes by default. `busmate.refresh-cookie.secure=false` turns it off for Safari in development. |
| UC-16 | Does a failed refresh clear the cookie? | No. |
| UC-17 | What do responses show for a missing phone or email, and how precise is `created_at`? | A missing phone or email is `null`. `created_at` has whole seconds. |
| UC-18 | `Authorization` header on `/api/v1/auth/**`, and unknown paths? | `/api/v1/auth/**` ignores an `Authorization` header. Any other unknown path needs a token: 401 without one, 404 with one. |
| UC-19 | CORS settings? | Origins come from `busmate.cors.allowed-origins` (default `http://localhost:5173`). Methods GET, POST, PATCH. Headers `Authorization`, `Content-Type`, `X-Correlation-Id`; the browser may also read `X-Correlation-Id`. Credentials are allowed. The preflight answer is cached for 1 hour. |
| UC-20 | May the JWKS be cached? | Yes, for 5 minutes. It is sent as `application/json`. |
| UC-21 | Hibernate JDBC error log? | Switched off. It prints the phone or email of a duplicate (NFR-6). |
| UC-22 | What does `PATCH /users/me` need? | `full_name` is required. Other fields are ignored. |
| UC-23 | Order of checks when the password is changed? | Required fields (422), then the current password (401), then the rules for the new password (422, field `new_password`). A new password equal to the current one is accepted. |
| UC-24 | Paging of the driver list? | Page 0 and size 20 by default, newest first. A page or size out of range gives 422 on that field. A non-numeric value gives 400. |
| UC-25 | `PATCH` on a driver? | `{}` gives 200 and changes nothing. `"status": "DISABLED"` always revokes the driver's refresh tokens. |
| UC-26 | A driver that is not yours, or does not exist? | The same 404 in both cases. |
| UC-27 | A parameter of the wrong type, such as a malformed id? | 400 `MALFORMED_REQUEST`. |
| UC-28 | Spaces and dashes in a phone number? | They are ignored, so `01712-345 678` is accepted. |
| UC-29 | A rotated refresh token comes back a moment later? | Within 10 seconds (`busmate.refresh-token.grace-window`, `0s` switches it off) it is not theft. The service issues a new token, answers 200 and revokes nothing. This covers a lost answer, for example a page reload during the refresh. After the window, or for a token revoked by logout, a password change or a disabled account, it is theft as before. A thief who replays a stolen token inside the window also gets a session (ADR 0009). |
