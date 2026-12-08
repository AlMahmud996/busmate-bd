package com.busmate.user.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import com.busmate.user.web.ApiException;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

/** Login through the real filter chain, controller, service and database. Every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerLoginTests {

    private static final String URL = "/api/v1/auth/login";
    private static final String PASSWORD = "correct horse battery";
    private static final String COOKIE_PREFIX = "refresh_token=";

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
    private AuthService authService;

    @Test
    void aPhoneInAnyFormatLogsIn() throws Exception {
        account("+8801711100001", null, AccountStatus.ACTIVE);

        for (String identifier : new String[] {"01711100001", "8801711100001", "+8801711100001", " 01711-100001 "}) {
            login(identifier, PASSWORD).andExpect(status().isOk());
        }
    }

    @Test
    void anEmailInAnyCaseLogsIn() throws Exception {
        account("+8801711100002", "rahim.login@example.com", AccountStatus.ACTIVE);

        for (String identifier : new String[] {"rahim.login@example.com", "Rahim.Login@Example.COM", "  rahim.login@example.com "}) {
            login(identifier, PASSWORD).andExpect(status().isOk());
        }
    }

    @Test
    void theResponseHasTheContractShapeAndNoContactDetails() throws Exception {
        User user = account("+8801711100003", "shape@example.com", AccountStatus.ACTIVE);

        login("01711100003", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andExpect(jsonPath("$.token_type").value("Bearer"))
                .andExpect(jsonPath("$.expires_in").value(900))
                .andExpect(jsonPath("$.user.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.user.role").value("PASSENGER"))
                .andExpect(jsonPath("$.user.full_name").value("Rahim Uddin"))
                .andExpect(jsonPath("$.user.phone").doesNotExist())
                .andExpect(jsonPath("$.user.email").doesNotExist())
                .andExpect(jsonPath("$.refresh_token").doesNotExist());
    }

    @Test
    void theAccessTokenIsSignedAndCarriesTheUsersClaims() throws Exception {
        User user = account("+8801711100004", "claims@example.com", AccountStatus.ACTIVE);

        MvcResult result = login("01711100004", PASSWORD).andExpect(status().isOk()).andReturn();
        String token = JsonPath.read(result.getResponse().getContentAsString(), "$.access_token");

        Jwt jwt = jwtService.decoder().decode(token);
        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("PASSENGER");
        assertThat(jwt.getClaimAsString("name")).isEqualTo("Rahim Uddin");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("busmate-bd");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(jwt.getClaims()).doesNotContainKeys("phone", "email");
    }

    @Test
    void theRefreshTokenIsInAnHttpOnlyStrictCookieAndOnlyItsHashIsStored() throws Exception {
        User user = account("+8801711100005", null, AccountStatus.ACTIVE);

        MvcResult result = login("01711100005", PASSWORD).andExpect(status().isOk()).andReturn();

        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).startsWith(COOKIE_PREFIX)
                .contains("Path=/api/v1/auth", "HttpOnly", "Secure", "SameSite=Strict");
        Matcher maxAge = Pattern.compile("Max-Age=(\\d+)").matcher(setCookie);
        assertThat(maxAge.find()).isTrue();
        assertThat(Long.parseLong(maxAge.group(1))).isBetween(604_700L, 604_800L);

        String value = refreshValue(result);
        assertThat(value).matches("[A-Za-z0-9_-]{43}");
        assertThat(result.getResponse().getContentAsString()).doesNotContain(value);

        RefreshToken stored = refreshTokens.findByTokenHash(sha256(value)).orElseThrow();
        assertThat(stored.getUserId()).isEqualTo(user.getId());
        assertThat(stored.getRevokedAt()).isNull();
    }

    @Test
    void everyFailureGivesTheSameAnswerAndNoCookie() throws Exception {
        account("+8801711100006", "known@example.com", AccountStatus.ACTIVE);
        account("+8801711100007", "disabled@example.com", AccountStatus.DISABLED);

        List<String> answers = new ArrayList<>();
        answers.add(failure("01711100006", "a wrong password"));
        answers.add(failure("01711100099", PASSWORD));
        answers.add(failure("nobody@example.com", PASSWORD));
        answers.add(failure("not a phone or an email", PASSWORD));
        answers.add(failure("01711100007", PASSWORD));
        answers.add(failure("01711100006", "x".repeat(73)));

        assertThat(answers).hasSize(6).containsOnly(answers.get(0));
    }

    @Test
    void aFailedLoginCreatesNoRefreshToken() throws Exception {
        account("+8801711100008", null, AccountStatus.ACTIVE);
        long before = refreshTokens.count();

        failure("01711100008", "a wrong password");

        assertThat(refreshTokens.count()).isEqualTo(before);
    }

    @Test
    void missingFieldsAre422WithEachFieldListed() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[?(@.field == 'identifier')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'password')]").exists());

        login("   ", PASSWORD)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("identifier"));
    }

    @Test
    void anUnknownAccountStillPaysForAFullBcryptCheck() {
        long start = System.nanoTime();
        assertThatThrownBy(() -> authService.login("01711100098", PASSWORD)).isInstanceOf(ApiException.class);
        long millis = Duration.ofNanos(System.nanoTime() - start).toMillis();

        assertThat(millis).isGreaterThanOrEqualTo(50);
    }

    @Test
    void loginNeedsNoTokenAndIgnoresAStaleOne() throws Exception {
        account("+8801711100009", null, AccountStatus.ACTIVE);

        mvc.perform(request("01711100009", PASSWORD).header("Authorization", "Bearer garbage"))
                .andExpect(status().isOk());
    }

    @Test
    void theAnswerIsNotCacheable() throws Exception {
        account("+8801711100010", null, AccountStatus.ACTIVE);

        MvcResult result = login("01711100010", PASSWORD).andExpect(status().isOk()).andReturn();

        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
    }

    @Test
    void eachLoginGetsItsOwnRefreshToken() throws Exception {
        account("+8801711100011", null, AccountStatus.ACTIVE);

        String first = refreshValue(login("01711100011", PASSWORD).andExpect(status().isOk()).andReturn());
        String second = refreshValue(login("01711100011", PASSWORD).andExpect(status().isOk()).andReturn());

        assertThat(first).isNotEqualTo(second);
        assertThat(refreshTokens.findByTokenHash(sha256(first))).isPresent();
        assertThat(refreshTokens.findByTokenHash(sha256(second))).isPresent();
    }

    /** A failed login: 401 with the generic body and no cookie. Returns what must be identical every time. */
    private String failure(String identifier, String password) throws Exception {
        MvcResult result = login(identifier, password)
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.correlation_id").isNotEmpty())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andReturn();
        String body = result.getResponse().getContentAsString();
        return JsonPath.<String>read(body, "$.title") + "|" + JsonPath.<String>read(body, "$.detail")
                + "|" + JsonPath.<String>read(body, "$.code");
    }

    private User account(String phone, String email, AccountStatus status) {
        if (passwordHash == null) {
            passwordHash = passwordEncoder.encode(PASSWORD);
        }
        User user = new User(Role.PASSENGER, "Rahim Uddin", phone, email, passwordHash, null);
        user.setStatus(status);
        return users.saveAndFlush(user);
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return mvc.perform(request(identifier, password));
    }

    private static MockHttpServletRequestBuilder request(String identifier, String password) {
        String body = "{\"identifier\":\"" + identifier + "\",\"password\":\"" + password + "\"}";
        return post(URL).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String refreshValue(MvcResult result) {
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        return setCookie.substring(COOKIE_PREFIX.length(), setCookie.indexOf(';'));
    }

    private static byte[] sha256(String value) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    }
}
