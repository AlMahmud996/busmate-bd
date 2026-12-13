package com.busmate.user.profile;

/** The body of POST /api/v1/users/me/password (docs/api/user-service.md, section 4). */
public record ChangePasswordRequest(String currentPassword, String newPassword) {

    /** Prints nothing, so a password cannot reach a log line through this object. */
    @Override
    public String toString() {
        return "ChangePasswordRequest[]";
    }
}
