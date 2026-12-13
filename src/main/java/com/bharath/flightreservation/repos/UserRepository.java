package com.bharath.flightreservation.repos;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bharath.flightreservation.entities.AppUser;

public interface UserRepository extends JpaRepository<AppUser, Long> {

	/** Expects a username already passed through {@link AppUser#normalizeUsername}. */
	Optional<AppUser> findByUsername(String username);

	boolean existsByUsername(String username);
}
