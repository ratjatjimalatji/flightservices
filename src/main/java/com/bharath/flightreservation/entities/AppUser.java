package com.bharath.flightreservation.entities;

import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * A login account. Named AppUser so it doesn't clash with Spring Security's User class.
 * The table is "users" because USER is a reserved word in several databases.
 */
@Entity
@Table(name = "users")
public class AppUser extends AbstractEntity {

	@Column(nullable = false, unique = true, length = 50)
	private String username;

	/** BCrypt hash (60 chars, e.g. "$2a$10$..."). The plain password is never stored. */
	@Column(nullable = false, length = 100)
	private String passwordHash;

	@Column(nullable = false)
	private boolean enabled = true;

	/** Stored as the name ("CUSTOMER"), not the position: reordering the enum can't change anyone's role. */
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Role role = Role.CUSTOMER;

	/**
	 * Usernames are case-insensitive: "Thabo" and "thabo" are the same account.
	 * MySQL's default collation already compares case-insensitively, H2 does not,
	 * so normalize in code to behave the same everywhere.
	 */
	public static String normalizeUsername(String username) {
		return username == null ? null : username.trim().toLowerCase(Locale.ROOT);
	}

	public String getUsername() {
		return username;
	}

	public void setUsername(String username) {
		this.username = username;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public void setPasswordHash(String passwordHash) {
		this.passwordHash = passwordHash;
	}

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public Role getRole() {
		return role;
	}

	public void setRole(Role role) {
		this.role = role;
	}

	@Override
	public String toString() {
		// Never include the password hash in logs.
		return "AppUser [id=" + getId() + ", username=" + username + ", role=" + role + ", enabled=" + enabled + "]";
	}
}
