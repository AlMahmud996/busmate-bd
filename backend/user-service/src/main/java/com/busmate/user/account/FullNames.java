package com.busmate.user.account;

/**
 * The rule for a person's name (docs/api/user-service.md, section 5): trimmed, and
 * 2 to 100 characters. Registration and the profile update both use it.
 */
public final class FullNames {

    public static final int MIN = 2;
    public static final int MAX = 100;
    public static final String MESSAGE = "must be " + MIN + " to " + MAX + " characters";

    private FullNames() {
    }

    /** The name without the spaces around it. A missing name becomes the empty string. */
    public static String clean(String raw) {
        return raw == null ? "" : raw.strip();
    }

    /** Whether a cleaned name has a valid length. Characters are counted, not bytes. */
    public static boolean isValid(String cleaned) {
        int length = cleaned.codePointCount(0, cleaned.length());
        return length >= MIN && length <= MAX;
    }
}
