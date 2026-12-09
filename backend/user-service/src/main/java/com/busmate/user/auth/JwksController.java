package com.busmate.user.auth;

import com.busmate.user.token.Jwks;
import com.busmate.user.token.SigningKey;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public keys that verify access tokens (docs/api/user-service.md, section 3).
 * The gateway and the other services cache them and fetch them again when they meet
 * a token with a kid they do not know.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class JwksController {

    private final Jwks jwks;

    public JwksController(SigningKey signingKey) {
        this.jwks = Jwks.of(signingKey);
    }

    /** Public data that changes only when the key is replaced, so it may be cached for a few minutes. */
    @GetMapping("/jwks.json")
    public ResponseEntity<Jwks> jwks() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(jwks);
    }
}
