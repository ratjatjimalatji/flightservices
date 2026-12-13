package com.bharath.flightreservation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;

/** Logs in through the real POST /auth/login and sends the token, like the game does. */
final class TestLogin {

	private TestLogin() {
	}

	static String token(MockMvc mvc, String username, String password) throws Exception {
		String json = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(json, "$.accessToken");
	}

	/** Use as mvc.perform(get("/x").with(TestLogin.as(mvc, "alice", "pw"))). */
	static RequestPostProcessor as(MockMvc mvc, String username, String password) throws Exception {
		return bearer(token(mvc, username, password));
	}

	static RequestPostProcessor bearer(String token) {
		return request -> {
			request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
			return request;
		};
	}
}
