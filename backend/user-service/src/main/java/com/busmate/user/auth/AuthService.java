package com.busmate.user.auth;

import com.busmate.user.account.Contacts;
import com.busmate.user.account.PasswordPolicy;
import com.busmate.user.account.RegistrationValidator;
import com.busmate.user.account.UniqueViolations;
import com.busmate.user.domain.AccountStatus;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.UserRepository;
import com.busmate.user.token.JwtService;
import com.busmate.user.token.RefreshTokenService;
import com.busmate.user.web.ApiException;
import com.busmate.user.web.ApiExceptionHandler.FieldProblem;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Registration and login, and later refresh and logout.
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
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokens;

    /** What an unknown account is checked against, so that it costs as much time as a real one. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, RegistrationValidator validator,
                       JwtService jwtService, RefreshTokenService refreshTokens) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
        this.jwtService = jwtService;
        this.refreshTokens = refreshTokens;
        this.dummyHash = passwordEncoder.encode("a password that nobody has");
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

    /**
     * Checks a phone or email and a password, and issues the tokens. Every failure gives
     * the same 401: an unknown account, a wrong password, a disabled account and an
     * identifier that is neither a phone nor an email. Exactly one BCrypt check runs in
     * every case, so the time does not tell an unknown account from a wrong password.
     */
    public LoginResult login(String identifier, String password) {
        requireBoth(identifier, password);
        Optional<User> account = findAccount(identifier);
        String hash = account.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordMatches = fitsBcrypt(password) && passwordEncoder.matches(password, hash);
        if (account.isEmpty() || !passwordMatches || account.get().getStatus() != AccountStatus.ACTIVE) {
            throw ApiException.invalidCredentials();
        }
        User user = account.get();
        JwtService.AccessToken accessToken = jwtService.issueAccessToken(user.getId(), user.getRole(), user.getFullName());
        RefreshTokenService.IssuedToken refreshToken = refreshTokens.issue(user.getId());
        return new LoginResult(user, accessToken, refreshToken);
    }

    private static void requireBoth(String identifier, String password) {
        List<FieldProblem> problems = new ArrayList<>();
        if (identifier == null || identifier.isBlank()) {
            problems.add(new FieldProblem("identifier", "is required"));
        }
        if (password == null || password.isEmpty()) {
            problems.add(new FieldProblem("password", "is required"));
        }
        if (!problems.isEmpty()) {
            throw ApiException.validation(problems);
        }
    }

    /** An identifier with an @ is an email. Anything else has to be a phone number. */
    private Optional<User> findAccount(String identifier) {
        String trimmed = identifier.strip();
        if (trimmed.contains("@")) {
            return users.findByEmail(Contacts.normalizeEmail(trimmed));
        }
        return Contacts.normalizePhone(trimmed).flatMap(users::findByPhone);
    }

    /**
     * A stored password is never longer than 72 bytes, so a longer one cannot match.
     * Skipping the check for it does not depend on the account, so it leaks nothing.
     */
    private static boolean fitsBcrypt(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= PasswordPolicy.MAX_BYTES;
    }

    /** The account and the two tokens issued for it. The tokens print without their values. */
    public record LoginResult(User user, JwtService.AccessToken accessToken, RefreshTokenService.IssuedToken refreshToken) {
    }
}
