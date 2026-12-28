package com.busmate.user.drivers;

import com.busmate.user.account.DriverValidator;
import com.busmate.user.account.FullNames;
import com.busmate.user.account.PasswordPolicy;
import com.busmate.user.account.UniqueViolations;
import com.busmate.user.domain.AccountStatus;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.UserRepository;
import com.busmate.user.token.RefreshTokenService;
import com.busmate.user.web.ApiException;
import com.busmate.user.web.ApiExceptionHandler.FieldProblem;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Driver accounts, which belong to the operator who created them (docs/api/user-service.md,
 * section 4). An operator sees and changes only its own drivers. For any other driver, and
 * for an id that does not exist, the answer is the same 404, so nothing leaks.
 *
 * Methods here are not @Transactional on purpose, as in AuthService: hashing a password
 * takes a few hundred milliseconds and must not hold a database connection.
 */
@Service
public class DriverService {

    private static final int MAX_PAGE_SIZE = 100;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final DriverValidator validator;
    private final RefreshTokenService refreshTokens;

    public DriverService(UserRepository users, PasswordEncoder passwordEncoder, PasswordPolicy passwordPolicy,
                         RefreshTokenService refreshTokens) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.validator = new DriverValidator(passwordPolicy);
        this.refreshTokens = refreshTokens;
    }

    /** Creates a driver for the operator. As at registration, the unique constraint is the only duplicate check. */
    public User create(UUID operatorId, String fullName, String phone, String password) {
        DriverValidator.Result result = validator.validate(fullName, phone, password);
        if (!result.isValid()) {
            throw ApiException.validation(result.problems());
        }
        DriverValidator.Cleaned cleaned = result.cleaned();
        String hash = passwordEncoder.encode(password);
        try {
            return users.saveAndFlush(new User(Role.DRIVER, cleaned.fullName(), cleaned.phone(), null, hash, operatorId));
        } catch (DataIntegrityViolationException e) {
            if (UniqueViolations.isUniqueViolation(e)) {
                throw ApiException.accountExists();
            }
            throw e;
        }
    }

    /** The operator's own drivers, newest first, optionally only those with one status. */
    public Page<User> list(UUID operatorId, AccountStatus status, int page, int size) {
        requireValidPaging(page, size);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        return status == null
                ? users.findByRoleAndCreatedByUserId(Role.DRIVER, operatorId, pageable)
                : users.findByRoleAndCreatedByUserIdAndStatus(Role.DRIVER, operatorId, status, pageable);
    }

    /**
     * Changes the name and/or the status of one of the operator's drivers. Disabling a
     * driver also ends the driver's sessions. A field that is left out stays as it is.
     */
    public User update(UUID operatorId, UUID driverId, String fullName, AccountStatus status) {
        User driver = users.findByIdAndRoleAndCreatedByUserId(driverId, Role.DRIVER, operatorId)
                .orElseThrow(ApiException::notFound);
        if (fullName != null) {
            String name = FullNames.clean(fullName);
            if (!FullNames.isValid(name)) {
                throw ApiException.validation("full_name", FullNames.MESSAGE);
            }
            driver.setFullName(name);
        }
        if (status != null) {
            driver.setStatus(status);
        }
        User saved = users.saveAndFlush(driver);
        if (status == AccountStatus.DISABLED) {
            refreshTokens.revokeAll(driverId, RefreshTokenService.RevokeReason.DISABLED);
        }
        return saved;
    }

    /**
     * Whether the account is an active driver created by that operator. Anything else,
     * including an id that does not exist, is just false: this answers Trip Service and
     * gives away nothing.
     */
    public boolean isActiveDriverOf(UUID driverId, UUID operatorId) {
        return users.findByIdAndRoleAndCreatedByUserId(driverId, Role.DRIVER, operatorId)
                .filter(driver -> driver.getStatus() == AccountStatus.ACTIVE)
                .isPresent();
    }

    private static void requireValidPaging(int page, int size) {
        List<FieldProblem> problems = new ArrayList<>();
        if (page < 0) {
            problems.add(new FieldProblem("page", "must be 0 or more"));
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            problems.add(new FieldProblem("size", "must be 1 to " + MAX_PAGE_SIZE));
        }
        if (!problems.isEmpty()) {
            throw ApiException.validation(problems);
        }
    }
}
