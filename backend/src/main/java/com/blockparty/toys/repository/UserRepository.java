package com.blockparty.toys.repository;

import com.blockparty.toys.model.AppUser;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmail(String email);
    Optional<AppUser> findByToken(String token);
    Optional<AppUser> findFirstByPhone(String phone);
}
