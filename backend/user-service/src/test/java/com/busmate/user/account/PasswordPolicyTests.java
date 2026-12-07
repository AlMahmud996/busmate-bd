package com.busmate.user.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.busmate.user.account.PasswordPolicy.Problem;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PasswordPolicyTests {

    private static final String PHONE = "+8801712345678";
    private static final String EMAIL = "rahim@example.com";
    // One Bengali letter is 3 bytes in UTF-8, so 24 of them are exactly 72 bytes.
    private static final String BENGALI_LETTER = "\u0986";

    private final PasswordPolicy policy = new PasswordPolicy(Set.of("Password123", "iloveyou1"));

    private Optional<Problem> check(String password) {
        return policy.check(password, PHONE, EMAIL);
    }

    @Test
    void anAcceptablePasswordHasNoProblem() {
        assertEquals(Optional.empty(), check("correct horse battery"));
        assertEquals(Optional.empty(), policy.check("correct horse battery", null, null));
    }

    @Test
    void lengthIsCountedInCharactersAtTheBottom() {
        assertEquals(Optional.of(Problem.TOO_SHORT), check("abcdefg"));
        assertEquals(Optional.empty(), check("abcdefgh"));
        assertEquals(Optional.of(Problem.TOO_SHORT), check(""));
        assertEquals(Optional.of(Problem.TOO_SHORT), policy.check(null, null, null));
        // 7 Bengali letters are 21 bytes but still only 7 characters.
        assertEquals(Optional.of(Problem.TOO_SHORT), check(BENGALI_LETTER.repeat(7)));
        assertEquals(Optional.empty(), check(BENGALI_LETTER.repeat(8)));
    }

    @Test
    void lengthIsCountedInBytesAtTheTop() {
        assertEquals(Optional.empty(), check("a".repeat(72)));
        assertEquals(Optional.of(Problem.TOO_LONG), check("a".repeat(73)));
        assertEquals(Optional.empty(), check(BENGALI_LETTER.repeat(24)));
        assertEquals(Optional.of(Problem.TOO_LONG), check(BENGALI_LETTER.repeat(25)));
    }

    @Test
    void thePhoneInAnyOfItsThreeFormsIsRefused() {
        assertEquals(Optional.of(Problem.SAME_AS_CONTACT), check("+8801712345678"));
        assertEquals(Optional.of(Problem.SAME_AS_CONTACT), check("8801712345678"));
        assertEquals(Optional.of(Problem.SAME_AS_CONTACT), check("01712345678"));
    }

    @Test
    void theEmailIsRefusedWhateverTheCase() {
        assertEquals(Optional.of(Problem.SAME_AS_CONTACT), check("rahim@example.com"));
        assertEquals(Optional.of(Problem.SAME_AS_CONTACT), check("Rahim@Example.COM"));
    }

    @Test
    void anotherPersonsPhoneIsNotAContactMatch() {
        assertEquals(Optional.empty(), check("01812345678"));
    }

    @Test
    void commonPasswordsAreRefusedWhateverTheCase() {
        assertEquals(Optional.of(Problem.TOO_COMMON), check("password123"));
        assertEquals(Optional.of(Problem.TOO_COMMON), check("PASSWORD123"));
        assertEquals(Optional.of(Problem.TOO_COMMON), check("iLoveYou1"));
    }

    @Test
    void theEarlierRuleIsReportedFirst() {
        PasswordPolicy withShort = new PasswordPolicy(Set.of("abc"));
        assertEquals(Optional.of(Problem.TOO_SHORT), withShort.check("abc", null, null));
    }

    @Test
    void theBuiltInListLoadsAndIsUsed() {
        PasswordPolicy builtIn = PasswordPolicy.withBuiltInList();
        assertTrue(builtIn.commonCount() >= 300);
        assertEquals(Optional.of(Problem.TOO_COMMON), builtIn.check("password123", null, null));
        assertEquals(Optional.of(Problem.TOO_COMMON), builtIn.check("Qwerty12345", null, null));
        assertEquals(Optional.empty(), builtIn.check("correct horse battery", null, null));
    }
}
