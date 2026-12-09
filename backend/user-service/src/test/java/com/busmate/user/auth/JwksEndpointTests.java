package com.busmate.user.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.busmate.user.domain.Role;
import com.busmate.user.security.SecurityConfig;
import com.busmate.user.token.JwtProperties;
import com.busmate.user.token.JwtService;
import com.busmate.user.token.SigningKey;
import com.busmate.user.token.TokenConfig;
import com.jayway.jsonpath.JsonPath;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * The JWKS endpoint behind the real filter chain. The key test is the last-but-one: a
 * token issued by JwtService must verify with nothing but the key that is published,
 * which is what the gateway and the other services will do.
 */
@WebMvcTest(controllers = JwksController.class)
@Import({SecurityConfig.class, TokenConfig.class})
class JwksEndpointTests {

    private static final String URL = "/api/v1/auth/jwks.json";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private SigningKey signingKey;

    @Test
    void isPublicAndHasTheContractShape() throws Exception {
        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.keys.length()").value(1))
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].kid").value(signingKey.keyId()))
                .andExpect(jsonPath("$.keys[0].alg").value("RS256"))
                .andExpect(jsonPath("$.keys[0].use").value("sig"))
                .andExpect(jsonPath("$.keys[0].n").isNotEmpty())
                .andExpect(jsonPath("$.keys[0].e").value("AQAB"));
    }

    @Test
    void publishesNothingPrivate() throws Exception {
        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].d").doesNotExist())
                .andExpect(jsonPath("$.keys[0].p").doesNotExist())
                .andExpect(jsonPath("$.keys[0].q").doesNotExist())
                .andExpect(jsonPath("$.keys[0].dp").doesNotExist())
                .andExpect(jsonPath("$.keys[0].dq").doesNotExist())
                .andExpect(jsonPath("$.keys[0].qi").doesNotExist());
    }

    @Test
    void aTokenFromJwtServiceVerifiesWithOnlyThePublishedKey() throws Exception {
        String body = mvc.perform(get(URL)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String kid = JsonPath.read(body, "$.keys[0].kid");
        JwtDecoder decoder = decoderFor(JsonPath.read(body, "$.keys[0].n"), JsonPath.read(body, "$.keys[0].e"));

        String token = jwtService.issueAccessToken(UUID.randomUUID(), Role.OPERATOR, "Test User").value();
        Jwt jwt = decoder.decode(token);

        assertThat(jwt.getHeaders().get("kid")).isEqualTo(kid);
        assertThat(jwt.getClaimAsString("role")).isEqualTo("OPERATOR");
    }

    @Test
    void aTokenSignedWithAnotherKeyDoesNotVerifyWithThePublishedKey() throws Exception {
        String body = mvc.perform(get(URL)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JwtDecoder decoder = decoderFor(JsonPath.read(body, "$.keys[0].n"), JsonPath.read(body, "$.keys[0].e"));

        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        SigningKey foreign = new SigningKey((RSAPublicKey) pair.getPublic(), (RSAPrivateKey) pair.getPrivate(), signingKey.keyId());
        String token = new JwtService(foreign, new JwtProperties("busmate-bd", Duration.ofMinutes(15), "unused", false),
                Clock.systemUTC()).issueAccessToken(UUID.randomUUID(), Role.OPERATOR, "Test User").value();

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void mayBeCachedByEveryoneForFiveMinutes() throws Exception {
        MvcResult result = mvc.perform(get(URL)).andExpect(status().isOk()).andReturn();

        assertThat(result.getResponse().getHeader("Cache-Control"))
                .contains("max-age=300", "public")
                .doesNotContain("no-store");
    }

    @Test
    void ignoresAStaleAccessToken() throws Exception {
        mvc.perform(get(URL).header("Authorization", "Bearer garbage")).andExpect(status().isOk());
    }

    @Test
    void onlyGetIsAllowed() throws Exception {
        mvc.perform(post(URL))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    /** A decoder that knows nothing but the published modulus and exponent. */
    private static JwtDecoder decoderFor(String n, String e) throws Exception {
        BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(n));
        BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(e));
        RSAPublicKey published = (RSAPublicKey) KeyFactory.getInstance("RSA")
                .generatePublic(new RSAPublicKeySpec(modulus, exponent));
        return NimbusJwtDecoder.withPublicKey(published).signatureAlgorithm(SignatureAlgorithm.RS256).build();
    }
}
