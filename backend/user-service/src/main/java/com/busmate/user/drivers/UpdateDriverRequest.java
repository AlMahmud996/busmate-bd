package com.busmate.user.drivers;

import com.busmate.user.domain.AccountStatus;

/**
 * The body of PATCH /api/v1/users/drivers/{id}. Both fields are optional, and a field
 * that is left out stays as it is.
 */
public record UpdateDriverRequest(String fullName, AccountStatus status) {
}
