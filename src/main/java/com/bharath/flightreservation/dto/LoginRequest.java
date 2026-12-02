package com.bharath.flightreservation.dto;

import jakarta.validation.constraints.NotBlank;

/** Body of POST /auth/login. */
public record LoginRequest(@NotBlank String username, @NotBlank String password) {

	@Override
	public String toString() {
		// Keep the password out of logs and error messages.
		return "LoginRequest[username=" + username + "]";
	}
}
