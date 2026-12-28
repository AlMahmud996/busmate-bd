-- Why a refresh token was revoked. Rows revoked before this column existed keep NULL.
ALTER TABLE refresh_tokens ADD COLUMN revoke_reason varchar(20);

ALTER TABLE refresh_tokens ADD CONSTRAINT ck_refresh_tokens_revoke_reason
    CHECK (revoke_reason IN ('ROTATED', 'LOGOUT', 'PASSWORD_CHANGED', 'DISABLED', 'THEFT'));

ALTER TABLE refresh_tokens ADD CONSTRAINT ck_refresh_tokens_reason_needs_revocation
    CHECK (revoke_reason IS NULL OR revoked_at IS NOT NULL);
