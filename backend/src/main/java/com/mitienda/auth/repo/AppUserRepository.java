package com.mitienda.auth.repo;

import java.util.Optional;

import com.mitienda.auth.domain.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

	Optional<AppUser> findByPhone(String phone);

	boolean existsByPhone(String phone);

	boolean existsByEmail(String email);

}
