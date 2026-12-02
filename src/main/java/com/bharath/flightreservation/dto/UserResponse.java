package com.bharath.flightreservation.dto;

import com.bharath.flightreservation.entities.AppUser;

/** What the API shows about a user. Deliberately has no password field. */
public record UserResponse(Long id, String username) {

	public static UserResponse from(AppUser user) {
		return new UserResponse(user.getId(), user.getUsername());
	}
}
