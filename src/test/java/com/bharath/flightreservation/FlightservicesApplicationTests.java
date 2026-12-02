package com.bharath.flightreservation;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@WithMockUser(roles = "ADMIN") // CRUD tests run as an admin; role rules are tested in RoleAccessTests
class FlightservicesApplicationTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper mapper;

	private static final String FLIGHT_JSON = "{\"flightNumber\":\"AA1\",\"operatingAirlines\":\"American Airlines\","
			+ "\"departureCity\":\"AUS\",\"arrivalCity\":\"NYC\",\"dateOfDeparture\":\"2018-02-05\","
			+ "\"estimatedDepartureTime\":\"2018-02-05T03:14:07\"}";

	private long createFlight() throws Exception {
		return idOf(mvc.perform(post("/flights").contentType(MediaType.APPLICATION_JSON).content(FLIGHT_JSON))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.dateOfDeparture").value("2018-02-05"))
				.andReturn());
	}

	private long idOf(MvcResult result) throws Exception {
		JsonNode node = mapper.readTree(result.getResponse().getContentAsString());
		return node.get("id").asLong();
	}

	@Test
	void flightCrud() throws Exception {
		long id = createFlight();

		mvc.perform(get("/flights/" + id)).andExpect(status().isOk())
				.andExpect(jsonPath("$.flightNumber").value("AA1"));

		mvc.perform(get("/flights").param("from", "AUS").param("to", "NYC").param("departureDate", "2018-02-05"))
				.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
		mvc.perform(get("/flights").param("from", "AUS").param("to", "NYC").param("departureDate", "2018-02-06"))
				.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/flights").param("from", "AUS")).andExpect(status().isBadRequest());

		mvc.perform(put("/flights/" + id).contentType(MediaType.APPLICATION_JSON)
				.content(FLIGHT_JSON.replace("AA1", "AA9"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.flightNumber").value("AA9"));

		mvc.perform(delete("/flights/" + id)).andExpect(status().isNoContent());
		mvc.perform(get("/flights/" + id)).andExpect(status().isNotFound());
	}

	@Test
	void flightValidation() throws Exception {
		mvc.perform(post("/flights").contentType(MediaType.APPLICATION_JSON).content("{\"flightNumber\":\"X\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void passengerCrud() throws Exception {
		long id = idOf(mvc.perform(post("/passengers").contentType(MediaType.APPLICATION_JSON)
				.content("{\"firstName\":\"Jane\",\"lastName\":\"Doe\",\"email\":\"jane@example.com\"}"))
				.andExpect(status().isCreated()).andReturn());

		mvc.perform(get("/passengers")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));

		mvc.perform(put("/passengers/" + id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"firstName\":\"Janet\",\"lastName\":\"Doe\"}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.firstName").value("Janet"));

		mvc.perform(delete("/passengers/" + id)).andExpect(status().isNoContent());
		mvc.perform(get("/passengers/" + id)).andExpect(status().isNotFound());
	}

	@Test
	void reservationCrud() throws Exception {
		long flightId = createFlight();

		long id = idOf(mvc.perform(post("/reservations").contentType(MediaType.APPLICATION_JSON)
				.content("{\"flightId\":" + flightId + ",\"passengerFirstName\":\"John\",\"passengerLastName\":\"Smith\","
						+ "\"passengerEmail\":\"john@example.com\",\"cardNumber\":\"4111111111111111\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.checkedIn").value(false))
				.andExpect(jsonPath("$.flight.id").value(flightId))
				.andExpect(jsonPath("$.passenger.firstName").value("John"))
				.andReturn());

		mvc.perform(get("/reservations")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));

		// Original endpoint: id in the body
		mvc.perform(put("/reservations").contentType(MediaType.APPLICATION_JSON)
				.content("{\"id\":" + id + ",\"checkedIn\":true,\"numberOfBags\":2}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.checkedIn").value(true)).andExpect(jsonPath("$.numberOfBags").value(2));

		// Partial update by path: checkedIn stays true
		mvc.perform(put("/reservations/" + id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"numberOfBags\":3}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.checkedIn").value(true)).andExpect(jsonPath("$.numberOfBags").value(3));

		// A flight with reservations can't be deleted
		mvc.perform(delete("/flights/" + flightId)).andExpect(status().isConflict());

		mvc.perform(delete("/reservations/" + id)).andExpect(status().isNoContent());
		mvc.perform(get("/reservations/" + id)).andExpect(status().isNotFound());
		mvc.perform(delete("/flights/" + flightId)).andExpect(status().isNoContent());
	}

	@Test
	void reservationErrors() throws Exception {
		mvc.perform(get("/reservations/999")).andExpect(status().isNotFound());
		mvc.perform(post("/reservations").contentType(MediaType.APPLICATION_JSON)
				.content("{\"flightId\":999,\"passengerFirstName\":\"A\",\"passengerLastName\":\"B\"}"))
				.andExpect(status().isNotFound());
		mvc.perform(post("/reservations").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void deletingPassengerRemovesTheirReservations() throws Exception {
		long flightId = createFlight();
		long reservationId = idOf(mvc.perform(post("/reservations").contentType(MediaType.APPLICATION_JSON)
				.content("{\"flightId\":" + flightId + ",\"passengerFirstName\":\"A\",\"passengerLastName\":\"B\"}"))
				.andExpect(status().isCreated()).andReturn());
		long passengerId = mapper.readTree(mvc.perform(get("/reservations/" + reservationId)).andReturn()
				.getResponse().getContentAsString()).at("/passenger/id").asLong();

		mvc.perform(delete("/passengers/" + passengerId)).andExpect(status().isNoContent());
		mvc.perform(get("/reservations/" + reservationId)).andExpect(status().isNotFound());
	}

	@Test
	@WithAnonymousUser
	void anonymousUsersCanReadFlightsAndHealth() throws Exception {
		long id = idOf(mvc.perform(post("/flights").with(user("admin").roles("ADMIN")).contentType(MediaType.APPLICATION_JSON)
				.content(FLIGHT_JSON)).andExpect(status().isCreated()).andReturn());

		mvc.perform(get("/flights").param("from", "AUS").param("to", "NYC").param("departureDate", "2018-02-05"))
				.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
		mvc.perform(get("/flights/" + id)).andExpect(status().isOk());
		mvc.perform(get("/actuator/health")).andExpect(status().isOk());
	}

	@Test
	@WithAnonymousUser
	void anonymousUsersCannotChangeFlightsOrSeeOtherData() throws Exception {
		mvc.perform(post("/flights").contentType(MediaType.APPLICATION_JSON).content(FLIGHT_JSON))
				.andExpect(status().isUnauthorized());
		mvc.perform(put("/flights/1").contentType(MediaType.APPLICATION_JSON).content(FLIGHT_JSON))
				.andExpect(status().isUnauthorized());
		mvc.perform(delete("/flights/1")).andExpect(status().isUnauthorized());
		mvc.perform(get("/passengers")).andExpect(status().isUnauthorized());
		mvc.perform(get("/reservations")).andExpect(status().isUnauthorized());
		mvc.perform(get("/reservations/1")).andExpect(status().isUnauthorized());
		// "/flights/*" matches one path segment only, so deeper paths stay protected.
		mvc.perform(get("/flights/1/anything")).andExpect(status().isUnauthorized());
	}

	@Test
	@WithAnonymousUser
	void httpBasicLoginWorksWithoutCsrfTokenAndCreatesNoSession() throws Exception {
		mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"test-user\",\"password\":\"test-password\"}"))
				.andExpect(status().isCreated());

		long flightId = idOf(mvc.perform(post("/flights").with(user("admin").roles("ADMIN"))
				.contentType(MediaType.APPLICATION_JSON).content(FLIGHT_JSON)).andExpect(status().isCreated()).andReturn());

		// A newly registered user is a CUSTOMER, which is enough to book.
		MvcResult result = mvc.perform(post("/reservations").with(httpBasic("test-user", "test-password"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"flightId\":" + flightId + ",\"passengerFirstName\":\"A\",\"passengerLastName\":\"B\"}"))
				.andExpect(status().isCreated()).andReturn();
		assertNull(result.getRequest().getSession(false), "stateless API must not create a session");

		mvc.perform(get("/passengers").with(httpBasic("test-user", "wrong-password")))
				.andExpect(status().isUnauthorized());
	}

	@Test
	@WithAnonymousUser
	void corsPreflightSucceedsWithoutCredentials() throws Exception {
		mvc.perform(options("/flights").header(HttpHeaders.ORIGIN, "http://localhost:5173")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "DELETE")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("DELETE")));
	}

	@Test
	@WithAnonymousUser
	void corsHeadersArePresentEvenOn401() throws Exception {
		// Without this the browser hides the 401 from the game's JavaScript ("CORS error").
		mvc.perform(get("/reservations").header(HttpHeaders.ORIGIN, "http://localhost:5173"))
				.andExpect(status().isUnauthorized())
				.andExpect(header().exists(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
	}

}
