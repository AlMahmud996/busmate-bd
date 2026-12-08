package com.busmate.user.account;

import com.busmate.user.domain.AccountStatus;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * An account as the API shows it (docs/api/user-service.md, section 4). It never
 * carries the password hash. The time is cut to whole seconds, as in the contract's
 * examples. Missing contact details are written as null, not left out.
 */
public record UserResponse(UUID id, Role role, String fullName, String phone, String email,
                           AccountStatus status, Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getRole(), user.getFullName(), user.getPhone(),
                user.getEmail(), user.getStatus(), user.getCreatedAt().truncatedTo(ChronoUnit.SECONDS));
    }
}
