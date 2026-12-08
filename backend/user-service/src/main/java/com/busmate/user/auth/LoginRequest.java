package com.busmate.user.auth;

/**
 * The body of POST /api/v1/auth/login (docs/api/user-service.md, section 4).
 * The identifier is a phone number or an email address.
 */
public record LoginRequest(String identifier, String password) {

    /** Prints nothing, so the password cannot reach a log line through this object. */
    @Override
    public String toString() {
        return "LoginRequest[]";
    }
}
