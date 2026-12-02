package com.bharath.flightreservation;

import java.nio.charset.StandardCharsets;

import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bharath.flightreservation.dto.LoginRequest;
import com.bharath.flightreservation.dto.RegisterRequest;
import com.bharath.flightreservation.dto.TokenResponse;
import com.bharath.flightreservation.dto.UserResponse;
import com.bharath.flightreservation.entities.AppUser;
import com.bharath.flightreservation.exception.BadRequestException;
import com.bharath.flightreservation.exception.ConflictException;
import com.bharath.flightreservation.repos.UserRepository;
import com.bharath.flightreservation.security.TokenService;

@RestController
@RequestMapping("/auth")
public class AuthController {

	private static final Logger LOGGER = LoggerFactory.getLogger(AuthController.class);

	/** BCrypt ignores everything after the first 72 bytes of a password. */
	private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final TokenService tokenService;

	public AuthController(UserRepository userRepository, PasswordEncoder passwordEncoder, TokenService tokenService) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.tokenService = tokenService;
	}

	/**
	 * Public: swaps a username and password for a signed token. This is the only
	 * request that carries the password; every other request sends the token.
	 * A wrong password, unknown user or disabled account all give the same 401
	 * (see GlobalExceptionHandler).
	 */
	@PostMapping("/login")
	public TokenResponse login(@Valid @RequestBody LoginRequest request) {
		TokenResponse token = tokenService.login(request.username(), request.password());
		LOGGER.info("Issued token for {}", token.username());
		return token;
	}

	/** Public: creates an account. Log in afterwards with POST /auth/login. */
	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	public UserResponse register(@Valid @RequestBody RegisterRequest request) {
		// @Size counts characters; letters like "é" or emoji take 2-4 bytes each.
		if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
			throw new BadRequestException("password must be at most " + BCRYPT_MAX_PASSWORD_BYTES + " bytes");
		}

		String username = AppUser.normalizeUsername(request.username());
		// Friendly message for the common case. Two simultaneous registrations can both
		// pass this check; the unique key on USERNAME then rejects the second (also 409).
		if (userRepository.existsByUsername(username)) {
			throw new ConflictException("Username is already taken");
		}

		AppUser user = new AppUser();
		user.setUsername(username);
		// One-way hash with a random salt: the same password gives a different hash
		// each time, and the original can't be recovered from it.
		user.setPasswordHash(passwordEncoder.encode(request.password()));
		AppUser saved = userRepository.save(user);

		LOGGER.info("Registered user: {}", saved);
		return UserResponse.from(saved);
	}
}
