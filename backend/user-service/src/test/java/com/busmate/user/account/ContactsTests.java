package com.busmate.user.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class ContactsTests {

    private static final Optional<String> STORED = Optional.of("+8801712345678");

    @Test
    void acceptsTheThreeFormsOfAMobileNumber() {
        assertEquals(STORED, Contacts.normalizePhone("01712345678"));
        assertEquals(STORED, Contacts.normalizePhone("8801712345678"));
        assertEquals(STORED, Contacts.normalizePhone("+8801712345678"));
    }

    @Test
    void ignoresSpacesAndDashes() {
        assertEquals(STORED, Contacts.normalizePhone(" 01712-345 678 "));
        assertEquals(STORED, Contacts.normalizePhone("+880 1712 345678"));
    }

    @Test
    void acceptsEveryOperatorDigitFromThreeToNine() {
        for (char d = '3'; d <= '9'; d++) {
            String input = "01" + d + "12345678";
            assertEquals(Optional.of("+8801" + d + "12345678"), Contacts.normalizePhone(input));
        }
    }

    @Test
    void rejectsNumbersTheDatabaseWouldRefuse() {
        assertEquals(Optional.empty(), Contacts.normalizePhone("01012345678"));
        assertEquals(Optional.empty(), Contacts.normalizePhone("01212345678"));
        assertEquals(Optional.empty(), Contacts.normalizePhone("0171234567"));
        assertEquals(Optional.empty(), Contacts.normalizePhone("017123456789"));
        assertEquals(Optional.empty(), Contacts.normalizePhone("1712345678"));
        assertEquals(Optional.empty(), Contacts.normalizePhone("08801712345678"));
        assertEquals(Optional.empty(), Contacts.normalizePhone("+9101712345678"));
        assertEquals(Optional.empty(), Contacts.normalizePhone("0171234567a"));
        assertEquals(Optional.empty(), Contacts.normalizePhone(""));
        assertEquals(Optional.empty(), Contacts.normalizePhone("   "));
        assertEquals(Optional.empty(), Contacts.normalizePhone(null));
    }

    @Test
    void normalizingTwiceChangesNothing() {
        assertEquals(STORED, Contacts.normalizePhone(STORED.get()));
    }

    @Test
    void emailIsTrimmedAndLowerCased() {
        assertEquals("rahim@example.com", Contacts.normalizeEmail("  Rahim@Example.COM "));
        assertNull(Contacts.normalizeEmail(null));
    }
}
