package com.busmate.user.token;

import java.nio.file.Path;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class TokenConfig {

    private static final Logger log = LoggerFactory.getLogger(TokenConfig.class);

    /** Fails at startup, with a message that says what to do, when the key files are missing. */
    @Bean
    SigningKey signingKey(JwtProperties properties) {
        if (properties.ephemeralKey()) {
            log.warn("Using a throw-away signing key (busmate.jwt.ephemeral-key=true). "
                    + "Tokens stop working at restart. This is meant for tests only.");
            return SigningKeyLoader.generateEphemeral();
        }
        return SigningKeyLoader.fromPemFiles(Path.of(properties.keyDir()));
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    JwtService jwtService(SigningKey signingKey, JwtProperties properties, Clock clock) {
        return new JwtService(signingKey, properties, clock);
    }
}
