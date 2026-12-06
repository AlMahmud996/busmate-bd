package com.busmate.user.token;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class TokenConfigTests {

    @Autowired
    private JwtProperties properties;

    @Autowired
    private SigningKey signingKey;

    @Test
    void readsTheSettingsFromApplicationProperties() {
        assertThat(properties.issuer()).isEqualTo("busmate-bd");
        assertThat(properties.accessTokenTtl()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void testsRunWithAThrowAwayKey() {
        assertThat(properties.ephemeralKey()).isTrue();
        assertThat(signingKey.keyId()).isEqualTo(SigningKeyLoader.thumbprint(signingKey.publicKey()));
    }
}
