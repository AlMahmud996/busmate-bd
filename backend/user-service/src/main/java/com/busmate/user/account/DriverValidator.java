package com.busmate.user.account;

import com.busmate.user.web.ApiExceptionHandler.FieldProblem;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Checks and cleans the data for a new driver account (docs/api/user-service.md,
 * sections 4 and 5). A driver has a phone number and no email, so the phone is
 * required here. Every problem is reported at once, in field order, with the JSON
 * field names.
 */
public final class DriverValidator {

    private static final String PHONE_MESSAGE = "must be a Bangladesh mobile number, for example 01712345678";

    private final PasswordPolicy passwordPolicy;

    public DriverValidator(PasswordPolicy passwordPolicy) {
        this.passwordPolicy = passwordPolicy;
    }

    /** The values to store: name trimmed, phone as +8801XXXXXXXXX. */
    public record Cleaned(String fullName, String phone) {
    }

    /** Either the cleaned values and no problems, or no cleaned values and at least one problem. */
    public record Result(Cleaned cleaned, List<FieldProblem> problems) {

        public boolean isValid() {
            return problems.isEmpty();
        }
    }

    public Result validate(String fullName, String phone, String password) {
        List<FieldProblem> problems = new ArrayList<>();

        String name = FullNames.clean(fullName);
        if (!FullNames.isValid(name)) {
            problems.add(new FieldProblem("full_name", FullNames.MESSAGE));
        }

        String cleanPhone = null;
        if (phone == null || phone.isBlank()) {
            problems.add(new FieldProblem("phone", "is required"));
        } else {
            Optional<String> normalized = Contacts.normalizePhone(phone);
            if (normalized.isPresent()) {
                cleanPhone = normalized.get();
            } else {
                problems.add(new FieldProblem("phone", PHONE_MESSAGE));
            }
        }

        if (password == null) {
            problems.add(new FieldProblem("password", "is required"));
        } else {
            passwordPolicy.check(password, cleanPhone, null)
                    .ifPresent(problem -> problems.add(
                            new FieldProblem("password", RegistrationValidator.passwordMessage(problem))));
        }

        if (!problems.isEmpty()) {
            return new Result(null, List.copyOf(problems));
        }
        return new Result(new Cleaned(name, cleanPhone), List.of());
    }
}
