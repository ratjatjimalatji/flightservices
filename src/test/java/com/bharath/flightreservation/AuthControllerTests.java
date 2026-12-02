package com.bharath.flightreservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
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

	/**
	 * Books a flight that doesn't exist. 404 means the login worked and the role
	 * allowed it (the request reached the controller); 401 means the login failed.
	 */
	private ResultActions bookAs(String username, String password) throws Exception {
		return mvc.perform(post("/reservations").with(httpBasic(username, password))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"flightId\":999999,\"passengerFirstName\":\"A\",\"passengerLastName\":\"B\"}"));
	}

	@Test
	void registeredUserCanLogInAndWrongPasswordOrUnknownUserCannot() throws Exception {
		register("thabo", "correct horse battery").andExpect(status().isCreated());

		bookAs("thabo", "correct horse battery").andExpect(status().isNotFound());
		// Usernames are case-insensitive.
		bookAs("THABO", "correct horse battery").andExpect(status().isNotFound());
		// Passwords are not.
		bookAs("thabo", "Correct horse battery").andExpect(status().isUnauthorized());
		bookAs("nobody", "correct horse battery").andExpect(status().isUnauthorized());
	}

	@Test
	void disabledUserCannotLogIn() throws Exception {
		register("thabo", "correct horse battery").andExpect(status().isCreated());
		AppUser user = userRepository.findByUsername("thabo").orElseThrow();
		user.setEnabled(false);
		userRepository.save(user);

		bookAs("thabo", "correct horse battery").andExpect(status().isUnauthorized());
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
