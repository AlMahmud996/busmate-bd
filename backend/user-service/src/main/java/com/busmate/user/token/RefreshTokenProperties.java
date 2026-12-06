package com.busmate.user.token;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings under "busmate.refresh-token" (docs/api/user-service.md, section 2). */
@ConfigurationProperties(prefix = "busmate.refresh-token")
public record RefreshTokenProperties(@DefaultValue("7d") Duration ttl) {
}
