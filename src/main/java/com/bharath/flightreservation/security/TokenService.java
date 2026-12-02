package com.bharath.flightreservation.security;

import java.time.Instant;
import java.util.List;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.bharath.flightreservation.config.JwtConfig;
import com.bharath.flightreservation.config.JwtProperties;
import com.bharath.flightreservation.dto.TokenResponse;

/**
 * Login: check the password once, then hand out a signed token to use instead.
 */
@Service
public class TokenService {

	private static final String ROLE_PREFIX = "ROLE_";

	private final AuthenticationManager passwordCheck;
	private final JwtEncoder jwtEncoder;
	private final JwtProperties properties;

	public TokenService(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder,
			JwtProperties properties) {
		// The same username/password check HTTP Basic used (load user, BCrypt-compare,
		// check enabled), now run only here. Built locally rather than published as an
		// AuthenticationManager bean so it doesn't replace the JWT check on other requests.
		DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
		provider.setPasswordEncoder(passwordEncoder);
		this.passwordCheck = new ProviderManager(provider);
		this.jwtEncoder = jwtEncoder;
		this.properties = properties;
	}

	/**
	 * @throws AuthenticationException on a wrong password, unknown user or disabled account
	 */
	public TokenResponse login(String username, String password) {
		Authentication user = passwordCheck
				.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username, password));

		// Only real roles go into the token. Spring Security 7 also adds non-role
		// authorities to a login, e.g. FACTOR_PASSWORD ("signed in with a password",
		// for multi-factor rules), which must not turn into a role.
		List<String> roles = user.getAuthorities().stream()
				.map(GrantedAuthority::getAuthority)
				.filter(authority -> authority.startsWith(ROLE_PREFIX))
				.map(authority -> authority.substring(ROLE_PREFIX.length()))
				.toList();

		Instant now = Instant.now();
		Instant expiresAt = now.plus(properties.expiry());
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(properties.issuer())
				.subject(user.getName()) // the stored (lower-case) username
				.issuedAt(now)
				.expiresAt(expiresAt)
				// The role travels in the token, so requests need no database lookup. The
				// price: a role change or a disabled account only takes effect once the
				// current token expires.
				.claim(JwtConfig.ROLES_CLAIM, roles)
				.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

		return new TokenResponse(token, "Bearer", properties.expiry().toSeconds(), user.getName(), roles.get(0));
	}
}
