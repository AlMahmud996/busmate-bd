package com.busmate.user.account;

import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Tells a unique-constraint violation (PostgreSQL SQLState 23505) from other
 * database errors, such as a failed CHECK (23514). Only the first means "this
 * phone or email is taken". The others are bugs and must not be reported as 409.
 */
public final class UniqueViolations {

    private static final String UNIQUE_VIOLATION = "23505";

    private UniqueViolations() {
    }

    /** Looks through the whole chain of causes. A loop in the chain cannot hang it. */
    public static boolean isUniqueViolation(Throwable error) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable current = error; current != null && seen.add(current); current = current.getCause()) {
            if (current instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
