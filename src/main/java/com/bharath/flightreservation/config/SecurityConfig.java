package com.bharath.flightreservation.config;

import static org.springframework.security.config.Customizer.withDefaults;

import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Step 1: the same rules Spring Boot applies by default, written out so we own them,
 * plus one CORS policy for the whole API (replaces @CrossOrigin on each controller).
 *
 * Spring Security 5.7 (Spring Boot 2.7): a SecurityFilterChain bean, not the
 * deprecated WebSecurityConfigurerAdapter.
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
			.authorizeRequests(auth -> auth
				// Boot's default lets the load-balancer health check through; keep that.
				.requestMatchers(EndpointRequest.to(HealthEndpoint.class)).permitAll()
				.anyRequest().authenticated())
			// Boot's defaults; CSRF stays on for now (turned off in step 2).
			.formLogin(withDefaults())
			.httpBasic(withDefaults());
		return http.build();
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
