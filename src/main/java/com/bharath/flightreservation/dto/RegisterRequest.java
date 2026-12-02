package com.bharath.flightreservation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /auth/register. */
public record RegisterRequest(

		@NotBlank
		@Size(min = 3, max = 50)
		@Pattern(regexp = "^[A-Za-z0-9._-]*$", message = "may only contain letters, digits, '.', '_' and '-'")
		String username,

		// BCrypt only uses the first 72 bytes of a password; longer ones are rejected
		// (see AuthController) rather than silently truncated.
		@NotBlank
		@Size(min = 8, max = 72)
		String password) {

	@Override
	public String toString() {
		// Keep the password out of logs and error messages.
		return "RegisterRequest[username=" + username + "]";
	}
}
