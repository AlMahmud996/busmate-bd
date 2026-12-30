# ADR 0010: No rate limiting in v1

Status: accepted
Date recorded: 2026-12-30

## Context

The contracts leave rate limits to the API gateway: login 5 per minute per IP,
creating a hold 10 per minute per user, everything else 120 per minute per user
(conventions section 8, SC-4). The User Service contract uses that limit as the
reason for having no account lock after failed logins (UC-9), and it lists a 429
`RATE_LIMITED` answer for login.

The reduced scope of version 1 has no gateway. The services run on one
development machine and are not reachable from the internet.

## Decision

Version 1 has no rate limiting, neither in a gateway nor inside a service. The
limits of conventions section 8 start with the gateway in version 2.

## Consequences

- Password guessing against `POST /auth/login` is slowed only by BCrypt. One
  login took about 380 ms in a browser on the development machine. That is a
  single measurement, and it includes the network. Every attempt costs one BCrypt
  check, also for an unknown account (ADR 0005). The password rules are the other
  brake: at least 8 characters, and a list of 305 common passwords (ADR 0008).
- UC-9 names the gateway limit as the reason for not locking accounts. That
  reason holds again only in version 2. Until then nothing slows a patient
  guesser. The decision not to lock accounts is unchanged.
- Hoarding seats is limited by BR-30 (one unpaid booking per passenger per trip)
  and by the 5 minute hold. It is not limited by the number of different trips
  a passenger can try, until the gateway limit exists.
- The contracts describe the 429 answer and the gateway limits. In v1 they never
  happen, and the User Service contract does not say so yet.
- Nothing from version 1 may be put on a public address. [REC] Before any public
  deployment, either the gateway with its limits must exist, or User Service gets
  a small limiter on login with Redis counters (Redis is already there). Which of
  the two comes first is not decided.
