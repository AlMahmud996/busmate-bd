package com.busmate.user.drivers;

import com.busmate.user.domain.AccountStatus;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * A driver account as the API shows it (docs/api/user-service.md, section 4): no email,
 * no password hash, and no id of the operator. The time is cut to whole seconds.
 */
public record DriverResponse(UUID id, Role role, String fullName, String phone, AccountStatus status,
                             Instant createdAt) {

    public static DriverResponse from(User user) {
        return new DriverResponse(user.getId(), user.getRole(), user.getFullName(), user.getPhone(),
                user.getStatus(), user.getCreatedAt().truncatedTo(ChronoUnit.SECONDS));
    }
}
