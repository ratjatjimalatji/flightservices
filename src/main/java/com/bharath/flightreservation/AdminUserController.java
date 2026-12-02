package com.bharath.flightreservation;

import java.util.List;

import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bharath.flightreservation.dto.RoleChangeRequest;
import com.bharath.flightreservation.dto.UserResponse;
import com.bharath.flightreservation.entities.AppUser;
import com.bharath.flightreservation.exception.ResourceNotFoundException;
import com.bharath.flightreservation.repos.UserRepository;

/**
 * User management. The URL rule already limits /admin/** to ADMIN; the
 * class-level @PreAuthorize repeats it so the controller stays safe even if
 * that URL rule is changed or the path is renamed (defence in depth).
 */
@RestController
@RequestMapping("/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

	private static final Logger LOGGER = LoggerFactory.getLogger(AdminUserController.class);

	private final UserRepository userRepository;

	public AdminUserController(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@GetMapping
	public List<UserResponse> findUsers() {
		return userRepository.findAll().stream().map(UserResponse::from).toList();
	}

	/**
	 * Business rule a URL rule can't express: an admin may not change their own
	 * role. That stops the last admin from demoting themselves and locking
	 * everyone out. The expression can read method arguments (#username) and the
	 * logged-in user (authentication); a URL pattern can do neither.
	 *
	 * A method-level @PreAuthorize replaces the class-level one (they are not
	 * combined), so hasRole('ADMIN') is repeated here.
	 */
	@PutMapping("/{username}/role")
	@PreAuthorize("hasRole('ADMIN') and #username.trim().toLowerCase() != authentication.name")
	@Transactional
	public UserResponse changeRole(@PathVariable String username, @Valid @RequestBody RoleChangeRequest request,
			Authentication authentication) {
		AppUser user = userRepository.findByUsername(AppUser.normalizeUsername(username))
				.orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));
		LOGGER.info("{} changed role of {} from {} to {}", authentication.getName(), user.getUsername(),
				user.getRole(), request.role());
		user.setRole(request.role());
		return UserResponse.from(user);
	}
}
