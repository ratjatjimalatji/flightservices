package com.bharath.flightreservation.dto;

/**
 * Returned by POST /auth/login. Send accessToken on later requests as
 * "Authorization: Bearer <accessToken>".
 *
 * @param expiresIn seconds until the token stops working; log in again after that
 */
public record TokenResponse(String accessToken, String tokenType, long expiresIn, String username, String role) {
}
