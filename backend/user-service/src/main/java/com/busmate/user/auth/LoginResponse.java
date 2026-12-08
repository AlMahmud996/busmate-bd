package com.busmate.user.auth;

import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import java.util.UUID;

/**
 * The answer to a login (docs/api/user-service.md, section 4). The refresh token is
 * not here: it travels only in the cookie. The user part has no phone or email.
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn, UserSummary user) {

    public record UserSummary(UUID id, Role role, String fullName) {
    }

    static LoginResponse from(AuthService.LoginResult result) {
        User user = result.user();
        return new LoginResponse(result.accessToken().value(), "Bearer", result.accessToken().expiresInSeconds(),
                new UserSummary(user.getId(), user.getRole(), user.getFullName()));
    }

    /** Prints no token, so it cannot reach a log line through this object. */
    @Override
    public String toString() {
        return "LoginResponse[expiresIn=" + expiresIn + "]";
    }
}
