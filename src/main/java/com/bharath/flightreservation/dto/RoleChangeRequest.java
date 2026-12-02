package com.bharath.flightreservation.dto;

import jakarta.validation.constraints.NotNull;

import com.bharath.flightreservation.entities.Role;

/** Body of PUT /admin/users/{username}/role, e.g. {"role": "AGENT"}. */
public record RoleChangeRequest(@NotNull Role role) {
}
