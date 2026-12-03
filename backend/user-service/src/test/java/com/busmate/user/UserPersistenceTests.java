package com.busmate.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.busmate.user.domain.AccountStatus;
import com.busmate.user.domain.RefreshToken;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.RefreshTokenRepository;
import com.busmate.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class UserPersistenceTests {

    @Autowired
    private UserRepository users;

    @Autowired
    private RefreshTokenRepository tokens;

    @Autowired
    private EntityManager em;

    private User passenger(String phone, String email) {
        return new User(Role.PASSENGER, "Test Passenger", phone, email, "x".repeat(60), null);
    }

    @Test
    void savesAndReloadsPassenger() {
        UUID id = users.saveAndFlush(passenger("+8801712345678", "a@example.com")).getId();
        em.clear();

        User found = users.findById(id).orElseThrow();
        assertThat(found.getRole()).isEqualTo(Role.PASSENGER);
        assertThat(found.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(users.findByPhone("+8801712345678")).isPresent();
    }

    @Test
    void rejectsDuplicatePhone() {
        users.saveAndFlush(passenger("+8801712345678", null));
        assertThrows(DataIntegrityViolationException.class,
                () -> users.saveAndFlush(passenger("+8801712345678", "b@example.com")));
    }

    @Test
    void rejectsBadPhoneFormat() {
        assertThrows(DataIntegrityViolationException.class,
                () -> users.saveAndFlush(passenger("01712345678", null)));
    }

    @Test
    void rejectsDriverWithoutCreator() {
        User driver = new User(Role.DRIVER, "Test Driver", "+8801812345678", null, "x".repeat(60), null);
        assertThrows(DataIntegrityViolationException.class, () -> users.saveAndFlush(driver));
    }

    @Test
    void savesAndFindsRefreshTokenByHash() {
        UUID userId = users.saveAndFlush(passenger("+8801912345678", null)).getId();
        byte[] hash = new byte[32];
        hash[0] = 7;
        tokens.saveAndFlush(new RefreshToken(userId, hash, Instant.now().plus(7, ChronoUnit.DAYS)));
        em.clear();

        RefreshToken found = tokens.findByTokenHash(hash).orElseThrow();
        assertThat(found.getUserId()).isEqualTo(userId);
        assertThat(found.getRevokedAt()).isNull();
    }

    @Test
    void rejectsTokenHashOfWrongLength() {
        UUID userId = users.saveAndFlush(passenger("+8801612345678", null)).getId();
        RefreshToken bad = new RefreshToken(userId, new byte[16], Instant.now().plus(7, ChronoUnit.DAYS));
        assertThrows(DataIntegrityViolationException.class, () -> tokens.saveAndFlush(bad));
    }
}
