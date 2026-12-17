package com.busmate.user.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.busmate.user.account.PasswordPolicy;
import com.busmate.user.auth.AuthService;
import com.busmate.user.domain.AccountStatus;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.UserRepository;
import com.busmate.user.token.JwtService;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The operator seeder. It is not a bean in the tests, because its property is not set,
 * so it is built here with the real repository and encoder. Every test is rolled back.
 */
@SpringBootTest
@Transactional
class OperatorSeederTests {

    private static final Pattern PASSWORD_LINE = Pattern.compile("password:\\s+(\\S+)");

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PasswordPolicy passwordPolicy;

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private Environment environment;

    private final ByteArrayOutputStream captured = new ByteArrayOutputStream();
    private final PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8);

    private OperatorSeeder seeder() {
        return new OperatorSeeder(users, passwordEncoder, environment);
    }

    private String output() {
        return captured.toString(StandardCharsets.UTF_8);
    }

    private String printedPassword() {
        Matcher matcher = PASSWORD_LINE.matcher(output());
        assertThat(matcher.find()).as("a password line in the output").isTrue();
        return matcher.group(1);
    }

    @Test
    void createsAnActiveOperatorAndPrintsTheGeneratedPasswordOnce() {
        User operator = seeder().seed("01711500001", "  Seed Operator ", out);

        assertThat(operator.getRole()).isEqualTo(Role.OPERATOR);
        assertThat(operator.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(operator.getPhone()).isEqualTo("+8801711500001");
        assertThat(operator.getFullName()).isEqualTo("Seed Operator");
        assertThat(operator.getEmail()).isNull();
        assertThat(operator.getCreatedByUserId()).isNull();

        String password = printedPassword();
        assertThat(password).hasSize(24).matches("[A-Za-z0-9_-]+");
        assertThat(output().split(java.util.regex.Pattern.quote(password), -1)).hasSize(2);
        assertThat(output()).doesNotContain(operator.getPasswordHash());
        assertThat(operator.getPasswordHash()).startsWith("$2a$12$");
        assertThat(passwordEncoder.matches(password, operator.getPasswordHash())).isTrue();
    }

    @Test
    void theGeneratedPasswordPassesTheSameRulesAsAnyOther() {
        seeder().seed("01711500002", "Seed Operator", out);

        assertThat(passwordPolicy.check(printedPassword(), "+8801711500002", null)).isEmpty();
    }

    @Test
    void eachRunGeneratesAnotherPassword() {
        seeder().seed("01711500003", "First Operator", out);
        String first = printedPassword();
        captured.reset();
        seeder().seed("01711500004", "Second Operator", out);

        assertThat(printedPassword()).isNotEqualTo(first);
    }

    @Test
    void theOperatorCanLogInWithThePrintedPassword() {
        User operator = seeder().seed("01711500005", "Seed Operator", out);

        AuthService.LoginResult login = authService.login("01711500005", printedPassword());

        assertThat(login.user().getId()).isEqualTo(operator.getId());
        assertThat(jwtService.decoder().decode(login.accessToken().value()).getClaimAsString("role"))
                .isEqualTo("OPERATOR");
    }

    @Test
    void aBadPhoneOrNameCreatesNothingAndSaysWhy() {
        long before = users.count();

        assertThatThrownBy(() -> seeder().seed("12345", "Seed Operator", out))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Bangladesh mobile number");
        assertThatThrownBy(() -> seeder().seed("01711500006", "R", out))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("2 to 100 characters");
        assertThatThrownBy(() -> seeder().seed("01711500006", null, out))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(users.count()).isEqualTo(before);
        assertThat(output()).isEmpty();
    }

    @Test
    void aPhoneThatIsTakenIsRefusedWithoutRepeatingIt() {
        seeder().seed("01711500007", "First Operator", out);
        captured.reset();

        assertThatThrownBy(() -> seeder().seed("01711500007", "Second Operator", out))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already exists")
                .satisfies(error -> assertThat(error.getMessage()).doesNotContain("1711500007"));
        assertThat(output()).isEmpty();
    }
}
