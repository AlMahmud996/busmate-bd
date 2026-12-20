# ADR 0003: Signing key handling

Status: accepted
Date recorded: 2026-12-20

## Context

User Service signs access tokens with RS256. Other services verify them with
the public key from `GET /api/v1/auth/jwks.json`. The key pair has to exist
before the service starts, and tests must not depend on files.

## Decision

- `scripts/make-keys.sh` writes an RSA 2048 pair into `keys/`, which is
  git-ignored. `scripts/svc.sh` exports `JWT_KEY_DIR` for the service.
- The service reads `jwt-private.pem` and `jwt-public.pem` from that folder.
- The key id (`kid`) is the SHA-256 thumbprint of the public key, as defined in
  RFC 7638. It goes into the token header and into the JWKS.
- The service fails at startup, with a message that says what to do, when a
  file is missing or unreadable, when it is not an RSA key in PEM format, or
  when the public key does not belong to the private key.
- A throw-away key is used only when `busmate.jwt.ephemeral-key=true`. The
  service then generates a pair at startup and logs a warning. The tests use
  this.

## Consequences

- v1 has one key and no rotation. The JWKS holds that one key.
- Replacing the key makes every access token signed with the old one invalid at
  once. They live 15 minutes at most.
- Nothing stops the ephemeral setting in a real environment. Tokens would stop
  working at each restart, and only the warning would show it.
  [REC] Revisit this when the deployment diagram is drawn.
- The private key must never be committed. The folder `keys/` is in
  `.gitignore` for that reason.
