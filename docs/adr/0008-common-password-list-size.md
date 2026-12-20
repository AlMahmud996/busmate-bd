# ADR 0008: The list of common passwords starts with 305 entries

Status: accepted
Date recorded: 2026-12-20

## Context

A new password must not be on a list of very common passwords (UC-4 in the
contract). It must also differ from the phone and the email of the account.
UC-4 describes the list as a few thousand entries. The file in the repository,
`common-passwords.txt`, has 305.

## Decision

v1 starts with the 305 entries and grows the list later if it is needed. The
check is a lookup in a built-in list. There is no call to an outside service.

## Consequences

- The check is weaker than UC-4 says. A password that is common but not on the
  list is accepted, as long as it meets the length rule (at least 8
  characters, at most 72 bytes).
- The contract and the code disagree about the size until UC-4 is corrected.
  [REC] Change UC-4 to say 305 entries, or grow the list to match it. Either
  closes the gap.
- Growing the list is a change to one file. It needs no code change.
