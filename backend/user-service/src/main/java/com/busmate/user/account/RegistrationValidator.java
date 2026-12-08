package com.busmate.user.account;

import com.busmate.user.account.PasswordPolicy.Problem;
import com.busmate.user.web.ApiExceptionHandler.FieldProblem;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Checks and cleans a registration request (docs/api/user-service.md, sections 4
 * and 5) and collects every problem at once, so a form can show them all. The
 * field names in the problems are the JSON names the client sent (snake_case).
 * A phone or email that is empty or only spaces counts as not given.
 */
public final class RegistrationValidator {

    private static final int NAME_MIN = 2;
    private static final int NAME_MAX = 100;
    private static final int EMAIL_MAX = 254;

    // Something@domain.tld without spaces. v1 has no confirmation email, so nothing stricter helps.
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final PasswordPolicy passwordPolicy;

    public RegistrationValidator(PasswordPolicy passwordPolicy) {
        this.passwordPolicy = passwordPolicy;
    }

    /** The values to store: name trimmed, phone as +8801XXXXXXXXX, email lower-cased. Phone or email may be null. */
    public record Cleaned(String fullName, String phone, String email) {
    }

    /** Either the cleaned values and no problems, or no cleaned values and at least one problem. */
    public record Result(Cleaned cleaned, List<FieldProblem> problems) {

        public boolean isValid() {
            return problems.isEmpty();
        }
    }

    public Result validate(String fullName, String phone, String email, String password) {
        List<FieldProblem> problems = new ArrayList<>();

        String name = fullName == null ? "" : fullName.strip();
        int nameLength = name.codePointCount(0, name.length());
        if (nameLength < NAME_MIN || nameLength > NAME_MAX) {
            problems.add(new FieldProblem("full_name", "must be " + NAME_MIN + " to " + NAME_MAX + " characters"));
        }

        String phoneGiven = blankToNull(phone);
        String cleanPhone = null;
        if (phoneGiven != null) {
            Optional<String> normalized = Contacts.normalizePhone(phoneGiven);
            if (normalized.isPresent()) {
                cleanPhone = normalized.get();
            } else {
                problems.add(new FieldProblem("phone", "must be a Bangladesh mobile number, for example 01712345678"));
            }
        }

        String cleanEmail = Contacts.normalizeEmail(blankToNull(email));
        if (cleanEmail != null) {
            if (cleanEmail.length() > EMAIL_MAX) {
                problems.add(new FieldProblem("email", "must be at most " + EMAIL_MAX + " characters"));
            } else if (!EMAIL.matcher(cleanEmail).matches()) {
                problems.add(new FieldProblem("email", "must be a valid email address"));
            }
        }

        if (phoneGiven == null && cleanEmail == null) {
            String message = "provide a phone number or an email address";
            problems.add(new FieldProblem("phone", message));
            problems.add(new FieldProblem("email", message));
        }

        if (password == null) {
            problems.add(new FieldProblem("password", "is required"));
        } else {
            passwordPolicy.check(password, cleanPhone, cleanEmail)
                    .ifPresent(problem -> problems.add(new FieldProblem("password", passwordMessage(problem))));
        }

        if (!problems.isEmpty()) {
            return new Result(null, List.copyOf(problems));
        }
        return new Result(new Cleaned(name, cleanPhone, cleanEmail), List.of());
    }

    private static String passwordMessage(Problem problem) {
        return switch (problem) {
            case TOO_SHORT -> "must be at least " + PasswordPolicy.MIN_CHARACTERS + " characters";
            case TOO_LONG -> "must be at most " + PasswordPolicy.MAX_BYTES + " bytes in UTF-8";
            case SAME_AS_CONTACT -> "must not be the same as the phone number or the email address";
            case TOO_COMMON -> "is too common";
        };
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
