package com.busmate.user.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.busmate.user.web.ApiExceptionHandler.FieldProblem;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DriverValidatorTests {

    private static final String GOOD_PASSWORD = "correct horse battery";

    private final PasswordPolicy policy = new PasswordPolicy(Set.of("password123"));
    private final DriverValidator validator = new DriverValidator(policy);

    private static FieldProblem problem(String field, String message) {
        return new FieldProblem(field, message);
    }

    @Test
    void aGoodRequestIsCleaned() {
        DriverValidator.Result result = validator.validate("  Karim Mia ", " 01812-345678 ", GOOD_PASSWORD);

        assertTrue(result.isValid());
        assertEquals(new DriverValidator.Cleaned("Karim Mia", "+8801812345678"), result.cleaned());
        assertEquals(List.of(), result.problems());
    }

    @Test
    void theNameFollowsTheSharedRule() {
        assertEquals(List.of(problem("full_name", "must be 2 to 100 characters")),
                validator.validate("K", "01812345678", GOOD_PASSWORD).problems());
        assertEquals(List.of(problem("full_name", "must be 2 to 100 characters")),
                validator.validate(null, "01812345678", GOOD_PASSWORD).problems());
    }

    @Test
    void aDriverNeedsAPhoneAndNothingMentionsAnEmail() {
        for (String missing : new String[] {null, "", "   "}) {
            assertEquals(List.of(problem("phone", "is required")),
                    validator.validate("Karim Mia", missing, GOOD_PASSWORD).problems());
        }
    }

    @Test
    void aBadPhoneGetsTheSameMessageAsAtRegistration() {
        RegistrationValidator registration = new RegistrationValidator(policy);
        List<FieldProblem> registrationProblems =
                registration.validate("Karim Mia", "12345", null, GOOD_PASSWORD).problems();

        assertEquals(registrationProblems, validator.validate("Karim Mia", "12345", GOOD_PASSWORD).problems());
    }

    @Test
    void passwordProblemsAreReportedWithTheSharedMessages() {
        assertEquals(List.of(problem("password", "is required")),
                validator.validate("Karim Mia", "01812345678", null).problems());
        assertEquals(List.of(problem("password", "must be at least 8 characters")),
                validator.validate("Karim Mia", "01812345678", "short").problems());
        assertEquals(List.of(problem("password", "is too common")),
                validator.validate("Karim Mia", "01812345678", "Password123").problems());
        assertEquals(List.of(problem("password", "must not be the same as the phone number or the email address")),
                validator.validate("Karim Mia", "01812345678", "01812345678").problems());
    }

    @Test
    void everyProblemIsReportedAtOnceInFieldOrder() {
        DriverValidator.Result result = validator.validate("K", "123", "short");

        assertFalse(result.isValid());
        assertNull(result.cleaned());
        assertEquals(List.of(
                problem("full_name", "must be 2 to 100 characters"),
                problem("phone", "must be a Bangladesh mobile number, for example 01712345678"),
                problem("password", "must be at least 8 characters")), result.problems());
    }

    @Test
    void aMissingEverythingListsAllThreeFields() {
        assertEquals(List.of(
                problem("full_name", "must be 2 to 100 characters"),
                problem("phone", "is required"),
                problem("password", "is required")), validator.validate(null, null, null).problems());
    }
}
