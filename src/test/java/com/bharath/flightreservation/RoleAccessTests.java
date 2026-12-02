package com.bharath.flightreservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.bharath.flightreservation.entities.Flight;
import com.bharath.flightreservation.entities.Passenger;
import com.bharath.flightreservation.entities.Reservation;
import com.bharath.flightreservation.entities.Role;
import com.bharath.flightreservation.repos.FlightRepository;
import com.bharath.flightreservation.repos.PassengerRepository;
import com.bharath.flightreservation.repos.ReservationRepository;
import com.bharath.flightreservation.repos.UserRepository;

/**
 * Who may do what. 401 = not logged in, 403 = logged in but not allowed.
 * Each test runs in a transaction that is rolled back afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RoleAccessTests {

	private static final String FLIGHT_JSON = "{\"flightNumber\":\"AA1\",\"operatingAirlines\":\"American Airlines\","
			+ "\"departureCity\":\"AUS\",\"arrivalCity\":\"NYC\",\"dateOfDeparture\":\"2018-02-05\"}";

	@Autowired
	private MockMvc mvc;
	@Autowired
	private FlightRepository flightRepository;
	@Autowired
	private PassengerRepository passengerRepository;
	@Autowired
	private ReservationRepository reservationRepository;
	@Autowired
	private UserRepository userRepository;

	private long flightId;
	private long emptyFlightId;
	private long passengerId;
	private long reservationId;

	@BeforeEach
	void createData() {
		Flight flight = flightRepository.save(flight("AA1"));
		flightId = flight.getId();
		emptyFlightId = flightRepository.save(flight("AA2")).getId();

		Passenger passenger = new Passenger();
		passenger.setFirstName("Sipho");
		passenger.setLastName("Ndlovu");
		passenger = passengerRepository.save(passenger);
		passengerId = passenger.getId();

		Reservation reservation = new Reservation();
		reservation.setFlight(flight);
		reservation.setPassenger(passenger);
		reservation.setCheckedIn(false);
		reservationId = reservationRepository.save(reservation).getId();
	}

	private static Flight flight(String number) {
		Flight flight = new Flight();
		flight.setFlightNumber(number);
		flight.setOperatingAirlines("American Airlines");
		flight.setDepartureCity("AUS");
		flight.setArrivalCity("NYC");
		flight.setDateOfDeparture(LocalDate.of(2018, 2, 5));
		return flight;
	}

	private String bookingJson() {
		return "{\"flightId\":" + flightId + ",\"passengerFirstName\":\"A\",\"passengerLastName\":\"B\"}";
	}

	private ResultActions register(String username, String password) throws Exception {
		return mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
	}

	private void setRole(String username, Role role) {
		userRepository.findByUsername(username).orElseThrow().setRole(role);
	}

	// ---- CUSTOMER -------------------------------------------------------------

	@Test
	@WithMockUser(roles = "CUSTOMER")
	void customerCanBrowseAndBookButNothingElse() throws Exception {
		mvc.perform(get("/flights/" + flightId)).andExpect(status().isOk());
		mvc.perform(post("/reservations").contentType(MediaType.APPLICATION_JSON).content(bookingJson()))
				.andExpect(status().isCreated());

		mvc.perform(post("/flights").contentType(MediaType.APPLICATION_JSON).content(FLIGHT_JSON))
				.andExpect(status().isForbidden());
		mvc.perform(delete("/flights/" + emptyFlightId)).andExpect(status().isForbidden());
		mvc.perform(get("/passengers")).andExpect(status().isForbidden());
		// Customers may call the reservation endpoints, but only see their own
		// (see OwnershipTests). This reservation belongs to nobody, so: hidden.
		mvc.perform(get("/reservations")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get("/reservations/" + reservationId)).andExpect(status().isNotFound());
		mvc.perform(put("/reservations/" + reservationId).contentType(MediaType.APPLICATION_JSON)
				.content("{\"checkedIn\":true}")).andExpect(status().isNotFound());
		mvc.perform(delete("/reservations/" + reservationId)).andExpect(status().isForbidden());
		mvc.perform(get("/admin/users")).andExpect(status().isForbidden());
		mvc.perform(get("/actuator/info")).andExpect(status().isForbidden());
	}

	// ---- AGENT ----------------------------------------------------------------

	@Test
	@WithMockUser(roles = "AGENT")
	void agentCannotChangeFlights() throws Exception {
		mvc.perform(delete("/flights/" + emptyFlightId)).andExpect(status().isForbidden());
		mvc.perform(post("/flights").contentType(MediaType.APPLICATION_JSON).content(FLIGHT_JSON))
				.andExpect(status().isForbidden());
		assertThat(flightRepository.existsById(emptyFlightId)).isTrue();
	}

	@Test
	@WithMockUser(roles = "AGENT")
	void agentManagesPassengersAndReservations() throws Exception {
		mvc.perform(get("/passengers")).andExpect(status().isOk());
		mvc.perform(get("/reservations")).andExpect(status().isOk());
		mvc.perform(put("/reservations/" + reservationId).contentType(MediaType.APPLICATION_JSON)
				.content("{\"checkedIn\":true}")).andExpect(status().isOk());
		// Inherited from CUSTOMER through the role hierarchy.
		mvc.perform(post("/reservations").contentType(MediaType.APPLICATION_JSON).content(bookingJson()))
				.andExpect(status().isCreated());
	}

	@Test
	@WithMockUser(roles = "AGENT")
	void agentCannotDeletePassengersBecauseOfMethodSecurity() throws Exception {
		// The URL rule lets agents into /passengers/**; @PreAuthorize on the method says no.
		mvc.perform(delete("/passengers/" + passengerId)).andExpect(status().isForbidden());
		assertThat(passengerRepository.existsById(passengerId)).isTrue();
		assertThat(reservationRepository.existsById(reservationId)).isTrue();
	}

	@Test
	@WithMockUser(roles = "AGENT")
	void agentCannotManageUsers() throws Exception {
		mvc.perform(get("/admin/users")).andExpect(status().isForbidden());
		mvc.perform(put("/admin/users/someone/role").contentType(MediaType.APPLICATION_JSON)
				.content("{\"role\":\"ADMIN\"}")).andExpect(status().isForbidden());
	}

	// ---- ADMIN ----------------------------------------------------------------

	@Test
	@WithMockUser(roles = "ADMIN")
	void adminCanDoEverything() throws Exception {
		mvc.perform(delete("/flights/" + emptyFlightId)).andExpect(status().isNoContent());
		mvc.perform(get("/passengers")).andExpect(status().isOk());
		mvc.perform(delete("/passengers/" + passengerId)).andExpect(status().isNoContent());
		mvc.perform(get("/admin/users")).andExpect(status().isOk());
		mvc.perform(get("/actuator/info")).andExpect(status().isOk());
	}

	@Test
	@WithMockUser(username = "boss", roles = "ADMIN")
	void adminCannotChangeTheirOwnRole() throws Exception {
		mvc.perform(put("/admin/users/boss/role").contentType(MediaType.APPLICATION_JSON)
				.content("{\"role\":\"CUSTOMER\"}")).andExpect(status().isForbidden());
		// Case and spaces don't get around the check.
		mvc.perform(put("/admin/users/ BOSS /role").contentType(MediaType.APPLICATION_JSON)
				.content("{\"role\":\"CUSTOMER\"}")).andExpect(status().isForbidden());
	}

	@Test
	@WithMockUser(username = "boss", roles = "ADMIN")
	void roleChangeValidation() throws Exception {
		mvc.perform(put("/admin/users/nobody-here/role").contentType(MediaType.APPLICATION_JSON)
				.content("{\"role\":\"AGENT\"}")).andExpect(status().isNotFound());
		mvc.perform(put("/admin/users/nobody-here/role").contentType(MediaType.APPLICATION_JSON)
				.content("{\"role\":\"PILOT\"}")).andExpect(status().isBadRequest());
		mvc.perform(put("/admin/users/nobody-here/role").contentType(MediaType.APPLICATION_JSON)
				.content("{}")).andExpect(status().isBadRequest());
	}

	// ---- Real logins: role stored in the database ------------------------------

	@Test
	@WithAnonymousUser
	void registrationAlwaysCreatesACustomerEvenIfTheBodyAsksForAdmin() throws Exception {
		mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"sneaky\",\"password\":\"long-enough\",\"role\":\"ADMIN\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.role").value("CUSTOMER"));

		mvc.perform(get("/passengers").with(TestLogin.as(mvc, "sneaky", "long-enough")))
				.andExpect(status().isForbidden());
	}

	@Test
	@WithAnonymousUser
	void adminPromotesAUserAndTheNewRoleAppliesFromTheirNextLogin() throws Exception {
		register("role-test-admin", "admin-password").andExpect(status().isCreated());
		register("role-test-agent", "agent-password").andExpect(status().isCreated());
		setRole("role-test-admin", Role.ADMIN); // the documented SQL UPDATE, done in Java

		var oldToken = TestLogin.as(mvc, "role-test-agent", "agent-password");
		mvc.perform(get("/passengers").with(oldToken)).andExpect(status().isForbidden());

		mvc.perform(put("/admin/users/role-test-agent/role").with(TestLogin.as(mvc, "role-test-admin", "admin-password"))
				.contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"AGENT\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("role-test-agent"))
				.andExpect(jsonPath("$.role").value("AGENT"));

		// The role is inside the token: the old token still says CUSTOMER until it
		// expires. This is the trade-off of stateless tokens.
		mvc.perform(get("/passengers").with(oldToken)).andExpect(status().isForbidden());
		// A fresh login picks up the new role.
		mvc.perform(get("/passengers").with(TestLogin.as(mvc, "role-test-agent", "agent-password")))
				.andExpect(status().isOk());
	}

	// ---- 401 vs 403, default deny ---------------------------------------------

	@Test
	@WithAnonymousUser
	void notLoggedInGets401() throws Exception {
		mvc.perform(get("/admin/users")).andExpect(status().isUnauthorized());
		mvc.perform(post("/reservations").contentType(MediaType.APPLICATION_JSON).content(bookingJson()))
				.andExpect(status().isUnauthorized());
		mvc.perform(get("/not-a-real-endpoint")).andExpect(status().isUnauthorized());
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void unlistedUrlsAreDeniedEvenForAdmins() throws Exception {
		mvc.perform(get("/not-a-real-endpoint")).andExpect(status().isForbidden());
	}
}
