package com.busmate.user.auth;

import com.busmate.user.account.RegistrationValidator;
import com.busmate.user.account.UniqueViolations;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.UserRepository;
import com.busmate.user.web.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Registration, and later login, refresh and logout.
 *
 * Methods here are not @Transactional on purpose. Hashing a password takes a few
 * hundred milliseconds and must not hold a database connection. Each repository
 * call is its own short transaction, and the refresh flow relies on that: the
 * revocation after a reused token has to be committed even though the call fails.
 */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final RegistrationValidator validator;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, RegistrationValidator validator) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    /**
     * Creates a passenger account. The unique constraints on phone and email are the
     * only duplicate check, so two requests at the same moment cannot both succeed.
     * The one that loses gets the same 409 as a request that comes later. A database
     * error that is not a unique violation is a bug and is passed on unchanged.
     */
    public User register(RegisterRequest request) {
        RegistrationValidator.Result result = validator.validate(
                request.fullName(), request.phone(), request.email(), request.password());
        if (!result.isValid()) {
            throw ApiException.validation(result.problems());
        }
        RegistrationValidator.Cleaned cleaned = result.cleaned();
        String hash = passwordEncoder.encode(request.password());
        try {
            return users.saveAndFlush(new User(
                    Role.PASSENGER, cleaned.fullName(), cleaned.phone(), cleaned.email(), hash, null));
        } catch (DataIntegrityViolationException e) {
            if (UniqueViolations.isUniqueViolation(e)) {
                throw ApiException.accountExists();
            }
            throw e;
        }
    }
}
