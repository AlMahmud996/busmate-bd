package com.busmate.user.web;

import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns every error into problem details (RFC 9457) with a stable "code" and
 * the correlation id (docs/api/conventions.md, section 5).
 *
 * The log line for an unexpected error has the exception class and the place it
 * was thrown, but not the message: database messages can contain a phone number
 * or an email address, and logs must not (SRS NFR-6).
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private static final AuthenticationTrustResolver TRUST = new AuthenticationTrustResolverImpl();

    public record FieldProblem(String field, String message) {
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> onValidation(MethodArgumentNotValidException ex) {
        List<FieldProblem> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new FieldProblem(toSnakeCase(e.getField()), e.getDefaultMessage()))
                .toList();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(422), "One or more fields are invalid.");
        problem.setTitle("Validation failed");
        return respond(problem, "VALIDATION_FAILED", errors, null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> onUnreadable(HttpMessageNotReadableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(400), "The request body cannot be read.");
        problem.setTitle("Malformed request");
        return respond(problem, "MALFORMED_REQUEST", null, null);
    }

    /** A path variable or query parameter of the wrong type, such as a malformed id. The value is not echoed back. */
    @ExceptionHandler(TypeMismatchException.class)
    public ResponseEntity<ProblemDetail> onTypeMismatch(TypeMismatchException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(400), "A parameter has the wrong type.");
        problem.setTitle("Malformed request");
        return respond(problem, "MALFORMED_REQUEST", null, null);
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> onApi(ApiException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(ex.status()), ex.getMessage());
        problem.setTitle(ex.title());
        return respond(problem, ex.code(), ex.errors().isEmpty() ? null : ex.errors(), null);
    }

    /**
     * Same rule as Spring Security's own filter: a caller who is not logged in is
     * asked to log in (401), a logged-in caller who may not do this is refused (403).
     * The exception message is not sent to the client.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> onAccessDenied(AccessDeniedException ex) {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        if (caller == null || TRUST.isAnonymous(caller)) {
            return unauthenticated();
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(403), "You are not allowed to do this.");
        problem.setTitle("Forbidden");
        return respond(problem, "FORBIDDEN", null, null);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> onAuthentication(AuthenticationException ex) {
        return unauthenticated();
    }

    private static ResponseEntity<ProblemDetail> unauthenticated() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(401), "Authentication is required.");
        problem.setTitle("Unauthenticated");
        return respond(problem, "UNAUTHENTICATED", null, null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> onAnyOther(Exception ex) {
        if (ex instanceof ErrorResponse response) {
            ProblemDetail problem = response.getBody();
            return respond(problem, codeFor(problem.getStatus()), null, response.getHeaders());
        }
        StackTraceElement where = ex.getStackTrace().length > 0 ? ex.getStackTrace()[0] : null;
        log.error("Unhandled {} at {}", ex.getClass().getName(), where);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(500), "An unexpected error occurred.");
        problem.setTitle("Internal error");
        return respond(problem, "INTERNAL_ERROR", null, null);
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem, String code,
                                                         List<FieldProblem> errors, HttpHeaders headers) {
        problem.setProperty("code", code);
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId != null) {
            problem.setProperty("correlation_id", correlationId);
        }
        if (errors != null) {
            problem.setProperty("errors", errors);
        }
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(problem.getStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (headers != null) {
            builder.headers(headers);
        }
        return builder.body(problem);
    }

    /** Codes of docs/api/conventions.md; an unlisted 4xx counts as a malformed request. */
    static String codeFor(int status) {
        return switch (status) {
            case 400 -> "MALFORMED_REQUEST";
            case 401 -> "UNAUTHENTICATED";
            case 403 -> "FORBIDDEN";
            case 404 -> "NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 409 -> "CONFLICT";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            case 422 -> "VALIDATION_FAILED";
            case 429 -> "RATE_LIMITED";
            case 503 -> "DEPENDENCY_UNAVAILABLE";
            default -> status >= 500 ? "INTERNAL_ERROR" : "MALFORMED_REQUEST";
        };
    }

    /** "fullName" becomes "full_name", so field names match the JSON the client sent. */
    static String toSnakeCase(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }
}
