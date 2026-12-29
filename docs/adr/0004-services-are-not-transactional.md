# ADR 0004: Orchestrating services are not @Transactional

Status: accepted, corrected on 2026-12-21
Date recorded: 2026-12-20

## Context

Two things in User Service do not fit one big transaction.

- BCrypt at cost 12 is slow on purpose. A transaction around it would hold a
  database connection while the CPU works.
- When refresh detects a reused token, it revokes every token of the user and
  then answers 401 (ADR 0002). With a transaction around the whole call, the
  exception would roll the revocation back, and the theft rule would do
  nothing.

## Decision

`AuthService`, `ProfileService` and `DriverService` carry no `@Transactional`.
`RefreshTokenService` does, because a rotation reads, revokes and issues as one
unit. Its `rotate` has `noRollbackFor = RefreshTokenException.class`, so the
revocation of a reused token is committed when the call then fails. The two
update queries in `RefreshTokenRepository` are `@Transactional` themselves, so
they also work on an object that was built by hand and has no Spring proxy.
Where one step must be safe against a race, it is one statement: `revokeIfActive`
is a conditional update that returns 1 when it revoked the token and 0 when
someone else did.

## Consequences

- A failure between two steps leaves the first one done. Password change is the
  example: it saves the password and revokes the tokens in two steps.
- Every new service method has to be checked against this. Do not copy a
  `@Transactional` habit from other projects.
- Tests follow the same rule. Most use `@Transactional` with a rollback at the
  end. A test that must see real commits (the theft rule, the register race)
  is not `@Transactional` and deletes what it created.
- A `RefreshTokenService` built with `new` in a test has no proxy and so no
  transaction. Its update queries then failed with "No active transaction", which
  is why they carry the annotation themselves (ADR 0009).
- Correction, 2026-12-21: the first version of this ADR said that no service class
  is `@Transactional` and that every repository call has its own transaction.
  Both statements were wrong. It was written from a summary, before the code of
  `RefreshTokenService` had been read.
