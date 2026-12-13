package com.bharath.flightreservation.security;

import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * Questions about the logged-in user that controllers need for ownership checks.
 */
@Component
public class CurrentUser {

	private final RoleHierarchy roleHierarchy;

	public CurrentUser(RoleHierarchy roleHierarchy) {
		this.roleHierarchy = roleHierarchy;
	}

	/**
	 * AGENT or anything above it. An admin's own authorities are only ROLE_ADMIN;
	 * the hierarchy (ADMIN implies AGENT) is applied by hasRole(...) checks, not
	 * stored on the user. So code that inspects authorities itself must expand them
	 * through the same RoleHierarchy, or admins would be treated as customers.
	 */
	public boolean isStaff(Authentication authentication) {
		return roleHierarchy.getReachableGrantedAuthorities(authentication.getAuthorities()).stream()
				.map(GrantedAuthority::getAuthority)
				.anyMatch("ROLE_AGENT"::equals);
	}
}
