package com.busmate.user.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.busmate.user.domain.User;
import com.busmate.user.repository.UserRepository;
import com.busmate.user.web.ApiException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Two real threads register the same phone at the same moment. This class is not
 * @Transactional: the accounts are really committed, and are deleted afterwards.
 */
@SpringBootTest
class RegisterConcurrencyTests {

    private static final String PASSWORD = "correct horse battery";

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository users;

    private final List<String> storedPhones = new ArrayList<>();

    @AfterEach
    void deleteWhatTheTestCreated() {
        storedPhones.forEach(phone -> users.findByPhone(phone).ifPresent(users::delete));
    }

    @Test
    void twoRequestsForTheSamePhoneGiveOneAccountAndOneConflict() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 5; round++) {
                String local = randomLocalPhone();
                String stored = "+88" + local;
                storedPhones.add(stored);
                RegisterRequest request = new RegisterRequest("Race Test", local, null, PASSWORD);
                CyclicBarrier start = new CyclicBarrier(2);

                Future<User> first = pool.submit(() -> registerAfter(start, request));
                Future<User> second = pool.submit(() -> registerAfter(start, request));
                List<Object> outcomes = Stream.of(outcome(first), outcome(second)).toList();

                assertThat(outcomes.stream().filter(o -> o instanceof User).count()).isEqualTo(1);
                List<Object> failures = outcomes.stream().filter(o -> !(o instanceof User)).toList();
                assertThat(failures).hasSize(1);
                assertThat(failures.get(0)).isInstanceOf(ApiException.class);
                assertThat(((ApiException) failures.get(0)).code()).isEqualTo("ACCOUNT_EXISTS");
                assertThat(users.findByPhone(stored)).isPresent();
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private User registerAfter(CyclicBarrier start, RegisterRequest request) throws Exception {
        start.await(10, TimeUnit.SECONDS);
        return authService.register(request);
    }

    /** The created user, or the exception the call ended with. */
    private static Object outcome(Future<User> future) throws Exception {
        try {
            return future.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            return e.getCause();
        }
    }

    private static String randomLocalPhone() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return "01" + (3 + random.nextInt(7)) + String.format("%08d", random.nextInt(100_000_000));
    }
}
