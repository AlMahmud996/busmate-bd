package com.busmate.user.auth;

/**
 * The body of POST /api/v1/auth/register (docs/api/user-service.md, section 4).
 * There is no role field: a registered account is always a PASSENGER, and a role
 * sent by the caller is ignored.
 */
public record RegisterRequest(String fullName, String phone, String email, String password) {

    /** Prints nothing, so the password cannot reach a log line through this object. */
    @Override
    public String toString() {
        return "RegisterRequest[]";
    }
}
