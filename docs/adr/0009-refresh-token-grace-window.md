# ADR 0009: Grace window for a refresh token that was rotated a moment ago

Status: accepted
Date recorded: 2026-12-21

## Context

ADR 0002 treats a revoked refresh token that comes back as theft. In the
passenger app this fired without any thief. A refresh rotates the token on the
server, and the answer carries the new cookie. If the page is reloaded while the
request is running, the browser cancels the request and never receives the new
cookie. It still holds the old token, presents it on the next load, and the
service revokes the whole session.

This was seen by hand, when the page was reloaded many times, and reproduced in
a browser test against a mock of the service: two reloads about 120 to 150 ms
apart were enough. Two tabs that load at the same moment can do the same.

## Decision

- The service records why a token was revoked: `ROTATED`, `LOGOUT`,
  `PASSWORD_CHANGED`, `DISABLED` or `THEFT`. The reason is in the new column
  `refresh_tokens.revoke_reason` (migration V2). Rows revoked before the column
  existed have no reason.
- A token that was revoked by rotation less than 10 seconds ago, and has not
  expired, is not theft when it comes back. The service issues a new token for
  the same user, answers 200 and revokes nothing. The window is the property
  `busmate.refresh-token.grace-window`. The default is 10s, and 0s switches it off.
- Every other revoked token that comes back is theft, as before: one revoked by
  logout, a password change, a disabled account or an earlier theft, one revoked
  without a recorded reason, and a rotated token after the window.
- Two requests that present the same token at the same time follow the same
  rule. The one that loses the race reads the reason the winner wrote from the
  database.

## Consequences

- A quick reload no longer ends the session. This is the case that was
  reproduced with two reloads 120 ms apart.
- A thief who replays a stolen token within 10 seconds of the owner's refresh
  also gets a session. That is the price of the window. A shorter window lowers
  it, and makes the reload case fail more often.
- Nothing limits how many times a token can be replayed inside the window.
  [REC] If that matters later, count the retries in the row and allow only one.
- The retry does not revoke the token that the first refresh issued. It stays
  valid until it expires or is revoked. Several valid tokens per user are normal
  anyway (UC-14).
- The update queries of the refresh token repository are `@Transactional`
  themselves, so they do not depend on the transaction of the caller (ADR 0004).
- `RefreshTheftTests` sets the window to 0s and so tests the plain rule of
  ADR 0002. `RefreshGraceWindowTests` and `RefreshTokenServiceTests` cover the
  window.
