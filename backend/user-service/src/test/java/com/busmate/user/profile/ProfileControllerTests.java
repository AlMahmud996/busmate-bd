package com.busmate.user.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.busmate.user.domain.RefreshToken;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.RefreshTokenRepository;
import com.busmate.user.repository.UserRepository;
import com.busmate.user.token.JwtService;
import com.busmate.user.token.RefreshTokenService;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The signed-in user's own account through the real filter chain, controller, service
 * and database. The tokens are real ones from JwtService. Every test is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProfileControllerTests {

    private static final String ME = "/api/v1/users/me";
    private static final String PASSWORD_URL = "/api/v1/users/me/password";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String PASSWORD = "correct horse battery";
    private static final String NEW_PASSWORD = "a brand new passphrase";

    /** One BCrypt hash for all tests: hashing at cost 12 is slow. */
    private static String passwordHash;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private RefreshTokenService refreshTokens;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private EntityManager em;

    @Test
    void meReturnsTheOwnAccountInTheContractShape() throws Exception {
        User user = account("+8801711300001", "profile.me@example.com");

        MvcResult result = mvc.perform(withToken(get(ME), user))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.role").value("PASSENGER"))
                .andExpect(jsonPath("$.full_name").value("Rahim Uddin"))
                .andExpect(jsonPath("$.phone").value("+8801711300001"))
                .andExpect(jsonPath("$.email").value("profile.me@example.com"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.password_hash").doesNotExist())
                .andReturn();

        String createdAt = JsonPath.read(result.getResponse().getContentAsString(), "$.created_at");
        assertThat(createdAt).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");
    }

    @Test
    void meNeedsAValidToken() throws Exception {
        mvc.perform(get(ME))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(get(ME).header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void theNameIsChangedAndNothingElse() throws Exception {
        User user = account("+8801711300002", "rename@example.com");

        mvc.perform(withToken(patch(ME), user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"full_name\":\"  Karim Mia \",\"phone\":\"01799999999\",\"role\":\"OPERATOR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.full_name").value("Karim Mia"))
                .andExpect(jsonPath("$.phone").value("+8801711300002"))
                .andExpect(jsonPath("$.role").value("PASSENGER"));
        em.flush();
        em.clear();

        User saved = users.findById(user.getId()).orElseThrow();
        assertThat(saved.getFullName()).isEqualTo("Karim Mia");
        assertThat(saved.getPhone()).isEqualTo("+8801711300002");
        assertThat(saved.getRole()).isEqualTo(Role.PASSENGER);
    }

    @Test
    void aBadOrMissingNameIs422() throws Exception {
        User user = account("+8801711300003", null);

        for (String body : new String[] {"{\"full_name\":\"R\"}", "{\"full_name\":\"   \"}", "{}",
                "{\"full_name\":\"" + "a".repeat(101) + "\"}"}) {
            mvc.perform(withToken(patch(ME), user).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().is(422))
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[0].field").value("full_name"))
                    .andExpect(jsonPath("$.errors[0].message").value("must be 2 to 100 characters"));
        }
    }

    @Test
    void changingThePasswordEndsEverySessionAndSwitchesThePassword() throws Exception {
        User user = account("+8801711300004", "change@example.com");
        String token = tokenFor(user);
        refreshTokens.issue(user.getId());
        refreshTokens.issue(user.getId());

        mvc.perform(post(PASSWORD_URL).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(passwordBody(PASSWORD, NEW_PASSWORD)))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        em.flush();
        em.clear();

        List<RefreshToken> tokens = refreshTokenRepository.findAll().stream()
                .filter(t -> t.getUserId().equals(user.getId()))
                .toList();
        assertThat(tokens).hasSize(2);
        assertThat(tokens).allSatisfy(t -> assertThat(t.getRevokedAt()).isNotNull());

        login("01711300004", NEW_PASSWORD).andExpect(status().isOk());
        login("01711300004", PASSWORD).andExpect(status().isUnauthorized());
        // The access token that made the change works until it expires.
        mvc.perform(get(ME).header("Authorization", "Bearer " + token)).andExpect(status().isOk());
    }

    @Test
    void aWrongCurrentPasswordIs401AndChangesNothing() throws Exception {
        User user = account("+8801711300005", null);
        refreshTokens.issue(user.getId());

        mvc.perform(withToken(post(PASSWORD_URL), user).contentType(MediaType.APPLICATION_JSON)
                        .content(passwordBody("not my password", NEW_PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        em.flush();
        em.clear();

        assertThat(users.findById(user.getId()).orElseThrow().getPasswordHash()).isEqualTo(passwordHash);
        assertThat(refreshTokenRepository.findAll().stream()
                .filter(t -> t.getUserId().equals(user.getId()))
                .allMatch(t -> t.getRevokedAt() == null)).isTrue();
    }

    @Test
    void aCurrentPasswordLongerThan72BytesIs401NotAnError() throws Exception {
        User user = account("+8801711300006", null);

        mvc.perform(withToken(post(PASSWORD_URL), user).contentType(MediaType.APPLICATION_JSON)
                        .content(passwordBody("x".repeat(73), NEW_PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void aWeakNewPasswordIs422WithTheFieldName() throws Exception {
        User user = account("+8801711300007", "weak.new@example.com");

        String[][] cases = {
                {"password123", "is too common"},
                {"short", "must be at least 8 characters"},
                {"01711300007", "must not be the same as the phone number or the email address"},
                {"weak.new@example.com", "must not be the same as the phone number or the email address"}};
        for (String[] pair : cases) {
            mvc.perform(withToken(post(PASSWORD_URL), user).contentType(MediaType.APPLICATION_JSON)
                            .content(passwordBody(PASSWORD, pair[0])))
                    .andExpect(status().is(422))
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[0].field").value("new_password"))
                    .andExpect(jsonPath("$.errors[0].message").value(pair[1]));
        }
    }

    @Test
    void missingPasswordFieldsAre422WithEachFieldListed() throws Exception {
        User user = account("+8801711300008", null);

        mvc.perform(withToken(post(PASSWORD_URL), user).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[?(@.field == 'current_password')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'new_password')]").exists());
    }

    @Test
    void passwordChangeNeedsAToken() throws Exception {
        mvc.perform(post(PASSWORD_URL).contentType(MediaType.APPLICATION_JSON)
                        .content(passwordBody(PASSWORD, NEW_PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private User account(String phone, String email) {
        if (passwordHash == null) {
            passwordHash = passwordEncoder.encode(PASSWORD);
        }
        return users.saveAndFlush(new User(Role.PASSENGER, "Rahim Uddin", phone, email, passwordHash, null));
    }

    private MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request, User user) {
        return request.header("Authorization", "Bearer " + tokenFor(user));
    }

    private String tokenFor(User user) {
        return jwtService.issueAccessToken(user.getId(), user.getRole(), user.getFullName()).value();
    }

    private ResultActions login(String identifier, String password) throws Exception {
        String body = "{\"identifier\":\"" + identifier + "\",\"password\":\"" + password + "\"}";
        return mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String passwordBody(String current, String next) {
        return "{\"current_password\":\"" + current + "\",\"new_password\":\"" + next + "\"}";
    }
}
