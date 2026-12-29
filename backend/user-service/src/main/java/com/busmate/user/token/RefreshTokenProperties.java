package com.busmate.user.token;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings under "busmate.refresh-token" (docs/api/user-service.md, section 2). A token that
 * was rotated less than graceWindow ago may be used once more without counting as theft
 * (ADR 0009). A window of 0 switches this off.
 */
@ConfigurationProperties(prefix = "busmate.refresh-token")
public record RefreshTokenProperties(
        @DefaultValue("7d") Duration ttl,
        @DefaultValue("10s") Duration graceWindow) {
}
