package com.busmate.user.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings under "busmate.refresh-cookie". The cookie is Secure by default. Chrome and
 * Firefox accept a Secure cookie from http://localhost, Safari does not: for Safari
 * during development set busmate.refresh-cookie.secure=false.
 */
@ConfigurationProperties(prefix = "busmate.refresh-cookie")
public record RefreshCookieProperties(@DefaultValue("true") boolean secure) {
}
