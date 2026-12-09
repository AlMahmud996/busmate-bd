package com.busmate.user.auth;

/**
 * The answer to a refresh (docs/api/user-service.md, section 4): a new access token.
 * The new refresh token travels in the cookie, never in the body.
 */
public record RefreshResponse(String accessToken, long expiresIn) {

    static RefreshResponse from(AuthService.RefreshResult result) {
        return new RefreshResponse(result.accessToken().value(), result.accessToken().expiresInSeconds());
    }

    /** Prints no token, so it cannot reach a log line through this object. */
    @Override
    public String toString() {
        return "RefreshResponse[expiresIn=" + expiresIn + "]";
    }
}
