package com.busmate.user.account;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class UniqueViolationsTests {

    @Test
    void aUniqueViolationIsRecognized() {
        assertTrue(UniqueViolations.isUniqueViolation(new SQLException("duplicate key", "23505")));
    }

    @Test
    void itIsFoundDeepInsideWrappingExceptions() {
        SQLException sql = new SQLException("duplicate key", "23505");
        RuntimeException hibernate = new RuntimeException("constraint violation", sql);
        RuntimeException spring = new IllegalStateException("data integrity violation", hibernate);

        assertTrue(UniqueViolations.isUniqueViolation(spring));
    }

    @Test
    void aFailedCheckConstraintIsNotAUniqueViolation() {
        SQLException check = new SQLException("check constraint", "23514");

        assertFalse(UniqueViolations.isUniqueViolation(check));
        assertFalse(UniqueViolations.isUniqueViolation(new RuntimeException("wrapped", check)));
    }

    @Test
    void anErrorWithoutAnSqlExceptionIsNotOne() {
        assertFalse(UniqueViolations.isUniqueViolation(new RuntimeException("something else")));
        assertFalse(UniqueViolations.isUniqueViolation(null));
        assertFalse(UniqueViolations.isUniqueViolation(new SQLException("no state")));
    }

    @Test
    void aLoopInTheCauseChainDoesNotHang() {
        Exception first = new Exception("first");
        Exception second = new Exception("second");
        first.initCause(second);
        second.initCause(first);

        assertFalse(UniqueViolations.isUniqueViolation(first));
    }
}
