package com.busmate.user.token;

/**
 * A refresh token that cannot be used. The reason is for logs and tests; callers
 * answer 401 REFRESH_INVALID for every reason (docs/api/user-service.md, section 8).
 */
public class RefreshTokenException extends RuntimeException {

    public enum Reason { MALFORMED, UNKNOWN, EXPIRED, REUSED }

    private final Reason reason;

    public RefreshTokenException(Reason reason) {
        super("Refresh token rejected: " + reason);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
