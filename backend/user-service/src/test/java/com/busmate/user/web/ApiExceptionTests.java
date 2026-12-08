package com.busmate.user.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.busmate.user.web.ApiExceptionHandler.FieldProblem;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ApiExceptionTests {

    @Test
    void theFixedErrorsHaveTheContractStatusAndCode() {
        assertEquals(409, ApiException.accountExists().status());
        assertEquals("ACCOUNT_EXISTS", ApiException.accountExists().code());
        assertEquals(401, ApiException.invalidCredentials().status());
        assertEquals("INVALID_CREDENTIALS", ApiException.invalidCredentials().code());
        assertEquals(401, ApiException.refreshInvalid().status());
        assertEquals("REFRESH_INVALID", ApiException.refreshInvalid().code());
        assertEquals(List.of(), ApiException.accountExists().errors());
    }

    @Test
    void aSingleFieldProblemIsAOneEntryList() {
        ApiException error = ApiException.validation("password", "is too common");

        assertEquals(422, error.status());
        assertEquals("VALIDATION_FAILED", error.code());
        assertEquals("Validation failed", error.title());
        assertEquals("One or more fields are invalid.", error.getMessage());
        assertEquals(List.of(new FieldProblem("password", "is too common")), error.errors());
    }

    @Test
    void severalFieldProblemsKeepTheirOrderAndAreCopied() {
        List<FieldProblem> problems = new ArrayList<>(List.of(
                new FieldProblem("full_name", "a"), new FieldProblem("phone", "b")));

        ApiException error = ApiException.validation(problems);
        problems.add(new FieldProblem("email", "c"));

        assertEquals(422, error.status());
        assertEquals("VALIDATION_FAILED", error.code());
        assertEquals(List.of(new FieldProblem("full_name", "a"), new FieldProblem("phone", "b")), error.errors());
        assertThrows(UnsupportedOperationException.class, () -> error.errors().add(new FieldProblem("x", "y")));
    }
}
