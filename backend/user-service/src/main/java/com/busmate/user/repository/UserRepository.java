package com.busmate.user.repository;

import com.busmate.user.domain.AccountStatus;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByPhone(String phone);

    Optional<User> findByEmail(String email);

    boolean existsByPhone(String phone);

    boolean existsByEmail(String email);

    /** One account of a given role that a given user created, or nothing. */
    Optional<User> findByIdAndRoleAndCreatedByUserId(UUID id, Role role, UUID createdByUserId);

    Page<User> findByRoleAndCreatedByUserId(Role role, UUID createdByUserId, Pageable pageable);

    Page<User> findByRoleAndCreatedByUserIdAndStatus(Role role, UUID createdByUserId, AccountStatus status,
                                                     Pageable pageable);
}
