package com.bharath.flightreservation.entities;

/**
 * What a user is allowed to do. Each role includes everything below it
 * (see SecurityConfig.roleHierarchy):
 *
 *   ADMIN    - manages flights and user roles, can delete passengers
 *   AGENT    - airline staff: manages passengers and all reservations
 *   CUSTOMER - books flights; the default for everyone who registers
 *
 * Stored by name in USERS.ROLE. Spring Security sees it as the authority
 * "ROLE_<name>", which is what hasRole("<name>") checks.
 */
public enum Role {
	CUSTOMER, AGENT, ADMIN
}
