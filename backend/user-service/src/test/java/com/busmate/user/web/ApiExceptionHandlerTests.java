package com.busmate.user.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = ApiExceptionHandlerTests.TestController.class)
class ApiExceptionHandlerTests {

    private static final String GOOD_ID = "6c1e2f40-8b53-4a77-b1d2-0a9e6f3c11aa";

    @Autowired
    private MockMvc mvc;

    @Test
    void validationFailureIsProblemJsonWithSnakeCaseFieldNames() throws Exception {
        mvc.perform(post("/test/echo").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"full_name\":\"\"}"))
                .andExpect(status().is(422))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors[0].field").value("full_name"))
                .andExpect(jsonPath("$.correlation_id").isNotEmpty());
    }

    @Test
    void snakeCaseWorksForRequestAndResponse() throws Exception {
        mvc.perform(post("/test/echo").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"full_name\":\"Rahim Uddin\",\"phone\":\"01712345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.full_name").value("Rahim Uddin"))
                .andExpect(jsonPath("$.phone").value("01712345678"))
                .andExpect(jsonPath("$.fullName").doesNotExist());
    }

    @Test
    void unreadableBodyIs400() throws Exception {
        mvc.perform(post("/test/echo").contentType(MediaType.APPLICATION_JSON).content("{ not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void wrongMethodIs405WithAnAllowHeader() throws Exception {
        mvc.perform(get("/test/echo"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists("Allow"))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void wrongContentTypeIs415() throws Exception {
        mvc.perform(post("/test/echo").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void errorBodyAndHeaderCarryTheSameCorrelationId() throws Exception {
        mvc.perform(get("/test/nothing").header("X-Correlation-Id", GOOD_ID))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-Id", GOOD_ID))
                .andExpect(jsonPath("$.correlation_id").value(GOOD_ID))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void unexpectedErrorsHideTheirDetails() throws Exception {
        MvcResult result = mvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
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

        public record Echo(@NotBlank @Size(min = 2, max = 100) String fullName, String phone) {
        }

        @PostMapping("/echo")
        public Echo echo(@Valid @RequestBody Echo body) {
            return body;
        }

        @GetMapping("/boom")
        public String boom() {
            throw new IllegalStateException("secret detail 01712345678");
        }
    }
}
