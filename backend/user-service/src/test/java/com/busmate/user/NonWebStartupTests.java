package com.busmate.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * scripts/seed-operator.sh starts the application without a web server. This test keeps
 * that mode working: the whole context has to start with no servlet environment, and the
 * web security beans have to stay out of it.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class NonWebStartupTests {

    @Autowired
    private ApplicationContext context;

    @Test
    void theApplicationStartsWithoutAWebServer() {
        assertThat(context.containsBean("passwordEncoder")).isTrue();
        assertThat(context.containsBean("jwtService")).isTrue();
        assertThat(context.containsBean("securityFilterChain")).isFalse();
    }
}
