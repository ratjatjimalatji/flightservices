package com.bharath.flightreservation.security;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.bharath.flightreservation.entities.AppUser;
import com.bharath.flightreservation.repos.UserRepository;

/**
 * How Spring Security finds a user during login.
 *
 * On every HTTP Basic request, Spring's DaoAuthenticationProvider:
 *   1. calls loadUserByUsername(name from the Authorization header),
 *   2. asks the PasswordEncoder whether the sent password matches the stored hash,
 *   3. checks the account is enabled.
 * The authorities returned here (the user's role) are what hasRole(...) checks later.
 * This class only does step 1; it never compares passwords itself.
 *
 * Because this bean exists, Spring Boot no longer creates the default "user"
 * with a generated password.
 */
@Service
public class DatabaseUserDetailsService implements UserDetailsService {

	private final UserRepository userRepository;

	public DatabaseUserDetailsService(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	public UserDetails loadUserByUsername(String username) {
		AppUser user = userRepository.findByUsername(AppUser.normalizeUsername(username))
				// Spring turns this into a generic "Bad credentials" 401, so a caller can't
				// tell "no such user" from "wrong password". It also hashes a dummy password
				// in this case, so the response time doesn't give it away either.
				.orElseThrow(() -> new UsernameNotFoundException("User not found"));

		return User.withUsername(user.getUsername())
				.password(user.getPasswordHash())
				.disabled(!user.isEnabled())
				// roles("AGENT") becomes the authority "ROLE_AGENT".
				.roles(user.getRole().name())
				.build();
	}
}
