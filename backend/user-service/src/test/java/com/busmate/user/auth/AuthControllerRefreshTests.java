package com.busmate.user.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.busmate.user.domain.AccountStatus;
import com.busmate.user.domain.RefreshToken;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.RefreshTokenRepository;
import com.busmate.user.repository.UserRepository;
import com.busmate.user.token.JwtService;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh and logout through the real filter chain, controller, service and database.
 * Every test is rolled back, so the reuse of a token cannot be tested here: see
 * RefreshTheftTests, which commits for real.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerRefreshTests {

    private static final String LOGIN = "/api/v1/auth/login";
    private static final String REFRESH = "/api/v1/auth/refresh";
    private static final String LOGOUT = "/api/v1/auth/logout";
    private static final String PASSWORD = "correct horse battery";
    private static final String COOKIE_NAME = "refresh_token";

    /** One BCrypt hash for all tests: hashing at cost 12 is slow. */
    private static String passwordHash;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private RefreshTokenRepository refreshTokens;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private EntityManager em;

    @Test
    void refreshGivesANewAccessTokenAndANewCookie() throws Exception {
        User user = account("+8801711200001", AccountStatus.ACTIVE);
        String oldToken = loginAndGetToken("01711200001");

        MvcResult result = refresh(oldToken)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andExpect(jsonPath("$.expires_in").value(900))
                .andExpect(jsonPath("$.refresh_token").doesNotExist())
                .andReturn();

        String access = JsonPath.read(result.getResponse().getContentAsString(), "$.access_token");
        Jwt jwt = jwtService.decoder().decode(access);
        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("PASSENGER");
        assertThat(jwt.getClaimAsString("name")).isEqualTo("Rahim Uddin");

        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).startsWith(COOKIE_NAME + "=")
                .contains("Path=/api/v1/auth", "HttpOnly", "Secure", "SameSite=Strict");
        String newToken = tokenFrom(result);
        assertThat(newToken).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(oldToken);
        assertThat(result.getResponse().getContentAsString()).doesNotContain(newToken);
    }

    @Test
    void rotationRetiresTheOldTokenAndKeepsTheNewOneActive() throws Exception {
        account("+8801711200002", AccountStatus.ACTIVE);
        String oldToken = loginAndGetToken("01711200002");

        String newToken = tokenFrom(refresh(oldToken).andExpect(status().isOk()).andReturn());
        em.flush();
        em.clear();

        assertThat(refreshTokens.findByTokenHash(sha256(oldToken)).orElseThrow().getRevokedAt()).isNotNull();
        assertThat(refreshTokens.findByTokenHash(sha256(newToken)).orElseThrow().getRevokedAt()).isNull();
    }

    @Test
    void aMissingMalformedOrUnknownCookieIs401WithoutACookieBack() throws Exception {
        for (Cookie cookie : new Cookie[] {null, new Cookie(COOKIE_NAME, "garbage"), new Cookie(COOKIE_NAME, "A".repeat(43))}) {
            refreshWith(cookie)
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("REFRESH_INVALID"))
                    .andExpect(jsonPath("$.correlation_id").isNotEmpty())
                    .andExpect(header().doesNotExist("Set-Cookie"));
        }
    }

    @Test
    void aDisabledAccountCannotRefreshAndLosesAllItsTokens() throws Exception {
        User user = account("+8801711200003", AccountStatus.ACTIVE);
        String token = loginAndGetToken("01711200003");
        user.setStatus(AccountStatus.DISABLED);
        users.saveAndFlush(user);

        refresh(token)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_INVALID"))
                .andExpect(header().doesNotExist("Set-Cookie"));
        em.flush();
        em.clear();

        List<RefreshToken> tokens = refreshTokens.findAll().stream()
                .filter(t -> t.getUserId().equals(user.getId()))
                .toList();
        assertThat(tokens).hasSize(2);
        assertThat(tokens).allSatisfy(t -> assertThat(t.getRevokedAt()).isNotNull());
    }

    @Test
    void refreshNeedsNoAccessTokenAndIgnoresAStaleOne() throws Exception {
        account("+8801711200004", AccountStatus.ACTIVE);
        String token = loginAndGetToken("01711200004");

        mvc.perform(post(REFRESH).cookie(new Cookie(COOKIE_NAME, token)).header("Authorization", "Bearer garbage"))
                .andExpect(status().isOk());
    }

    @Test
    void logoutAlwaysGives204AndClearsTheCookie() throws Exception {
        account("+8801711200005", AccountStatus.ACTIVE);
        String token = loginAndGetToken("01711200005");

        for (Cookie cookie : new Cookie[] {new Cookie(COOKIE_NAME, token), null, new Cookie(COOKIE_NAME, "garbage")}) {
            MvcResult result = logoutWith(cookie)
                    .andExpect(status().isNoContent())
                    .andExpect(content().string(""))
                    .andReturn();

            assertThat(result.getResponse().getHeader("Set-Cookie")).startsWith(COOKIE_NAME + "=;")
                    .contains("Max-Age=0", "Path=/api/v1/auth", "HttpOnly", "Secure", "SameSite=Strict");
        }
    }

    @Test
    void logoutRevokesTheTokenSoItCannotRefreshAgain() throws Exception {
        account("+8801711200006", AccountStatus.ACTIVE);
        String token = loginAndGetToken("01711200006");

        logoutWith(new Cookie(COOKIE_NAME, token)).andExpect(status().isNoContent());
        em.flush();
        em.clear();

        assertThat(refreshTokens.findByTokenHash(sha256(token)).orElseThrow().getRevokedAt()).isNotNull();
        refresh(token).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH_INVALID"));
    }

    private User account(String phone, AccountStatus status) {
        if (passwordHash == null) {
            passwordHash = passwordEncoder.encode(PASSWORD);
        }
        User user = new User(Role.PASSENGER, "Rahim Uddin", phone, null, passwordHash, null);
        user.setStatus(status);
        return users.saveAndFlush(user);
    }

    private String loginAndGetToken(String identifier) throws Exception {
        String body = "{\"identifier\":\"" + identifier + "\",\"password\":\"" + PASSWORD + "\"}";
        MvcResult result = mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        return tokenFrom(result);
    }

    private ResultActions refresh(String token) throws Exception {
        return refreshWith(new Cookie(COOKIE_NAME, token));
    }

    private ResultActions refreshWith(Cookie cookie) throws Exception {
        MockHttpServletRequestBuilder request = post(REFRESH);
        if (cookie != null) {
            request.cookie(cookie);
        }
        return mvc.perform(request);
    }

    private ResultActions logoutWith(Cookie cookie) throws Exception {
        MockHttpServletRequestBuilder request = post(LOGOUT);
        if (cookie != null) {
            request.cookie(cookie);
        }
        return mvc.perform(request);
    }

    /** The token value from the Set-Cookie header of a response. */
    private static String tokenFrom(MvcResult result) {
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        return setCookie.substring((COOKIE_NAME + "=").length(), setCookie.indexOf(';'));
    }

    private static byte[] sha256(String value) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    }
}
