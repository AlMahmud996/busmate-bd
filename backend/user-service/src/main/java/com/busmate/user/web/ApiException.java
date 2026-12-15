package com.busmate.user.web;

import com.busmate.user.web.ApiExceptionHandler.FieldProblem;
import java.util.List;

/**
 * An error the service raises on purpose. ApiExceptionHandler turns it into
 * problem details with this status and this stable code (docs/api/conventions.md,
 * section 5, and docs/api/user-service.md, section 8).
 *
 * The message is shown to the caller, so it must never hold personal data and
 * must not say more than the contract allows (for example, which of phone,
 * email or password was wrong at login).
 */
public class ApiException extends RuntimeException {

    private final int status;
    private final String code;
    private final String title;
    private final List<FieldProblem> errors;

    public ApiException(int status, String code, String title, String message, List<FieldProblem> errors) {
        super(message);
        this.status = status;
        this.code = code;
        this.title = title;
        this.errors = errors == null ? List.of() : List.copyOf(errors);
    }

    /** 409: the phone or the email is already registered. */
    public static ApiException accountExists() {
        return new ApiException(409, "ACCOUNT_EXISTS", "Account exists",
                "An account with this phone number or email address already exists.", null);
    }

    /** 401: login failed, or the current password is wrong. One answer for every cause. */
    public static ApiException invalidCredentials() {
        return new ApiException(401, "INVALID_CREDENTIALS", "Invalid credentials",
                "The credentials are not correct.", null);
    }

    /** 401: the refresh token is missing, expired, revoked or reused. One answer for every cause. */
    public static ApiException refreshInvalid() {
        return new ApiException(401, "REFRESH_INVALID", "Invalid refresh token",
                "The refresh token is missing, expired or no longer valid.", null);
    }

    /** 404: there is no such thing, or it belongs to somebody else. The same answer for both, so nothing leaks. */
    public static ApiException notFound() {
        return new ApiException(404, "NOT_FOUND", "Not found",
                "The resource does not exist.", null);
    }

    /** 422 for a rule that bean validation cannot express, with the same body shape as the automatic one. */
    public static ApiException validation(String field, String message) {
        return validation(List.of(new FieldProblem(field, message)));
    }

    /** 422 with several field problems at once, in the same body shape as the automatic validation error. */
    public static ApiException validation(List<FieldProblem> problems) {
        return new ApiException(422, "VALIDATION_FAILED", "Validation failed",
                "One or more fields are invalid.", problems);
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public String title() {
        return title;
    }

    /** The field problems, empty when there are none. */
    public List<FieldProblem> errors() {
        return errors;
    }
}
