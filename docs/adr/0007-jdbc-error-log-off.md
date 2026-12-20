# ADR 0007: Hibernate's JDBC error log is switched off

Status: accepted
Date recorded: 2026-12-20

## Context

When an insert breaks a unique constraint, the database error message contains
the value that clashed. For register that is the phone or the email of the
person. Hibernate writes this message to the log by default. The log would then
hold personal data, which NFR-6 in the SRS does not allow (UC-21 in the
contract).

Register treats this error as normal: it answers 409 `ACCOUNT_EXISTS`
(ADR 0006). So the log line is noise as well.

## Decision

The Hibernate JDBC error log is switched off in the application configuration.

## Consequences

- A real database failure loses that one log line. The exception itself still
  reaches `ApiExceptionHandler`, and the client gets a problem+json answer
  with a correlation id.
- [REC] Check once that the catch-all handler logs unexpected exceptions with
  the correlation id and without request data, so a real database failure
  still leaves a trace.
- Every new service has to switch this log off too, or it will print the same
  values.
