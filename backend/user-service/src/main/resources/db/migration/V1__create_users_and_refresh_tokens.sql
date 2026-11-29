-- User Service, version 1: accounts and refresh tokens (diagram 05 section 5.1).

CREATE TABLE users (
    id                  uuid         PRIMARY KEY,
    role                varchar(20)  NOT NULL,
    full_name           varchar(100) NOT NULL,
    phone               varchar(20),
    email               varchar(254),
    password_hash       varchar(100) NOT NULL,
    created_by_user_id  uuid         REFERENCES users (id),
    status              varchar(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at          timestamptz  NOT NULL DEFAULT now(),
    updated_at          timestamptz  NOT NULL DEFAULT now(),

    CONSTRAINT uq_users_phone UNIQUE (phone),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('PASSENGER', 'OPERATOR', 'DRIVER')),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED')),
    CONSTRAINT ck_users_contact CHECK (phone IS NOT NULL OR email IS NOT NULL),
    CONSTRAINT ck_users_phone_format CHECK (phone ~ '^\+8801[3-9][0-9]{8}$'),
    CONSTRAINT ck_users_email_lower CHECK (email = lower(email)),
    CONSTRAINT ck_users_driver_creator CHECK (
        (role = 'DRIVER' AND created_by_user_id IS NOT NULL)
        OR (role <> 'DRIVER' AND created_by_user_id IS NULL)
    )
);

CREATE INDEX idx_users_created_by ON users (created_by_user_id);

CREATE TABLE refresh_tokens (
    id          uuid        PRIMARY KEY,
    user_id     uuid        NOT NULL REFERENCES users (id),
    token_hash  bytea       NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    expires_at  timestamptz NOT NULL,
    revoked_at  timestamptz,

    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT ck_refresh_tokens_hash_length CHECK (octet_length(token_hash) = 32),
    CONSTRAINT ck_refresh_tokens_expiry CHECK (expires_at > created_at)
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
