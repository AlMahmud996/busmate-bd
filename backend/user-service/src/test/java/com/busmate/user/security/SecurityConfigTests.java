package com.busmate.user.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.busmate.user.domain.Role;
import com.busmate.user.token.JwtProperties;
import com.busmate.user.token.JwtService;
import com.busmate.user.token.SigningKey;
import com.busmate.user.token.TokenConfig;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The real filter chain with real tokens issued by JwtService. Only the controller
 * is a stand-in, mapped to the paths the contract will use.
 */
@WebMvcTest(controllers = SecurityConfigTests.TestController.class)
@Import({SecurityConfig.class, TokenConfig.class})
class SecurityConfigTests {

    private static final String APP_ORIGIN = "http://localhost:5173";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private SigningKey signingKey;

    // ---- public paths

    @Test
    void publicPathsNeedNoToken() throws Exception {
        mvc.perform(get("/api/v1/auth/ping")).andExpect(status().isOk());
        mvc.perform(get("/internal/v1/ping")).andExpect(status().isOk());
    }

    @Test
    void aPostWithoutACsrfTokenIsAccepted() throws Exception {
        mvc.perform(post("/api/v1/auth/ping")).andExpect(status().isOk());
    }

    @Test
    void aBadTokenOnAnAuthPathIsIgnored() throws Exception {
        mvc.perform(get("/api/v1/auth/ping").header("Authorization", "Bearer " + expiredToken()))
                .andExpect(status().isOk());
    }

    // ---- protected paths

    @Test
    void aProtectedPathWithoutATokenIs401AsProblemJson() throws Exception {
        mvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.correlation_id").isNotEmpty());
    }

    @Test
    void everyRoleCanReadItsOwnProfile() throws Exception {
        for (Role role : Role.values()) {
            mvc.perform(get("/api/v1/users/me").header("Authorization", bearer(token(role))))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void driverEndpointsAreForOperatorsOnly() throws Exception {
        mvc.perform(get("/api/v1/users/drivers").header("Authorization", bearer(token(Role.OPERATOR))))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/users/drivers/abc").header("Authorization", bearer(token(Role.OPERATOR))))
                .andExpect(status().isOk());

        for (Role role : new Role[] {Role.PASSENGER, Role.DRIVER}) {
            mvc.perform(get("/api/v1/users/drivers").header("Authorization", bearer(token(role))))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                    .andExpect(jsonPath("$.correlation_id").isNotEmpty());
            mvc.perform(get("/api/v1/users/drivers/abc").header("Authorization", bearer(token(role))))
                    .andExpect(status().isForbidden());
        }

        mvc.perform(get("/api/v1/users/drivers")).andExpect(status().isUnauthorized());
    }

    @Test
    void anAccessDeniedExceptionInsideAControllerIs403NotAn500() throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/users/me/denied")
                        .header("Authorization", bearer(token(Role.PASSENGER))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("secret");
    }

    @Test
    void anUnknownPathNeedsATokenToo() throws Exception {
        mvc.perform(get("/api/v1/nothing-here")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/nothing-here").header("Authorization", bearer(token(Role.PASSENGER))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void noSessionIsCreated() throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/users/me").header("Authorization", bearer(token(Role.PASSENGER))))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();
    }

    // ---- tokens that must be refused

    @Test
    void anExpiredTokenIs401() throws Exception {
        assertUnauthenticated(expiredToken());
    }

    @Test
    void aTokenFromAnotherIssuerIs401() throws Exception {
        assertUnauthenticated(new JwtService(signingKey, properties("someone-else"), Clock.systemUTC())
                .issueAccessToken(UUID.randomUUID(), Role.OPERATOR, "Test User").value());
    }

    @Test
    void aTokenSignedWithAnotherKeyIs401() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        SigningKey foreign = new SigningKey((RSAPublicKey) pair.getPublic(), (RSAPrivateKey) pair.getPrivate(), "foreign-kid");

        assertUnauthenticated(new JwtService(foreign, properties("busmate-bd"), Clock.systemUTC())
                .issueAccessToken(UUID.randomUUID(), Role.OPERATOR, "Test User").value());
    }

    @Test
    void aTokenThatIsNotAJwtIs401() throws Exception {
        assertUnauthenticated("not.a.token");
        assertUnauthenticated("x");
    }

    // ---- CORS

    @Test
    void aPreflightFromTheAppOriginIsAllowed() throws Exception {
        mvc.perform(options("/api/v1/auth/ping")
                        .header("Origin", APP_ORIGIN)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", APP_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    void aPreflightFromAnotherOriginIsRefused() throws Exception {
        mvc.perform(options("/api/v1/auth/ping")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void aRequestFromTheAppOriginGetsCorsHeaders() throws Exception {
        mvc.perform(get("/api/v1/auth/ping").header("Origin", APP_ORIGIN))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", APP_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andExpect(header().string("Access-Control-Expose-Headers", "X-Correlation-Id"));
    }

    // ---- helpers

    private void assertUnauthenticated(String token) throws Exception {
        mvc.perform(get("/api/v1/users/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.correlation_id").isNotEmpty());
    }

    private String token(Role role) {
        return jwtService.issueAccessToken(UUID.randomUUID(), role, "Test User").value();
    }

    private String expiredToken() {
        Clock anHourAgo = Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC);
        return new JwtService(signingKey, properties("busmate-bd"), anHourAgo)
                .issueAccessToken(UUID.randomUUID(), Role.OPERATOR, "Test User").value();
    }

    private static JwtProperties properties(String issuer) {
        return new JwtProperties(issuer, Duration.ofMinutes(15), "unused", false);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    @TestConfiguration
    static class TestWeb {

        @Bean
        TestController testController() {
            return new TestController();
        }
    }

    @RestController
    public static class TestController {

        @GetMapping("/api/v1/auth/ping")
        public String authPing() {
            return "pong";
        }

        @PostMapping("/api/v1/auth/ping")
        public String authPingPost() {
            return "pong";
        }

        @GetMapping("/internal/v1/ping")
        public String internalPing() {
            return "pong";
        }

        @GetMapping("/api/v1/users/me")
        public String me() {
            return "me";
        }

        @GetMapping("/api/v1/users/me/denied")
        public String denied() {
            throw new AccessDeniedException("secret detail");
        }

        @GetMapping("/api/v1/users/drivers")
        public String drivers() {
            return "drivers";
        }

        @GetMapping("/api/v1/users/drivers/{id}")
        public String driver(@PathVariable("id") String id) {
            return id;
        }
    }
}
