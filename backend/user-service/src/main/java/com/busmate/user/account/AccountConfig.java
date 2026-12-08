package com.busmate.user.account;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** The beans behind registration and login. */
@Configuration
public class AccountConfig {

    /** BCrypt with cost 12 (docs/api/user-service.md, decision UC-1). */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    PasswordPolicy passwordPolicy() {
        return PasswordPolicy.withBuiltInList();
    }

    @Bean
    RegistrationValidator registrationValidator(PasswordPolicy passwordPolicy) {
        return new RegistrationValidator(passwordPolicy);
    }
}
