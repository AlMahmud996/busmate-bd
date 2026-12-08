package com.busmate.user.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The errors this service raises on purpose, and the Spring Security exceptions that reach a controller. */
@WebMvcTest(controllers = ApiExceptionMappingTests.TestController.class)
class ApiExceptionMappingTests {

    @Autowired
    private MockMvc mvc;

    @Test
    void accountExistsIs409() throws Exception {
        mvc.perform(get("/test/account-exists"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("ACCOUNT_EXISTS"))
                .andExpect(jsonPath("$.correlation_id").isNotEmpty())
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void invalidCredentialsIs401() throws Exception {
        mvc.perform(get("/test/invalid-credentials"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void refreshInvalidIs401() throws Exception {
        mvc.perform(get("/test/refresh-invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_INVALID"));
    }

    @Test
    void aRuleThatBeanValidationCannotExpressStillGivesTheUsual422Body() throws Exception {
        mvc.perform(get("/test/weak-password"))
                .andExpect(status().is(422))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors[0].field").value("password"))
                .andExpect(jsonPath("$.errors[0].message").value("is too common"));
    }

    @Test
    void aLoggedInCallerWhoIsDeniedGets403WithoutTheExceptionMessage() throws Exception {
        MvcResult result = mvc.perform(get("/test/denied").with(user("rahim")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.correlation_id").isNotEmpty())
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("secret", "01712345678");
    }

    @Test
    void anAnonymousCallerWhoIsDeniedGets401() throws Exception {
        mvc.perform(get("/test/denied"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void anAuthenticationExceptionIs401WithoutTheExceptionMessage() throws Exception {
        MvcResult result = mvc.perform(get("/test/unauthenticated"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("secret", "01712345678");
    }

    @TestConfiguration
    @EnableWebSecurity
    static class TestWeb {

        @Bean
        SecurityFilterChain openChain(HttpSecurity http) throws Exception {
            return http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                    .csrf(csrf -> csrf.disable())
                    .build();
        }

        @Bean
        TestController testController() {
            return new TestController();
        }
    }

    @RestController
    @RequestMapping("/test")
    public static class TestController {

        @GetMapping("/account-exists")
        public String accountExists() {
            throw ApiException.accountExists();
        }

        @GetMapping("/invalid-credentials")
        public String invalidCredentials() {
            throw ApiException.invalidCredentials();
        }

        @GetMapping("/refresh-invalid")
        public String refreshInvalid() {
            throw ApiException.refreshInvalid();
        }

        @GetMapping("/weak-password")
        public String weakPassword() {
            throw ApiException.validation("password", "is too common");
        }

        @GetMapping("/denied")
        public String denied() {
            throw new AccessDeniedException("secret detail 01712345678");
        }

        @GetMapping("/unauthenticated")
        public String unauthenticated() {
            throw new BadCredentialsException("secret detail 01712345678");
        }
    }
}
