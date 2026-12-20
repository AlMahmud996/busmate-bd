# ADR 0002: Refresh token theft rule, and the missing revoke reason

Status: accepted
Date recorded: 2026-12-20

## Context

Refresh tokens rotate. Each token is used once: refreshing revokes it and
issues the next one. If a token that was already used comes back, either the
user or a thief holds a stale copy, and the service cannot tell which.

The refresh token table keeps the time of revocation (`revoked_at`) and no
reason for it.

## Decision

A token that is already revoked counts as stolen. The service revokes every
refresh token of that user and answers 401 `REFRESH_INVALID`. The revocation
is committed even though the call fails, which is one reason the services are
not `@Transactional` (ADR 0004). A disabled account loses all its tokens and
also gets 401 `REFRESH_INVALID`. The service logs a warning when the rule
fires. `RefreshTheftTests` covers it with real commits.

The rule stays as it is in v1.

## Consequences

- The service cannot tell a token revoked by rotation from one revoked by
  logout, by a password change or by disabling a driver. All of them look like
  reuse.
- An old cookie that comes back after a logout or a password change therefore
  revokes the current sessions too, on every device. The user has to log in
  again. Nothing is lost beyond that.
- A stale browser tab can trigger this. It is a nuisance, not a security
  problem.
- [REC] A later migration adds a `revoke_reason` column (rotated, logout,
  password changed, disabled), and only a reused rotated token counts as theft.
  Not decided, and not needed for v1.
