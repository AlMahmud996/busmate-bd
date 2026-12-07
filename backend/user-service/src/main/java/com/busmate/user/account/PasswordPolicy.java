package com.busmate.user.account;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Password rules of docs/api/user-service.md, section 5: at least 8 characters,
 * at most 72 bytes in UTF-8 (the BCrypt limit), not the phone, not the email and
 * not a very common password. There are no composition rules.
 */
public final class PasswordPolicy {

    public static final int MIN_CHARACTERS = 8;
    public static final int MAX_BYTES = 72;

    public enum Problem { TOO_SHORT, TOO_LONG, SAME_AS_CONTACT, TOO_COMMON }

    private final Set<String> common;

    /** The entries are compared in lower case. */
    public PasswordPolicy(Set<String> commonPasswords) {
        this.common = commonPasswords.stream()
                .map(entry -> entry.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    /** The policy with the list in src/main/resources/common-passwords.txt. */
    public static PasswordPolicy withBuiltInList() {
        try (InputStream in = PasswordPolicy.class.getResourceAsStream("/common-passwords.txt")) {
            if (in == null) {
                throw new IllegalStateException("common-passwords.txt is missing from the classpath");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            Set<String> words = reader.lines()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .collect(Collectors.toSet());
            return new PasswordPolicy(words);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Returns the first rule the password breaks, or empty when it is acceptable.
     * phone must already be normalized (+8801XXXXXXXXX) and email lower-cased.
     * Either may be null.
     */
    public Optional<Problem> check(String password, String phone, String email) {
        if (password == null || password.codePointCount(0, password.length()) < MIN_CHARACTERS) {
            return Optional.of(Problem.TOO_SHORT);
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return Optional.of(Problem.TOO_LONG);
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (isContact(lower, phone, email)) {
            return Optional.of(Problem.SAME_AS_CONTACT);
        }
        if (common.contains(lower)) {
            return Optional.of(Problem.TOO_COMMON);
        }
        return Optional.empty();
    }

    /** The number of entries in the common-password list. */
    public int commonCount() {
        return common.size();
    }

    private static boolean isContact(String lowerPassword, String phone, String email) {
        if (email != null && lowerPassword.equals(email)) {
            return true;
        }
        if (phone != null && phone.length() == 14) {
            // +8801712345678, 8801712345678 and 01712345678
            return lowerPassword.equals(phone)
                    || lowerPassword.equals(phone.substring(1))
                    || lowerPassword.equals("0" + phone.substring(4));
        }
        return false;
    }
}
