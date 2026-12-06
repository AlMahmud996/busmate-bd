package com.busmate.user.token;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings under "busmate.jwt" (docs/api/user-service.md, section 2). */
@ConfigurationProperties(prefix = "busmate.jwt")
public record JwtProperties(
        @DefaultValue("busmate-bd") String issuer,
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue("../../keys") String keyDir,
        @DefaultValue("false") boolean ephemeralKey) {
}
