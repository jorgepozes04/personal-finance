package com.personalfinance.user.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.personalfinance.user.model.User;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** Compares {@code lower(email)}, the expression of the unique index, so the index is used. */
    @Query("SELECT u FROM User u WHERE lower(u.email) = :email")
    Optional<User> findByEmail(@Param("email") String normalizedEmail);
}
