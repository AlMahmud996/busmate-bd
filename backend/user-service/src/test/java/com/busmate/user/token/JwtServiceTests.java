package com.busmate.user.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.busmate.user.domain.Role;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtServiceTests {

    private static final SigningKey KEY = SigningKeyLoader.generateEphemeral();
    private static final UUID USER_ID = UUID.fromString("2f6b1c0e-5a3d-4e0b-9c1a-7d8e4f1b2a33");

    private final JwtService service = service(KEY, "busmate-bd", Clock.systemUTC());

    private static JwtService service(SigningKey key, String issuer, Clock clock) {
        return new JwtService(key, new JwtProperties(issuer, Duration.ofMinutes(15), "unused", false), clock);
    }

    private static String base64Url(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void tokenHasExactlyTheClaimsOfTheContract() {
        JwtService.AccessToken token = service.issueAccessToken(USER_ID, Role.OPERATOR, "Rahim Uddin");

        Jwt jwt = service.decoder().decode(token.value());

        assertThat(jwt.getClaims().keySet())
                .containsExactlyInAnyOrder("iss", "sub", "role", "name", "iat", "exp", "jti");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("busmate-bd");
        assertThat(jwt.getSubject()).isEqualTo(USER_ID.toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("OPERATOR");
        assertThat(jwt.getClaimAsString("name")).isEqualTo("Rahim Uddin");
        assertThat(jwt.getId()).isNotBlank();
    }

    @Test
    void tokenLastsFifteenMinutes() {
        JwtService.AccessToken token = service.issueAccessToken(USER_ID, Role.PASSENGER, "Rahim Uddin");

        Jwt jwt = service.decoder().decode(token.value());

        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(token.expiresInSeconds()).isEqualTo(900L);
    }

    @Test
    void headerNamesTheKeyAndTheAlgorithm() {
        String value = service.issueAccessToken(USER_ID, Role.PASSENGER, "Rahim Uddin").value();

        Jwt jwt = service.decoder().decode(value);

        assertThat(String.valueOf(jwt.getHeaders().get("kid"))).isEqualTo(KEY.keyId());
        assertThat(String.valueOf(jwt.getHeaders().get("alg"))).isEqualTo("RS256");
    }

    @Test
    void everyTokenGetsItsOwnId() {
        Jwt first = service.decoder().decode(service.issueAccessToken(USER_ID, Role.PASSENGER, "A B").value());
        Jwt second = service.decoder().decode(service.issueAccessToken(USER_ID, Role.PASSENGER, "A B").value());

        assertThat(first.getId()).isNotEqualTo(second.getId());
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        JwtService other = service(SigningKeyLoader.generateEphemeral(), "busmate-bd", Clock.systemUTC());
        String value = other.issueAccessToken(USER_ID, Role.PASSENGER, "Rahim Uddin").value();

        assertThatThrownBy(() -> service.decoder().decode(value)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        Clock anHourAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC);
        String value = service(KEY, "busmate-bd", anHourAgo)
                .issueAccessToken(USER_ID, Role.PASSENGER, "Rahim Uddin").value();

        assertThatThrownBy(() -> service.decoder().decode(value)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenFromAnotherIssuerIsRejected() {
        String value = service(KEY, "someone-else", Clock.systemUTC())
                .issueAccessToken(USER_ID, Role.PASSENGER, "Rahim Uddin").value();

        assertThatThrownBy(() -> service.decoder().decode(value)).isInstanceOf(JwtException.class);
    }

    @Test
    void swappingInAnotherPayloadBreaksTheSignature() {
        String passenger = service.issueAccessToken(USER_ID, Role.PASSENGER, "Rahim Uddin").value();
        String operator = service.issueAccessToken(USER_ID, Role.OPERATOR, "Rahim Uddin").value();
        String[] mine = passenger.split("\\.");
        String[] other = operator.split("\\.");
        String forged = mine[0] + "." + other[1] + "." + mine[2];

        assertThatThrownBy(() -> service.decoder().decode(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenWithoutASignatureIsRejected() {
        String unsigned = base64Url("{\"alg\":\"none\"}") + "."
                + base64Url("{\"iss\":\"busmate-bd\",\"sub\":\"x\",\"exp\":4102444800}") + ".";

        assertThatThrownBy(() -> service.decoder().decode(unsigned)).isInstanceOf(JwtException.class);
    }
}
