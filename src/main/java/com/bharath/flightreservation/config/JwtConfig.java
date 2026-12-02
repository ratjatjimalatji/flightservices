package com.bharath.flightreservation.config;

import java.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * Signing and checking JWTs (JSON Web Tokens).
 *
 * A JWT is three base64url parts: header.payload.signature. The payload (who you
 * are, your role, when the token expires) is readable by anyone, NOT encrypted; the
 * signature is what makes it trustworthy. Only someone with the secret can produce
 * a signature that matches the payload, so any change to the payload breaks it.
 *
 * HS256 (HMAC-SHA256) uses one shared secret to sign and to verify. That fits here
 * because this app does both. When another service issues the tokens (e.g. Amazon
 * Cognito), you'd switch to RS256: it signs with a private key and publishes the
 * public key, and this app would only verify.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

	/** Name of the claim that carries the user's role, e.g. "roles": ["AGENT"]. */
	public static final String ROLES_CLAIM = "roles";

	private static final int MIN_SECRET_BYTES = 32; // 256 bits, the minimum for HS256

	@Bean
	SecretKey jwtSigningKey(JwtProperties properties) {
		if (properties.secret() == null || properties.secret().isBlank()) {
			throw new IllegalStateException("app.jwt.secret is not set. Set the JWT_SECRET environment variable "
					+ "to a random base64 value, e.g. the output of: openssl rand -base64 32");
		}
		byte[] bytes;
		try {
			bytes = Base64.getDecoder().decode(properties.secret().trim());
		} catch (IllegalArgumentException e) {
			throw new IllegalStateException("JWT_SECRET must be base64 (e.g. the output of: openssl rand -base64 32)");
		}
		if (bytes.length < MIN_SECRET_BYTES) {
			throw new IllegalStateException("JWT_SECRET is too short: " + bytes.length + " bytes, need at least "
					+ MIN_SECRET_BYTES + " (use: openssl rand -base64 32)");
		}
		return new SecretKeySpec(bytes, "HmacSHA256");
	}

	@Bean
	JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
	}

	/**
	 * Used by oauth2ResourceServer() to check every incoming Bearer token. It
	 * rejects the token (401) unless:
	 * - the signature matches, using HS256 and nothing else. Pinning the algorithm
	 *   matters: a decoder that trusts the token's own "alg" header could be fed
	 *   "alg": "none" (no signature at all);
	 * - it hasn't expired ("exp") and isn't used before "nbf";
	 * - "iss" is our issuer.
	 */
	@Bean
	JwtDecoder jwtDecoder(SecretKey jwtSigningKey, JwtProperties properties) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
				.macAlgorithm(MacAlgorithm.HS256)
				.build();
		decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
		return decoder;
	}

	/**
	 * Turns a valid token into the Authentication the rest of the app uses:
	 * the name comes from "sub" (the username, used by ownership checks) and the
	 * authorities from the "roles" claim, prefixed with ROLE_ so hasRole(...) works.
	 */
	@Bean
	JwtAuthenticationConverter jwtAuthenticationConverter() {
		JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
		authorities.setAuthoritiesClaimName(ROLES_CLAIM);
		authorities.setAuthorityPrefix("ROLE_");

		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(authorities);
		return converter;
	}
}
