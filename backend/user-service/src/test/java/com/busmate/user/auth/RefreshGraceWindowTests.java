package com.busmate.user.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.busmate.user.domain.RefreshToken;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.RefreshTokenRepository;
import com.busmate.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * The grace window of ADR 0009 through the whole stack: a refresh token that was rotated
 * a moment ago may be used once more, for example when a page reload cancelled the answer
 * of the first refresh. Like RefreshTheftTests, this class is not @Transactional, because
 * the point is what really gets committed. What the tests create is deleted afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RefreshGraceWindowTests {

    private static final String PASSWORD = "correct horse battery";
    private static final String COOKIE_NAME = "refresh_token";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private RefreshTokenRepository refreshTokens;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UUID userId;

    @AfterEach
    void deleteWhatTheTestCreated() {
        if (userId != null) {
            refreshTokens.deleteAll(tokensOfTheUser());
            users.deleteById(userId);
        }
    }

    @Test
    void aQuickSecondRefreshWithTheOldCookieSucceedsAndGivesANewCookie() throws Exception {
        String local = createUser();

        // The browser sends the first token and the service rotates it, but the answer is
        // lost because the page is reloaded. The browser still holds the first token.
        String first = tokenFrom(login(local));
        String second = tokenFrom(refresh(first).andExpect(status().isOk()).andReturn());

        MvcResult retry = refresh(first)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andReturn();
        String third = tokenFrom(retry);

        assertThat(third).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(first).isNotEqualTo(second);
        // The retry revoked nothing: the token the browser never received still works, and so does the new one.
        refresh(second).andExpect(status().isOk());
        refresh(third).andExpect(status().isOk());
        assertThat(tokensOfTheUser()).extracting(RefreshToken::getRevokeReason).doesNotContain("THEFT");
    }

    @Test
    void aTokenRevokedByLogoutCannotBeUsedAgainAndTheOtherSessionEndsToo() throws Exception {
        String local = createUser();
        String first = tokenFrom(login(local));
        String other = tokenFrom(login(local));

        mvc.perform(post("/api/v1/auth/logout").cookie(new Cookie(COOKIE_NAME, first)))
                .andExpect(status().isNoContent());

        refresh(first).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH_INVALID"));
        refresh(other).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH_INVALID"));
    }

    /** Creates an account and returns its local phone number, which is also the login identifier. */
    private String createUser() {
        String local = randomLocalPhone();
        User user = new User(Role.PASSENGER, "Grace Test", "+88" + local, null, passwordEncoder.encode(PASSWORD), null);
        userId = users.saveAndFlush(user).getId();
        return local;
    }

    private List<RefreshToken> tokensOfTheUser() {
        return refreshTokens.findAll().stream().filter(t -> t.getUserId().equals(userId)).toList();
    }

    private MvcResult login(String local) throws Exception {
        String body = "{\"identifier\":\"" + local + "\",\"password\":\"" + PASSWORD + "\"}";
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
    }

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE_NAME, token)));
    }

    private static String tokenFrom(MvcResult result) {
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        return setCookie.substring((COOKIE_NAME + "=").length(), setCookie.indexOf(';'));
    }

    private static String randomLocalPhone() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return "01" + (3 + random.nextInt(7)) + String.format("%08d", random.nextInt(100_000_000));
    }
}
