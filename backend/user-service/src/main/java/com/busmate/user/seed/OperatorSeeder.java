package com.busmate.user.seed;

import com.busmate.user.account.Contacts;
import com.busmate.user.account.FullNames;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.UserRepository;
import java.io.PrintStream;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates an operator account, because there is no endpoint for it (docs/api/user-service.md,
 * section 1). It exists only when the property busmate.seed.operator.phone is set, which
 * scripts/seed-operator.sh does for one short run without a web server. The generated
 * password goes to the console once. It is not logged and not stored anywhere else.
 */
@Component
@ConditionalOnProperty(name = "busmate.seed.operator.phone")
public class OperatorSeeder implements ApplicationRunner {

    private static final String PHONE_PROPERTY = "busmate.seed.operator.phone";
    private static final String NAME_PROPERTY = "busmate.seed.operator.name";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;
    private final SecureRandom random = new SecureRandom();

    public OperatorSeeder(UserRepository users, PasswordEncoder passwordEncoder, Environment environment) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed(environment.getRequiredProperty(PHONE_PROPERTY), environment.getProperty(NAME_PROPERTY), System.out);
    }

    /**
     * Creates the operator and prints its generated password to the given stream. The
     * messages of the exceptions never contain the phone number or a password.
     */
    public User seed(String rawPhone, String rawName, PrintStream out) {
        String phone = Contacts.normalizePhone(rawPhone).orElseThrow(() -> new IllegalArgumentException(
                "The phone is not a Bangladesh mobile number, for example 01712345678."));
        String name = FullNames.clean(rawName);
        if (!FullNames.isValid(name)) {
            throw new IllegalArgumentException("The name " + FullNames.MESSAGE + ".");
        }
        if (users.existsByPhone(phone)) {
            throw new IllegalStateException("An account with this phone number already exists. Nothing was created.");
        }
        String password = generatePassword();
        User operator = users.saveAndFlush(new User(Role.OPERATOR, name, phone, null, passwordEncoder.encode(password), null));
        out.println("Operator account created.");
        out.println("  phone:    " + phone);
        out.println("  password: " + password);
        out.println("This password is shown only once. Sign in and change it right away.");
        return operator;
    }

    /** 18 random bytes, 24 characters of base64url: long, random, never a common password. */
    private String generatePassword() {
        byte[] bytes = new byte[18];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
