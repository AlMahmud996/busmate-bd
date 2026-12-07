package com.busmate.user.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings under "busmate.cors". Until there is a gateway, the browser apps call this
 * service directly, so it has to name the origins it accepts. A credentialed request
 * cannot use "*", so every origin is listed in full.
 */
@ConfigurationProperties(prefix = "busmate.cors")
public record CorsProperties(@DefaultValue("http://localhost:5173") List<String> allowedOrigins) {
}
