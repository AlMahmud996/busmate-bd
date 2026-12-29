package com.busmate.user.profile;

import com.busmate.user.account.FullNames;
import com.busmate.user.account.PasswordPolicy;
import com.busmate.user.account.RegistrationValidator;
import com.busmate.user.domain.User;
import com.busmate.user.repository.UserRepository;
import com.busmate.user.token.RefreshTokenService;
import com.busmate.user.web.ApiException;
import com.busmate.user.web.ApiExceptionHandler.FieldProblem;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * The signed-in user's own account: read it, change the name, change the password.
 *
 * Methods here are not @Transactional on purpose, as in AuthService: hashing a password
 * takes a few hundred milliseconds and must not hold a database connection.
 */
@Service
public class ProfileService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final RefreshTokenService refreshTokens;

    public ProfileService(UserRepository users, PasswordEncoder passwordEncoder, PasswordPolicy passwordPolicy,
                          RefreshTokenService refreshTokens) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.refreshTokens = refreshTokens;
    }

    public User get(UUID userId) {
        // A valid token for an account that is gone is answered like any other bad token.
        return users.findById(userId).orElseThrow(() -> new BadCredentialsException("no account for this token"));
    }

    /** Changes the name. Phone and email cannot be changed in v1, because nothing could verify a new one. */
    public User rename(UUID userId, String fullName) {
        String name = FullNames.clean(fullName);
        if (!FullNames.isValid(name)) {
            throw ApiException.validation("full_name", FullNames.MESSAGE);
        }
        User user = get(userId);
        user.setFullName(name);
        return users.saveAndFlush(user);
    }

    /**
     * Changes the password and ends every session: all refresh tokens are revoked. The
     * access token in use keeps working until it expires. A wrong current password is the
     * same 401 as a failed login. The new password has to pass the same rules as at
     * registration, checked against this account's own phone and email.
     */
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        requireBoth(currentPassword, newPassword);
        User user = get(userId);
        boolean currentMatches = fitsBcrypt(currentPassword)
                && passwordEncoder.matches(currentPassword, user.getPasswordHash());
        if (!currentMatches) {
            throw ApiException.invalidCredentials();
        }
        passwordPolicy.check(newPassword, user.getPhone(), user.getEmail()).ifPresent(problem -> {
            throw ApiException.validation("new_password", RegistrationValidator.passwordMessage(problem));
        });
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        users.saveAndFlush(user);
        refreshTokens.revokeAll(userId, RefreshTokenService.RevokeReason.PASSWORD_CHANGED);
    }

    private static void requireBoth(String currentPassword, String newPassword) {
        List<FieldProblem> problems = new ArrayList<>();
        if (currentPassword == null || currentPassword.isEmpty()) {
            problems.add(new FieldProblem("current_password", "is required"));
        }
        if (newPassword == null || newPassword.isEmpty()) {
            problems.add(new FieldProblem("new_password", "is required"));
        }
        if (!problems.isEmpty()) {
            throw ApiException.validation(problems);
        }
    }

    /** A stored password is never longer than 72 bytes, so a longer one cannot match. */
    private static boolean fitsBcrypt(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= PasswordPolicy.MAX_BYTES;
    }
}
