package com.busmate.user.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.busmate.user.web.ApiExceptionHandler.FieldProblem;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RegistrationValidatorTests {

    private static final String GOOD_PASSWORD = "correct horse battery";

    private final RegistrationValidator validator =
            new RegistrationValidator(new PasswordPolicy(Set.of("password123")));

    private static FieldProblem problem(String field, String message) {
        return new FieldProblem(field, message);
    }

    @Test
    void aGoodRequestIsCleaned() {
        RegistrationValidator.Result result =
                validator.validate("  Rahim Uddin ", " 01712-345678 ", "  Rahim@Example.COM ", GOOD_PASSWORD);

        assertTrue(result.isValid());
        assertEquals(new RegistrationValidator.Cleaned("Rahim Uddin", "+8801712345678", "rahim@example.com"),
                result.cleaned());
        assertEquals(List.of(), result.problems());
    }

    @Test
    void phoneAloneOrEmailAloneIsEnough() {
        RegistrationValidator.Result phoneOnly = validator.validate("Rahim", "01712345678", null, GOOD_PASSWORD);
        assertTrue(phoneOnly.isValid());
        assertNull(phoneOnly.cleaned().email());

        RegistrationValidator.Result emailOnly = validator.validate("Rahim", null, "rahim@example.com", GOOD_PASSWORD);
        assertTrue(emailOnly.isValid());
        assertNull(emailOnly.cleaned().phone());
    }

    @Test
    void blankPhoneOrEmailCountsAsNotGiven() {
        RegistrationValidator.Result result = validator.validate("Rahim", "", "  ", GOOD_PASSWORD);

        assertFalse(result.isValid());
        assertEquals(List.of(
                problem("phone", "provide a phone number or an email address"),
                problem("email", "provide a phone number or an email address")), result.problems());

        assertTrue(validator.validate("Rahim", "  ", "rahim@example.com", GOOD_PASSWORD).isValid());
    }

    @Test
    void invalidResultsCarryNoCleanedValues() {
        assertNull(validator.validate("R", null, null, "x").cleaned());
    }

    @Test
    void theNameMustBeTwoToOneHundredCharactersAfterTrimming() {
        String message = "must be 2 to 100 characters";
        assertEquals(List.of(problem("full_name", message)),
                validator.validate("R", "01712345678", null, GOOD_PASSWORD).problems());
        assertEquals(List.of(problem("full_name", message)),
                validator.validate("  R  ", "01712345678", null, GOOD_PASSWORD).problems());
        assertEquals(List.of(problem("full_name", message)),
                validator.validate("a".repeat(101), "01712345678", null, GOOD_PASSWORD).problems());
        assertEquals(List.of(problem("full_name", message)),
                validator.validate(null, "01712345678", null, GOOD_PASSWORD).problems());

        assertTrue(validator.validate("Ra", "01712345678", null, GOOD_PASSWORD).isValid());
        assertTrue(validator.validate("a".repeat(100), "01712345678", null, GOOD_PASSWORD).isValid());
        // Two Bengali letters are 2 characters.
        assertTrue(validator.validate("\u0986\u09B2\u09C0", "01712345678", null, GOOD_PASSWORD).isValid());
    }

    @Test
    void aBadPhoneIsReported() {
        assertEquals(List.of(problem("phone", "must be a Bangladesh mobile number, for example 01712345678")),
                validator.validate("Rahim", "12345", null, GOOD_PASSWORD).problems());
    }

    @Test
    void badEmailsAreReported() {
        String message = "must be a valid email address";
        for (String bad : new String[] {"nope", "a@b", "a b@example.com", "@example.com", "rahim@", "a@@b.com"}) {
            assertEquals(List.of(problem("email", message)),
                    validator.validate("Rahim", "01712345678", bad, GOOD_PASSWORD).problems(), bad);
        }
    }

    @Test
    void theEmailLengthLimitIs254() {
        String longest = "a".repeat(254 - "@b.com".length()) + "@b.com";
        assertEquals(254, longest.length());
        assertTrue(validator.validate("Rahim", null, longest, GOOD_PASSWORD).isValid());

        String tooLong = "a" + longest;
        assertEquals(List.of(problem("email", "must be at most 254 characters")),
                validator.validate("Rahim", "01712345678", tooLong, GOOD_PASSWORD).problems());
    }

    @Test
    void passwordProblemsAreReportedWithTheirOwnMessages() {
        assertEquals(List.of(problem("password", "is required")),
                validator.validate("Rahim", "01712345678", null, null).problems());
        assertEquals(List.of(problem("password", "must be at least 8 characters")),
                validator.validate("Rahim", "01712345678", null, "abcdefg").problems());
        assertEquals(List.of(problem("password", "must be at most 72 bytes in UTF-8")),
                validator.validate("Rahim", "01712345678", null, "a".repeat(73)).problems());
        assertEquals(List.of(problem("password", "is too common")),
                validator.validate("Rahim", "01712345678", null, "Password123").problems());
    }

    @Test
    void thePasswordIsComparedWithTheCleanedPhoneAndEmail() {
        String message = "must not be the same as the phone number or the email address";
        assertEquals(List.of(problem("password", message)),
                validator.validate("Rahim", " 01712-345678 ", null, "01712345678").problems());
        assertEquals(List.of(problem("password", message)),
                validator.validate("Rahim", null, "Rahim@Example.com", "rahim@example.com").problems());
    }

    @Test
    void everyProblemIsReportedAtOnceInFieldOrder() {
        RegistrationValidator.Result result = validator.validate("R", "123", "nope", "short");

        assertEquals(List.of(
                problem("full_name", "must be 2 to 100 characters"),
                problem("phone", "must be a Bangladesh mobile number, for example 01712345678"),
                problem("email", "must be a valid email address"),
                problem("password", "must be at least 8 characters")), result.problems());
    }
}
