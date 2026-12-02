package com.bharath.flightreservation.config;

import static org.springframework.security.config.Customizer.withDefaults;

import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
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
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
			// Uses the CorsConfigurationSource bean below. CORS must be handled
			// inside the security chain: the browser's preflight OPTIONS request has
			// no credentials, so it would otherwise be rejected with 401.
			.cors(withDefaults())

			// Rules are checked top to bottom; the first match wins.
			.authorizeHttpRequests(auth -> auth
				// Load-balancer health check.
				.requestMatchers(EndpointRequest.to(HealthEndpoint.class)).permitAll()
				// Flight search and details are public: the game shows them before login.
				.requestMatchers(HttpMethod.GET, "/flights", "/flights/*").permitAll()
				// Anyone can create an account (logging in is HTTP Basic on any request).
				.requestMatchers(HttpMethod.POST, "/auth/register").permitAll()
				// Spring Boot renders errors (e.g. a 400 from a ResponseStatusException) by
				// forwarding to /error, and that forward is authorized too. Without this a
				// bad public request would come back as 401 instead of its real status.
				.requestMatchers("/error").permitAll()
				// Default deny: anything not listed above needs a login.
				.anyRequest().authenticated())

			// CSRF is an attack where another site makes the victim's browser send a
			// request, and the browser attaches the victim's cookies automatically.
			// This API keeps no cookies: there is no session and no form login, and
			// clients send credentials in the Authorization header on every request,
			// which a browser never adds by itself to a cross-site request. With
			// nothing for an attacker to ride on, CSRF tokens add no protection.
			// If cookie-based login is ever added, CSRF protection must come back.
			.csrf(csrf -> csrf.disable())
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

			// Username + password in the Authorization header for now; JWTs later.
			// Users come from DatabaseUserDetailsService, checked with passwordEncoder().
			.httpBasic(withDefaults());
		return http.build();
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
