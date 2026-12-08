package com.busmate.user.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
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
 * Register through the real filter chain, controller, service and database. Every
 * test is rolled back. A test can contain only one failing insert, because after a
 * unique violation PostgreSQL refuses further statements in the same transaction.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerRegisterTests {

    private static final String URL = "/api/v1/auth/register";
    private static final String PASSWORD = "correct horse battery";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void registersAPassengerAndReturnsTheContractShape() throws Exception {
        MvcResult result = register(json("full_name", "Rahim Uddin", "phone", "01711000001",
                "email", "Rahim@Example.com", "password", PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.role").value("PASSENGER"))
                .andExpect(jsonPath("$.full_name").value("Rahim Uddin"))
                .andExpect(jsonPath("$.phone").value("+8801711000001"))
                .andExpect(jsonPath("$.email").value("rahim@example.com"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.password_hash").doesNotExist())
                .andReturn();

        String createdAt = JsonPath.read(result.getResponse().getContentAsString(), "$.created_at");
        assertThat(createdAt).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");
    }

    @Test
    void storesABcryptHashAtCostTwelveAndTheCleanedValues() throws Exception {
        register(json("full_name", "  Karim Mia ", "phone", "+880 1711-000002",
                "email", "KARIM@Example.com", "password", PASSWORD))
                .andExpect(status().isCreated());

        User saved = users.findByPhone("+8801711000002").orElseThrow();
        assertThat(saved.getFullName()).isEqualTo("Karim Mia");
        assertThat(saved.getEmail()).isEqualTo("karim@example.com");
        assertThat(saved.getRole()).isEqualTo(Role.PASSENGER);
        assertThat(saved.getCreatedByUserId()).isNull();
        assertThat(saved.getPasswordHash()).startsWith("$2a$12$").doesNotContain(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, saved.getPasswordHash())).isTrue();
    }

    @Test
    void aPhoneAloneIsEnoughAndTheEmailIsNull() throws Exception {
        register(json("full_name", "Phone Only", "phone", "01711000003", "password", PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value("+8801711000003"))
                .andExpect(jsonPath("$.email").value((Object) null));
    }

    @Test
    void anEmailAloneIsEnoughAndThePhoneIsNull() throws Exception {
        register(json("full_name", "Email Only", "email", "only.email@example.com", "password", PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("only.email@example.com"))
                .andExpect(jsonPath("$.phone").value((Object) null));
    }

    @Test
    void anEmptyPhoneCountsAsNotGiven() throws Exception {
        register(json("full_name", "Blank Phone", "phone", "", "email", "blank.phone@example.com",
                "password", PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value((Object) null));
    }

    @Test
    void aRoleInTheRequestIsIgnored() throws Exception {
        register(json("full_name", "Sneaky", "phone", "01711000004", "role", "OPERATOR", "password", PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PASSENGER"));

        assertThat(users.findByPhone("+8801711000004").orElseThrow().getRole()).isEqualTo(Role.PASSENGER);
    }

    @Test
    void withoutAPhoneOrEmailBothFieldsAreReported() throws Exception {
        register(json("full_name", "No Contact", "password", PASSWORD))
                .andExpect(status().is(422))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[?(@.field == 'phone')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'email')]").exists());
    }

    @Test
    void everyProblemIsReportedTogether() throws Exception {
        register(json("full_name", "R", "phone", "123", "email", "nope", "password", "short"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.correlation_id").isNotEmpty())
                .andExpect(jsonPath("$.errors.length()").value(4))
                .andExpect(jsonPath("$.errors[?(@.field == 'full_name')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'phone')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'email')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'password')]").exists());
    }

    @Test
    void aCommonPasswordIsRefusedByTheBuiltInList() throws Exception {
        register(json("full_name", "Weak Password", "phone", "01711000005", "password", "Password123"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.errors[0].field").value("password"))
                .andExpect(jsonPath("$.errors[0].message").value("is too common"));
    }

    @Test
    void aBrokenOrMissingBodyIs400() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{ nope"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void aBodyThatIsNotJsonIs415() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void registerNeedsNoTokenAndIgnoresAStaleOne() throws Exception {
        mvc.perform(request(json("full_name", "Stale Token", "phone", "01711000006", "password", PASSWORD))
                        .header("Authorization", "Bearer garbage"))
                .andExpect(status().isCreated());
    }

    @Test
    void aPhoneThatIsAlreadyRegisteredIs409EvenInAnotherFormat() throws Exception {
        register(json("full_name", "First", "phone", "01711000010", "email", "first.dup@example.com",
                "password", PASSWORD))
                .andExpect(status().isCreated());

        MvcResult result = register(json("full_name", "Second", "phone", "+8801711000010",
                "email", "second.dup@example.com", "password", PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("ACCOUNT_EXISTS"))
                .andExpect(jsonPath("$.correlation_id").isNotEmpty())
                .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("1711000010", "second.dup", "first.dup", PASSWORD);
    }

    @Test
    void anEmailThatIsAlreadyRegisteredIs409WhateverItsCase() throws Exception {
        register(json("full_name", "First", "phone", "01711000011", "email", "dup.email@example.com",
                "password", PASSWORD))
                .andExpect(status().isCreated());

        register(json("full_name", "Second", "phone", "01711000012", "email", "DUP.Email@Example.COM",
                "password", PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_EXISTS"));
    }

    private ResultActions register(String json) throws Exception {
        return mvc.perform(request(json));
    }

    private static MockHttpServletRequestBuilder request(String json) {
        return post(URL).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    /** A JSON object of string fields from key, value pairs. A field that is left out is not sent. */
    private static String json(String... keysAndValues) {
        List<String> fields = new ArrayList<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            fields.add("\"" + keysAndValues[i] + "\":\"" + keysAndValues[i + 1] + "\"");
        }
        return "{" + String.join(",", fields) + "}";
    }
}
