# ADR 0006: The unique constraints are the only duplicate check

Status: accepted
Date recorded: 2026-12-20

## Context

Register must refuse a phone or email that is already used. A query for the
phone or email before the insert looks correct, but two requests that arrive
together can both pass it. Only the database can decide who comes first.

## Decision

Register does not look for an existing account first. It inserts, and the
unique constraints on phone and email decide. A unique violation in the cause
chain of the exception (SQLState 23505, in `UniqueViolations`) becomes
409 `ACCOUNT_EXISTS`. This also holds when two requests race.
`RegisterConcurrencyTests` covers it with real commits.

## Consequences

- There is no gap between a check and an insert. One request wins, and the
  other gets the 409.
- After a unique violation PostgreSQL refuses further statements in the same
  transaction. A test that expects a violation therefore does one failing
  insert and nothing after it.
- The database error message contains the phone or the email. That is why the
  JDBC error log is switched off (ADR 0007).
