package com.bharath.flightreservation.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * app.jwt.* settings.
 *
 * @param secret base64-encoded HMAC key, at least 256 bits (32 bytes). Comes from
 *               the JWT_SECRET environment variable; never commit it.
 *               Generate one with: openssl rand -base64 32
 * @param issuer written to and required in the "iss" claim
 * @param expiry how long a token stays valid
 */
@ConfigurationProperties("app.jwt")
public record JwtProperties(
		String secret,
		@DefaultValue("flightservices") String issuer,
		@DefaultValue("1h") Duration expiry) {
}
