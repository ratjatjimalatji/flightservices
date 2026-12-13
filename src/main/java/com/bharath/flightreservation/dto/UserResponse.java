package com.bharath.flightreservation.dto;

import com.bharath.flightreservation.entities.AppUser;
import com.bharath.flightreservation.entities.Role;

/** What the API shows about a user. Deliberately has no password field. */
public record UserResponse(Long id, String username, Role role) {

	public static UserResponse from(AppUser user) {
		return new UserResponse(user.getId(), user.getUsername(), user.getRole());
	}
}
