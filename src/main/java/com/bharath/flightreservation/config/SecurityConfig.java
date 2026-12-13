package com.bharath.flightreservation.config;

import static org.springframework.security.config.Customizer.withDefaults;

import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Who may call what. Security runs as a chain of servlet filters in front of the
 * controllers, so a request rejected here never reaches them.
 *
 * Spring Security 7 (Spring Boot 4): a SecurityFilterChain bean with the lambda DSL
 * and authorizeHttpRequests (WebSecurityConfigurerAdapter and authorizeRequests are gone).
 */
@Configuration
// Turns on @PreAuthorize: Spring wraps those beans in a proxy that checks the
// expression before the method runs and throws AccessDeniedException (403) if it fails.
@EnableMethodSecurity
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
			// Uses the CorsConfigurationSource bean below. CORS must be handled
			// inside the security chain: the browser's preflight OPTIONS request has
			// no credentials, so it would otherwise be rejected with 401.
			.cors(withDefaults())

			// URL rules draw the broad lines: which roles may use which part of the API.
			// Finer business rules live on the controller methods as @PreAuthorize.
			// Rules are checked top to bottom; the first match wins. Each hasRole names
			// the lowest role allowed; higher roles inherit it (see roleHierarchy()).
			.authorizeHttpRequests(auth -> auth
				// --- Public ---
				// Load-balancer health check.
				.requestMatchers(EndpointRequest.to(HealthEndpoint.class)).permitAll()
				// Flight search and details: the game shows them before login.
				.requestMatchers(HttpMethod.GET, "/flights", "/flights/*").permitAll()
				// Anyone can create an account (always as CUSTOMER) and log in.
				.requestMatchers(HttpMethod.POST, "/auth/register", "/auth/login").permitAll()
				// Spring Boot renders errors (e.g. a 400 from a ResponseStatusException) by
				// forwarding to /error, and that forward is authorized too. Without this a
				// bad public request would come back as 401 instead of its real status.
				.requestMatchers("/error").permitAll()

				// --- Admin ---
				.requestMatchers("/flights", "/flights/**").hasRole("ADMIN")
				.requestMatchers("/admin/**").hasRole("ADMIN")
				// Other actuator endpoints (e.g. info) can reveal internals.
				.requestMatchers(EndpointRequest.toAnyEndpoint()).hasRole("ADMIN")

				// --- Staff ---
				.requestMatchers("/passengers", "/passengers/**").hasRole("AGENT")

				// Cancelling a reservation is a staff action.
				.requestMatchers(HttpMethod.DELETE, "/reservations/**").hasRole("AGENT")

				// --- Customers ---
				// Booking, viewing and checking in. A URL rule can only say "customers may
				// call this"; which reservation they may see is decided per record in
				// ReservationRestController (ownership check), because the URL doesn't
				// know who owns reservation 42.
				.requestMatchers("/reservations", "/reservations/**").hasRole("CUSTOMER")

				// Default deny: a new endpoint stays closed until a rule above opens it.
				// (Since anyone can register, "authenticated" would mean "anyone".)
				.anyRequest().denyAll())

			// CSRF is an attack where another site makes the victim's browser send a
			// request, and the browser attaches the victim's cookies automatically.
			// This API keeps no cookies: there is no session and no form login, and
			// clients send a token in the Authorization header on every request,
			// which a browser never adds by itself to a cross-site request. With
			// nothing for an attacker to ride on, CSRF tokens add no protection.
			// If cookie-based login is ever added, CSRF protection must come back.
			.csrf(csrf -> csrf.disable())
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

			// Every request except the public ones must carry "Authorization: Bearer <JWT>"
			// from POST /auth/login. Spring checks the token (JwtConfig.jwtDecoder) and
			// builds the user from it (JwtConfig.jwtAuthenticationConverter). A missing or
			// bad token gets 401 with "WWW-Authenticate: Bearer", which, unlike Basic,
			// doesn't make browsers pop up a password dialog.
			// HTTP Basic is gone: the password is only ever sent to /auth/login.
			.oauth2ResourceServer(oauth2 -> oauth2.jwt(withDefaults()));
		return http.build();
	}

	/**
	 * ADMIN can do everything AGENT can, and AGENT everything CUSTOMER can.
	 * Used by both the URL rules and @PreAuthorize, so hasRole("AGENT") also
	 * lets ADMIN in without listing every role in every rule.
	 */
	@Bean
	public static RoleHierarchy roleHierarchy() {
		return RoleHierarchyImpl.withDefaultRolePrefix()
				.role("ADMIN").implies("AGENT")
				.role("AGENT").implies("CUSTOMER")
				.build();
	}

	/**
	 * Hashes passwords on register and checks them on login. BCrypt is slow on
	 * purpose (strength 10 = 2^10 rounds, roughly 50-100 ms), so stolen hashes are
	 * expensive to brute-force, and it salts each hash automatically.
	 */
	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	public CorsConfigurationSource corsConfigurationSource(
			@Value("${app.cors.allowed-origins:*}") String allowedOrigins) {
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOriginPatterns(Arrays.asList(allowedOrigins.split("\\s*,\\s*")));
		config.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
		// Authorization is needed once the game sends Basic / Bearer credentials.
		config.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type"));
		// Tokens travel in the Authorization header, not cookies, so no credentials mode.
		config.setAllowCredentials(false);
		// Browsers may cache the preflight answer for an hour.
		config.setMaxAge(3600L);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}
}
