package com.busmate.user.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.busmate.user.domain.AccountStatus;
import com.busmate.user.domain.RefreshToken;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.RefreshTokenRepository;
import com.busmate.user.repository.UserRepository;
import com.busmate.user.token.JwtService;
import com.busmate.user.token.RefreshTokenService;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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
 * Driver accounts through the real filter chain, controller, service and database, with
 * real tokens from JwtService. Every test is rolled back. A test can contain only one
 * failing insert, because after a unique violation PostgreSQL refuses further statements
 * in the same transaction.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DriverControllerTests {

    private static final String URL = "/api/v1/users/drivers";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String PASSWORD = "correct horse battery";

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

    // ---- create

    @Test
    void anOperatorCreatesADriverThatItOwns() throws Exception {
        User operator = operator("+8801711400001");

        MvcResult result = mvc.perform(as(post(URL), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("full_name", " Karim Mia ", "phone", "01711400002", "password", PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.role").value("DRIVER"))
                .andExpect(jsonPath("$.full_name").value("Karim Mia"))
                .andExpect(jsonPath("$.phone").value("+8801711400002"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.password_hash").doesNotExist())
                .andExpect(jsonPath("$.created_by_user_id").doesNotExist())
                .andReturn();

        String createdAt = JsonPath.read(result.getResponse().getContentAsString(), "$.created_at");
        assertThat(createdAt).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");
        User saved = users.findByPhone("+8801711400002").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.DRIVER);
        assertThat(saved.getCreatedByUserId()).isEqualTo(operator.getId());
        assertThat(saved.getPasswordHash()).startsWith("$2a$12$");
        assertThat(passwordEncoder.matches(PASSWORD, saved.getPasswordHash())).isTrue();
    }

    @Test
    void theDriverCanLogInWithTheFirstPassword() throws Exception {
        User operator = operator("+8801711400003");
        mvc.perform(as(post(URL), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("full_name", "Karim Mia", "phone", "01711400004", "password", PASSWORD)))
                .andExpect(status().isCreated());

        login("01711400004", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("DRIVER"));
    }

    @Test
    void everyProblemOfANewDriverIsReported() throws Exception {
        User operator = operator("+8801711400005");

        mvc.perform(as(post(URL), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("full_name", "K", "phone", "123", "password", "short")))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(3))
                .andExpect(jsonPath("$.errors[0].field").value("full_name"))
                .andExpect(jsonPath("$.errors[1].field").value("phone"))
                .andExpect(jsonPath("$.errors[2].field").value("password"));

        mvc.perform(as(post(URL), operator).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.errors.length()").value(3))
                .andExpect(jsonPath("$.errors[1].message").value("is required"));
    }

    @Test
    void aPhoneThatIsTakenIs409() throws Exception {
        User operator = operator("+8801711400006");
        driver(operator, "+8801711400007", "Existing Driver", AccountStatus.ACTIVE);

        MvcResult result = mvc.perform(as(post(URL), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("full_name", "Karim Mia", "phone", "01711400007", "password", PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_EXISTS"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("1711400007");
    }

    @Test
    void onlyOperatorsCanCreateDrivers() throws Exception {
        String body = json("full_name", "Karim Mia", "phone", "01711400008", "password", PASSWORD);
        User operator = operator("+8801711400043");
        User passenger = account(Role.PASSENGER, "+8801711400009", "A Passenger", null);
        User driver = driver(operator, "+8801711400010", "A Driver", AccountStatus.ACTIVE);
        for (User caller : new User[] {passenger, driver}) {
            mvc.perform(as(post(URL), caller).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
    }

    // ---- list

    @Test
    void anOperatorSeesOnlyItsOwnDrivers() throws Exception {
        User operatorA = operator("+8801711400011");
        User operatorB = operator("+8801711400012");
        driver(operatorA, "+8801711400013", "Driver A1", AccountStatus.ACTIVE);
        driver(operatorA, "+8801711400014", "Driver A2", AccountStatus.ACTIVE);
        driver(operatorB, "+8801711400015", "Driver B1", AccountStatus.ACTIVE);
        account(Role.PASSENGER, "+8801711400016", "A Passenger", null);

        mvc.perform(as(get(URL), operatorA))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total_items").value(2))
                .andExpect(jsonPath("$.total_pages").value(1))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[?(@.phone == '+8801711400015')]").doesNotExist())
                .andExpect(jsonPath("$.items[?(@.phone == '+8801711400016')]").doesNotExist())
                .andExpect(jsonPath("$.items[0].role").value("DRIVER"))
                .andExpect(jsonPath("$.items[0].email").doesNotExist());
    }

    @Test
    void pagesAreNewestFirstAndCounted() throws Exception {
        User operator = operator("+8801711400017");
        driver(operator, "+8801711400018", "First Driver", AccountStatus.ACTIVE);
        Thread.sleep(5);
        driver(operator, "+8801711400019", "Second Driver", AccountStatus.ACTIVE);
        Thread.sleep(5);
        driver(operator, "+8801711400020", "Third Driver", AccountStatus.ACTIVE);

        mvc.perform(as(get(URL + "?page=0&size=2"), operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total_items").value(3))
                .andExpect(jsonPath("$.total_pages").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].full_name").value("Third Driver"))
                .andExpect(jsonPath("$.items[1].full_name").value("Second Driver"));
        mvc.perform(as(get(URL + "?page=1&size=2"), operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].full_name").value("First Driver"));
    }

    @Test
    void theStatusFilterKeepsOnlyThatStatus() throws Exception {
        User operator = operator("+8801711400021");
        driver(operator, "+8801711400022", "Active Driver", AccountStatus.ACTIVE);
        driver(operator, "+8801711400023", "Disabled Driver", AccountStatus.DISABLED);

        mvc.perform(as(get(URL + "?status=DISABLED"), operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_items").value(1))
                .andExpect(jsonPath("$.items[0].full_name").value("Disabled Driver"))
                .andExpect(jsonPath("$.items[0].status").value("DISABLED"));
        mvc.perform(as(get(URL + "?status=ACTIVE"), operator))
                .andExpect(jsonPath("$.total_items").value(1))
                .andExpect(jsonPath("$.items[0].full_name").value("Active Driver"));
    }

    @Test
    void anEmptyListIs200WithNoItems() throws Exception {
        User operator = operator("+8801711400024");

        mvc.perform(as(get(URL), operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.total_items").value(0))
                .andExpect(jsonPath("$.total_pages").value(0));
    }

    @Test
    void badPagingIsRefused() throws Exception {
        User operator = operator("+8801711400025");

        for (String query : new String[] {"?size=0", "?size=101", "?page=-1"}) {
            mvc.perform(as(get(URL + query), operator))
                    .andExpect(status().is(422))
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        mvc.perform(as(get(URL + "?size=0"), operator))
                .andExpect(jsonPath("$.errors[0].field").value("size"))
                .andExpect(jsonPath("$.errors[0].message").value("must be 1 to 100"));
        for (String query : new String[] {"?page=abc", "?size=many", "?status=BOGUS"}) {
            mvc.perform(as(get(URL + query), operator))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        }
    }

    // ---- update

    @Test
    void aDriverIsRenamed() throws Exception {
        User operator = operator("+8801711400026");
        User driver = driver(operator, "+8801711400027", "Old Name", AccountStatus.ACTIVE);

        mvc.perform(as(patch(URL + "/" + driver.getId()), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("full_name", "  New Name ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(driver.getId().toString()))
                .andExpect(jsonPath("$.full_name").value("New Name"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.phone").value("+8801711400027"));
    }

    @Test
    void disablingADriverEndsItsSessionsAndEnablingItRestoresLogin() throws Exception {
        User operator = operator("+8801711400028");
        User driver = driver(operator, "+8801711400029", "Shift Driver", AccountStatus.ACTIVE);
        refreshTokens.issue(driver.getId());
        refreshTokens.issue(driver.getId());

        mvc.perform(as(patch(URL + "/" + driver.getId()), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("status", "DISABLED")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        em.flush();
        em.clear();

        List<RefreshToken> tokens = refreshTokenRepository.findAll().stream()
                .filter(t -> t.getUserId().equals(driver.getId()))
                .toList();
        assertThat(tokens).hasSize(2);
        assertThat(tokens).allSatisfy(t -> assertThat(t.getRevokedAt()).isNotNull());
        login("01711400029", PASSWORD).andExpect(status().isUnauthorized());

        mvc.perform(as(patch(URL + "/" + driver.getId()), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("status", "ACTIVE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        login("01711400029", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void anotherOperatorsDriverAndAMissingDriverGiveTheSame404() throws Exception {
        User operatorA = operator("+8801711400030");
        User operatorB = operator("+8801711400031");
        User driver = driver(operatorA, "+8801711400032", "Driver Of A", AccountStatus.ACTIVE);

        String foreign = notFoundAnswer(as(patch(URL + "/" + driver.getId()), operatorB), json("full_name", "Hijacked Name"));
        String missing = notFoundAnswer(as(patch(URL + "/" + UUID.randomUUID()), operatorB), json("full_name", "Hijacked Name"));
        em.flush();
        em.clear();

        assertThat(foreign).isEqualTo(missing);
        assertThat(users.findById(driver.getId()).orElseThrow().getFullName()).isEqualTo("Driver Of A");
    }

    @Test
    void anAccountThatIsNotADriverIs404() throws Exception {
        User operator = operator("+8801711400033");
        User passenger = account(Role.PASSENGER, "+8801711400034", "A Passenger", null);

        notFoundAnswer(as(patch(URL + "/" + passenger.getId()), operator), json("status", "DISABLED"));
        notFoundAnswer(as(patch(URL + "/" + operator.getId()), operator), json("status", "DISABLED"));
    }

    @Test
    void aMalformedIdIs400() throws Exception {
        User operator = operator("+8801711400035");

        mvc.perform(as(patch(URL + "/not-a-uuid"), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("full_name", "New Name")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void badValuesInAnUpdateAreRefused() throws Exception {
        User operator = operator("+8801711400036");
        User driver = driver(operator, "+8801711400037", "Good Name", AccountStatus.ACTIVE);

        mvc.perform(as(patch(URL + "/" + driver.getId()), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("full_name", "R")))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.errors[0].field").value("full_name"));
        mvc.perform(as(patch(URL + "/" + driver.getId()), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("status", "BOGUS")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void anEmptyUpdateChangesNothing() throws Exception {
        User operator = operator("+8801711400038");
        User driver = driver(operator, "+8801711400039", "Same Name", AccountStatus.ACTIVE);

        mvc.perform(as(patch(URL + "/" + driver.getId()), operator).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.full_name").value("Same Name"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void onlyOperatorsCanUpdateDrivers() throws Exception {
        User operator = operator("+8801711400040");
        User driver = driver(operator, "+8801711400041", "Some Driver", AccountStatus.ACTIVE);
        User passenger = account(Role.PASSENGER, "+8801711400042", "A Passenger", null);

        mvc.perform(as(patch(URL + "/" + driver.getId()), passenger).contentType(MediaType.APPLICATION_JSON)
                        .content(json("status", "DISABLED")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(as(patch(URL + "/" + driver.getId()), driver).contentType(MediaType.APPLICATION_JSON)
                        .content(json("status", "DISABLED")))
                .andExpect(status().isForbidden());
    }

    // ---- helpers

    /** Expects the generic 404 and returns what must be identical for a foreign and a missing id. */
    private String notFoundAnswer(MockHttpServletRequestBuilder request, String body) throws Exception {
        MvcResult result = mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.correlation_id").isNotEmpty())
                .andReturn();
        String json = result.getResponse().getContentAsString();
        return JsonPath.<String>read(json, "$.title") + "|" + JsonPath.<String>read(json, "$.detail")
                + "|" + JsonPath.<String>read(json, "$.code");
    }

    private User operator(String phone) {
        return account(Role.OPERATOR, phone, "Operator", null);
    }

    private User driver(User operator, String phone, String name, AccountStatus status) {
        User driver = new User(Role.DRIVER, name, phone, null, hash(), operator.getId());
        driver.setStatus(status);
        return users.saveAndFlush(driver);
    }

    private User account(Role role, String phone, String name, UUID createdBy) {
        return users.saveAndFlush(new User(role, name, phone, null, hash(), createdBy));
    }

    private String hash() {
        if (passwordHash == null) {
            passwordHash = passwordEncoder.encode(PASSWORD);
        }
        return passwordHash;
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, User caller) {
        String token = jwtService.issueAccessToken(caller.getId(), caller.getRole(), caller.getFullName()).value();
        return request.header("Authorization", "Bearer " + token);
    }

    private ResultActions login(String identifier, String password) throws Exception {
        String body = "{\"identifier\":\"" + identifier + "\",\"password\":\"" + password + "\"}";
        return mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** A JSON object of string fields from key, value pairs. */
    private static String json(String... keysAndValues) {
        List<String> fields = new ArrayList<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            fields.add("\"" + keysAndValues[i] + "\":\"" + keysAndValues[i + 1] + "\"");
        }
        return "{" + String.join(",", fields) + "}";
    }
}
