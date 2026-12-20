# ADR 0001: Internal endpoints are open at service level in v1

Status: accepted
Date recorded: 2026-12-20

## Context

Trip Service has to ask User Service whether a driver belongs to an operator
before it assigns the driver to a trip. User Service offers this as
`GET /internal/v1/drivers/{id}/validate?operator_user_id=...`. The first
version has no API gateway, and the services have no credentials to call each
other.

The endpoint answers only `{"valid":true}` or `{"valid":false}`. It returns no
name, phone or other personal data.

## Decision

In User Service, `/internal/**` and `/actuator/health` need no token in v1.
Everything under `/api/v1/users/drivers/**` still needs the role OPERATOR, and
every other path needs a valid access token.

## Consequences

- Anyone who can reach port 8081 can call the internal endpoint. To learn
  anything they must guess two UUIDs, and the answer is only yes or no.
- The endpoint cannot list drivers or read personal data. That is why this is
  acceptable while everything runs on one machine.
- It must not be exposed to the internet as it is.
- [REC] In version 2 the gateway should not route `/internal/**`, and the
  services should authenticate each other, with a service token or mTLS.
  Neither is decided.
