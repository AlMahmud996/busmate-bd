# ADR 0005: BCrypt with cost 12 for passwords

Status: accepted
Date recorded: 2026-12-20

## Context

Passwords need a slow hash. The choice was BCrypt or Argon2id (UC-1 in the
contract). BCrypt ships with Spring Security, so it needs no extra library.

## Decision

Passwords are hashed with BCrypt at cost 12.

- A password is at most 72 bytes, because BCrypt ignores everything after
  that. A longer one at login is treated as a wrong password (UC-13).
- Login always runs exactly one BCrypt check. For an unknown account it checks
  against a dummy hash, so the answer takes about as long as for a wrong
  password and does not show which accounts exist.
- The password is never logged and never returned.

## Consequences

- Every register and every login costs one BCrypt run at cost 12. The time per
  hash on the development machine is not measured yet. [REC] Measure it once
  and write the number here.
- A hash stores its own cost, so raising the cost later only changes new
  hashes. Whether old hashes are rehashed at login is not decided.
- [REC] When the cost changes, change the dummy hash with it, or the timing of
  unknown accounts will differ from the rest.
- Argon2id is not used in v1. It is a candidate if the project ever needs it.
