package com.busmate.user.token;

import static org.assertj.core.api.Assertions.assertThat;

import com.busmate.user.domain.Role;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class JwtServiceWiringTests {

    @Autowired
    private JwtService jwtService;

    @Test
    void theBeanIssuesTokensThatItCanVerify() {
        JwtService.AccessToken token = jwtService.issueAccessToken(UUID.randomUUID(), Role.PASSENGER, "Test Passenger");

        assertThat(jwtService.decoder().decode(token.value()).getClaimAsString("role")).isEqualTo("PASSENGER");
        assertThat(token.expiresInSeconds()).isEqualTo(900L);
    }
}
