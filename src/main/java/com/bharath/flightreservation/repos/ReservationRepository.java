package com.bharath.flightreservation.repos;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bharath.flightreservation.entities.Reservation;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

	boolean existsByFlightId(Long flightId);

	List<Reservation> findByPassengerId(Long passengerId);

	// Owner-filtered lookups (reservation -> passenger -> user -> username).
	// Filtering in the query, not after loading, means "not yours" and "doesn't
	// exist" are the same empty result: one code path, one response.

	Optional<Reservation> findByIdAndPassenger_User_Username(Long id, String username);

	List<Reservation> findByPassenger_User_Username(String username);

}
