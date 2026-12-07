package com.busmate.user.account;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cleans phone numbers and email addresses before they are stored or compared
 * (docs/api/user-service.md, section 5). The stored phone format is the one the
 * database check ck_users_phone_format accepts: +8801 followed by 3 to 9 and 8 digits.
 */
public final class Contacts {

    // 01XXXXXXXXX, 8801XXXXXXXXX or +8801XXXXXXXXX, where X after the 1 is 3 to 9.
    private static final Pattern BD_MOBILE = Pattern.compile("^(?:\\+?880|0)(1[3-9][0-9]{8})$");

    private Contacts() {
    }

    /**
     * Returns the phone as +8801XXXXXXXXX, or empty when the input is not a
     * Bangladesh mobile number. Spaces and dashes in the input are ignored.
     */
    public static Optional<String> normalizePhone(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String compact = input.strip().replace(" ", "").replace("-", "");
        Matcher matcher = BD_MOBILE.matcher(compact);
        return matcher.matches() ? Optional.of("+880" + matcher.group(1)) : Optional.empty();
    }

    /** Trims and lower-cases an email address, as the database check ck_users_email_lower needs. */
    public static String normalizeEmail(String input) {
        return input == null ? null : input.strip().toLowerCase(Locale.ROOT);
    }
}
