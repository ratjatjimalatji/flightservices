package com.bharath.flightreservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.bharath.flightreservation.entities.Flight;
import com.bharath.flightreservation.entities.Role;
import com.bharath.flightreservation.repos.FlightRepository;
import com.bharath.flightreservation.repos.PassengerRepository;
import com.bharath.flightreservation.repos.ReservationRepository;
import com.bharath.flightreservation.repos.UserRepository;

import tools.jackson.databind.json.JsonMapper;

/**
 * Authorization per record: a customer may only touch their own reservations.
 * Uses real registered users and token logins, because ownership is stored
 * in the database (passenger.user_id) and mock users have no row there.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OwnershipTests {

	// Bearer tokens from real logins, created in setUp() after the roles are set.
	private RequestPostProcessor asAlice;
	private RequestPostProcessor asBob;
	private RequestPostProcessor asAgent;
	private RequestPostProcessor asAdmin;

	@Autowired
	private MockMvc mvc;
	@Autowired
	private JsonMapper mapper;
	@Autowired
	private FlightRepository flightRepository;
	@Autowired
	private PassengerRepository passengerRepository;
	@Autowired
	private ReservationRepository reservationRepository;
	@Autowired
	private UserRepository userRepository;

	private long flightId;

	@BeforeEach
	void setUp() throws Exception {
		Flight flight = new Flight();
		flight.setFlightNumber("AA1");
		flight.setOperatingAirlines("American Airlines");
		flight.setDepartureCity("AUS");
		flight.setArrivalCity("NYC");
		flight.setDateOfDeparture(LocalDate.of(2018, 2, 5));
		flightId = flightRepository.save(flight).getId();

		register("alice", "alice-password");
		register("bob", "bob-password");
		register("agent", "agent-password");
		register("admin", "admin-password");
		userRepository.findByUsername("agent").orElseThrow().setRole(Role.AGENT);
		userRepository.findByUsername("admin").orElseThrow().setRole(Role.ADMIN);

		asAlice = TestLogin.as(mvc, "alice", "alice-password");
		asBob = TestLogin.as(mvc, "bob", "bob-password");
		asAgent = TestLogin.as(mvc, "agent", "agent-password");
		asAdmin = TestLogin.as(mvc, "admin", "admin-password");
	}

	private void register(String username, String password) throws Exception {
		mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isCreated());
	}

	private long book(RequestPostProcessor who) throws Exception {
		MvcResult result = mvc.perform(post("/reservations").with(who).contentType(MediaType.APPLICATION_JSON)
				.content("{\"flightId\":" + flightId + ",\"passengerFirstName\":\"A\",\"passengerLastName\":\"B\"}"))
				.andExpect(status().isCreated()).andReturn();
		return mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
	}

	@Test
	void bookingIsOwnedByTheLoggedInUser() throws Exception {
		long id = book(asAlice);
		assertThat(reservationRepository.findById(id).orElseThrow().getPassenger().getUser().getUsername())
				.isEqualTo("alice");
	}

	@Test
	void ownerCanReadAndCheckIn() throws Exception {
		long id = book(asAlice);

		mvc.perform(get("/reservations/" + id).with(asAlice)).andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id));
		mvc.perform(put("/reservations/" + id).with(asAlice).contentType(MediaType.APPLICATION_JSON)
				.content("{\"checkedIn\":true,\"numberOfBags\":2}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.checkedIn").value(true));
		// Legacy endpoint with the id in the body.
		mvc.perform(put("/reservations").with(asAlice).contentType(MediaType.APPLICATION_JSON)
				.content("{\"id\":" + id + ",\"numberOfBags\":3}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.numberOfBags").value(3));
	}

	@Test
	void someoneElsesReservationLooksExactlyLikeOneThatDoesNotExist() throws Exception {
		long aliceReservation = book(asAlice);
		long missing = aliceReservation + 1000;

		// Same status and same message template either way: Bob can't tell which ids exist.
		mvc.perform(get("/reservations/" + aliceReservation).with(asBob)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Reservation not found with id " + aliceReservation));
		mvc.perform(get("/reservations/" + missing).with(asBob)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Reservation not found with id " + missing));
	}

	@Test
	void otherCustomersCannotChangeOrCancelIt() throws Exception {
		long id = book(asAlice);

		mvc.perform(put("/reservations/" + id).with(asBob).contentType(MediaType.APPLICATION_JSON)
				.content("{\"checkedIn\":true}")).andExpect(status().isNotFound());
		// The legacy endpoint takes the id from the body; it's checked just the same.
		mvc.perform(put("/reservations").with(asBob).contentType(MediaType.APPLICATION_JSON)
				.content("{\"id\":" + id + ",\"checkedIn\":true}")).andExpect(status().isNotFound());
		// Customers can't cancel at all (role rule), not even their own.
		mvc.perform(delete("/reservations/" + id).with(asBob)).andExpect(status().isForbidden());
		mvc.perform(delete("/reservations/" + id).with(asAlice)).andExpect(status().isForbidden());

		assertThat(reservationRepository.findById(id).orElseThrow().getCheckedIn()).isFalse();
	}

	@Test
	void listShowsCustomersOnlyTheirOwnAndStaffEverything() throws Exception {
		long a1 = book(asAlice);
		long a2 = book(asAlice);
		long b1 = book(asBob);

		mvc.perform(get("/reservations").with(asAlice)).andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[*].id", containsInAnyOrder((int) a1, (int) a2)));
		mvc.perform(get("/reservations").with(asBob)).andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].id").value(b1));
		mvc.perform(get("/reservations").with(asAgent)).andExpect(status().isOk())
				.andExpect(jsonPath("$[*].id", hasItems((int) a1, (int) a2, (int) b1)));
	}

	@Test
	void staffCanReadAndChangeAnyReservationIncludingAdminsThroughTheHierarchy() throws Exception {
		long id = book(asAlice);

		mvc.perform(get("/reservations/" + id).with(asAgent)).andExpect(status().isOk());
		mvc.perform(put("/reservations/" + id).with(asAgent).contentType(MediaType.APPLICATION_JSON)
				.content("{\"checkedIn\":true}")).andExpect(status().isOk());
		// asAdmin's only authority is ROLE_ADMIN; CurrentUser expands it through the hierarchy.
		mvc.perform(get("/reservations/" + id).with(asAdmin)).andExpect(status().isOk());
		mvc.perform(delete("/reservations/" + id).with(asAgent)).andExpect(status().isNoContent());
	}

	@Test
	void responsesNeverContainTheOwnersAccount() throws Exception {
		long id = book(asAlice);

		String json = mvc.perform(get("/reservations/" + id).with(asAlice)).andExpect(status().isOk())
				.andExpect(jsonPath("$.passenger.firstName").value("A"))
				.andExpect(jsonPath("$.passenger.user").doesNotExist())
				.andReturn().getResponse().getContentAsString();
		assertThat(json).doesNotContain("passwordHash", "$2a$", "alice");
	}

	@Test
	void ownerCannotBeSetThroughJson() throws Exception {
		long aliceId = userRepository.findByUsername("alice").orElseThrow().getId();

		// Staff creating a passenger can't attach it to Alice's account...
		MvcResult result = mvc.perform(post("/passengers").with(asAgent).contentType(MediaType.APPLICATION_JSON)
				.content("{\"firstName\":\"X\",\"lastName\":\"Y\",\"user\":{\"id\":" + aliceId + "}}"))
				.andExpect(status().isCreated()).andReturn();
		long passengerId = mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
		assertThat(passengerRepository.findById(passengerId).orElseThrow().getUser()).isNull();

		// ...and Bob can't book "as" Alice: the owner always comes from the login.
		MvcResult booking = mvc.perform(post("/reservations").with(asBob).contentType(MediaType.APPLICATION_JSON)
				.content("{\"flightId\":" + flightId + ",\"passengerFirstName\":\"A\",\"passengerLastName\":\"B\","
						+ "\"user\":{\"id\":" + aliceId + "},\"username\":\"alice\"}"))
				.andExpect(status().isCreated()).andReturn();
		long reservationId = mapper.readTree(booking.getResponse().getContentAsString()).get("id").asLong();
		assertThat(reservationRepository.findById(reservationId).orElseThrow().getPassenger().getUser().getUsername())
				.isEqualTo("bob");
	}
}
