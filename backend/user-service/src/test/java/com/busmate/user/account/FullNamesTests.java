package com.busmate.user.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FullNamesTests {

    @Test
    void cleaningTrimsTheSpacesAndTurnsNullIntoAnEmptyName() {
        assertEquals("Rahim Uddin", FullNames.clean("  Rahim Uddin \t"));
        assertEquals("", FullNames.clean(null));
        assertEquals("", FullNames.clean("   "));
    }

    @Test
    void theLengthIsTwoToOneHundredCharacters() {
        assertFalse(FullNames.isValid(""));
        assertFalse(FullNames.isValid("R"));
        assertTrue(FullNames.isValid("Ra"));
        assertTrue(FullNames.isValid("a".repeat(100)));
        assertFalse(FullNames.isValid("a".repeat(101)));
    }

    @Test
    void charactersAreCountedNotBytes() {
        // Each Bengali letter is 3 bytes in UTF-8 but one character.
        assertTrue(FullNames.isValid("\u0986\u09B2"));
        assertTrue(FullNames.isValid("\u0986".repeat(100)));
        assertFalse(FullNames.isValid("\u0986".repeat(101)));
    }

    @Test
    void theMessageNamesTheLimits() {
        assertEquals("must be 2 to 100 characters", FullNames.MESSAGE);
    }
}
