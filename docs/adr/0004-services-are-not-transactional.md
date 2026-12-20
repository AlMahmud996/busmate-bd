# ADR 0004: Service classes are not @Transactional

Status: accepted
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

The service classes carry no `@Transactional`. Each repository call runs in its
own transaction. Where one step must be safe against a race, it is one
statement: `revokeIfActive` is a conditional update that returns 1 when it
revoked the token and 0 when someone else did.

## Consequences

- A failure between two steps leaves the first one done. Password change is the
  example: it saves the password and revokes the tokens in two steps.
- Every new service method has to be checked against this. Do not copy a
  `@Transactional` habit from other projects.
- Tests follow the same rule. Most use `@Transactional` with a rollback at the
  end. A test that must see real commits (the theft rule, the register race)
  is not `@Transactional` and deletes what it created.
