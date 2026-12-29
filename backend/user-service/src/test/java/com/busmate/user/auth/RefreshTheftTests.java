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
 * The theft rule of docs/api/user-service.md, section 2: a refresh token that is
 * presented again after it was rotated revokes every token of that account.
 *
 * This class is not @Transactional on purpose. The revocation happens in the same call
 * that ends in a 401. Inside a test transaction that is rolled back anyway, a revocation
 * that production would lose could not be seen. Here every call commits for real, and
 * what the test creates is deleted afterwards.
 *
 * The grace window of ADR 0009 is switched off here (0s), so the test sees the plain rule.
 * RefreshGraceWindowTests covers the window itself.
 */
@SpringBootTest(properties = "busmate.refresh-token.grace-window=0s")
@AutoConfigureMockMvc
class RefreshTheftTests {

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
    void reusingARotatedTokenRevokesTheWholeSessionAndTheRevocationIsKept() throws Exception {
        String local = randomLocalPhone();
        User user = new User(Role.PASSENGER, "Theft Test", "+88" + local, null, passwordEncoder.encode(PASSWORD), null);
        userId = users.saveAndFlush(user).getId();

        // The owner and a thief both hold the first token. The owner uses it first.
        String first = tokenFrom(login(local));
        String second = tokenFrom(refresh(first).andExpect(status().isOk()).andReturn());

        // The thief presents the old token: refused.
        refresh(first).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH_INVALID"));

        // The call above failed, yet its revocation has to be committed: the owner's new token is dead too.
        refresh(second).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH_INVALID"));
        List<RefreshToken> tokens = tokensOfTheUser();
        assertThat(tokens).hasSize(2);
        assertThat(tokens).allSatisfy(t -> assertThat(t.getRevokedAt()).isNotNull());

        // Nobody is locked out: a new login works.
        refresh(tokenFrom(login(local))).andExpect(status().isOk());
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
