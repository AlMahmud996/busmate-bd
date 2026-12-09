package com.busmate.user.auth;

import com.busmate.user.token.RefreshTokenService.IssuedToken;
import java.time.Clock;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The cookie that carries the refresh token (docs/api/user-service.md, section 2):
 * HttpOnly so a script cannot read it, SameSite=Strict, and a path that sends it only
 * to the auth endpoints.
 */
@Component
@EnableConfigurationProperties(RefreshCookieProperties.class)
public class RefreshCookies {

    public static final String NAME = "refresh_token";
    public static final String PATH = "/api/v1/auth";

    private final RefreshCookieProperties properties;
    private final Clock clock;

    public RefreshCookies(RefreshCookieProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** The cookie for a new token. It lives exactly as long as the token. */
    public ResponseCookie issue(IssuedToken token) {
        Duration lifetime = Duration.between(clock.instant(), token.expiresAt());
        return ResponseCookie.from(NAME, token.value())
                .httpOnly(true)
                .secure(properties.secure())
                .sameSite("Strict")
                .path(PATH)
                .maxAge(lifetime)
                .build();
    }

    /** An expired cookie with the same name, path and flags, which makes the browser delete it. */
    public ResponseCookie clear() {
        return ResponseCookie.from(NAME, "")
                .httpOnly(true)
                .secure(properties.secure())
                .sameSite("Strict")
                .path(PATH)
                .maxAge(Duration.ZERO)
                .build();
    }
}
