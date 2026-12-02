package com.bharath.flightreservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.bharath.flightreservation.entities.AppUser;
import com.bharath.flightreservation.repos.UserRepository;

/** Registration (POST /auth/register) and logging in with a stored user. */
@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@BeforeEach
	void clearUsers() {
		userRepository.deleteAll();
	}

	private ResultActions register(String username, String password) throws Exception {
		return mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
	}

	@Test
	void registerStoresABcryptHashAndNeverReturnsIt() throws Exception {
		register("Thabo", "correct horse battery")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.username").value("thabo"))
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		AppUser stored = userRepository.findByUsername("thabo").orElseThrow();
		assertThat(stored.getPasswordHash())
				.isNotEqualTo("correct horse battery")
				.startsWith("$2a$10$")
				.hasSize(60);
		assertThat(passwordEncoder.matches("correct horse battery", stored.getPasswordHash())).isTrue();
	}

	@Test
	void samePasswordGivesDifferentHashesBecauseOfTheSalt() throws Exception {
		register("alice", "same-password").andExpect(status().isCreated());
		register("bob", "same-password").andExpect(status().isCreated());

		assertThat(userRepository.findByUsername("alice").orElseThrow().getPasswordHash())
				.isNotEqualTo(userRepository.findByUsername("bob").orElseThrow().getPasswordHash());
	}

	private ResultActions login(String username, String password) throws Exception {
		return mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
	}

	private static final String LOGIN_FAILED = "Invalid username or password";

	@Test
	void registeredUserCanLogInAndWrongPasswordOrUnknownUserCannot() throws Exception {
		register("thabo", "correct horse battery").andExpect(status().isCreated());

		login("thabo", "correct horse battery").andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("thabo"));
		// Usernames are case-insensitive.
		login("THABO", "correct horse battery").andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("thabo"));
		// Passwords are not. Wrong password and unknown user look the same.
		login("thabo", "Correct horse battery").andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(LOGIN_FAILED));
		login("nobody", "correct horse battery").andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(LOGIN_FAILED));
		login("thabo", "").andExpect(status().isBadRequest());
	}

	@Test
	void disabledUserCannotLogIn() throws Exception {
		register("thabo", "correct horse battery").andExpect(status().isCreated());
		AppUser user = userRepository.findByUsername("thabo").orElseThrow();
		user.setEnabled(false);
		userRepository.save(user);

		// Same message as a wrong password, even with the right one, so it doesn't
		// reveal that the account exists.
		login("thabo", "correct horse battery").andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(LOGIN_FAILED));
		login("thabo", "wrong").andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(LOGIN_FAILED));
	}

	@Test
	void duplicateUsernameIsRejectedIgnoringCase() throws Exception {
		register("thabo", "correct horse battery").andExpect(status().isCreated());

		register("Thabo", "another password")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Username is already taken"));
		assertThat(userRepository.count()).isEqualTo(1);
	}

	@Test
	void invalidRegistrationsAreRejected() throws Exception {
		register("ab", "correct horse battery").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message", containsString("username")));
		register("thabo smith", "correct horse battery").andExpect(status().isBadRequest());
		register("thabo", "short").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message", containsString("password")));
		mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest());

		// 40 x "é" = 40 characters (passes @Size) but 80 bytes (over BCrypt's 72).
		register("thabo", "é".repeat(40)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("password must be at most 72 bytes"));

		assertThat(userRepository.count()).isZero();
	}

	@Test
	void validationErrorsNeverEchoThePassword() throws Exception {
		register("x", "super-secret-value")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message", not(containsString("super-secret-value"))));
	}
}
