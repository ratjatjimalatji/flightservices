package com.bharath.flightreservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.bharath.flightreservation.repos.UserRepository;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * The token itself: what's in it, and every way a forged or stale token must fail.
 * Spring's resource server does these checks; the tests prove it's configured right.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class JwtTests {

	@Autowired
	private MockMvc mvc;
	@Autowired
	private JwtEncoder jwtEncoder;
	@Autowired
	private JwtDecoder jwtDecoder;
	@Autowired
	private UserRepository userRepository;

	@BeforeEach
	void registerUser() throws Exception {
		userRepository.deleteAll();
		mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"lerato\",\"password\":\"boarding-pass\"}"))
				.andExpect(status().isCreated());
	}

	/** GET /reservations needs a logged-in CUSTOMER: 200 with a good token, 401 otherwise. */
	private ResultActions callWith(String token) throws Exception {
		return mvc.perform(get("/reservations").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private JwtClaimsSet.Builder validClaims() {
		Instant now = Instant.now();
		return JwtClaimsSet.builder().issuer("flightservices").subject("lerato").issuedAt(now)
				.expiresAt(now.plus(Duration.ofHours(1))).claim("roles", List.of("CUSTOMER"));
	}

	private String sign(JwtEncoder encoder, JwtClaimsSet claims) {
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
	}

	private static String base64Url(String json) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
	}

	// ---- Issuing --------------------------------------------------------------

	@Test
	void loginReturnsASignedTokenWithTheExpectedClaims() throws Exception {
		mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"Lerato\",\"password\":\"boarding-pass\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.expiresIn").value(3600))
				.andExpect(jsonPath("$.username").value("lerato"))
				.andExpect(jsonPath("$.role").value("CUSTOMER"))
				.andExpect(jsonPath("$.password").doesNotExist());

		Jwt jwt = jwtDecoder.decode(TestLogin.token(mvc, "lerato", "boarding-pass"));
		assertThat(jwt.getSubject()).isEqualTo("lerato");
		assertThat(jwt.getClaimAsString("iss")).isEqualTo("flightservices");
		assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
		assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(1));
		assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
		// The payload is only encoded, not encrypted: never put secrets in it.
		assertThat(jwt.getClaims()).doesNotContainKeys("password", "passwordHash");
	}

	@Test
	void aValidTokenGivesAccess() throws Exception {
		callWith(TestLogin.token(mvc, "lerato", "boarding-pass")).andExpect(status().isOk());
		callWith(sign(jwtEncoder, validClaims().build())).andExpect(status().isOk());
	}

	// ---- Rejected -------------------------------------------------------------

	@Test
	void noTokenGets401WithABearerChallenge() throws Exception {
		mvc.perform(get("/reservations")).andExpect(status().isUnauthorized())
				.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")));
	}

	@Test
	void httpBasicNoLongerWorks() throws Exception {
		mvc.perform(get("/reservations").with(httpBasic("lerato", "boarding-pass")))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void expiredTokenIsRejected() throws Exception {
		Instant twoHoursAgo = Instant.now().minus(Duration.ofHours(2));
		callWith(sign(jwtEncoder, validClaims().issuedAt(twoHoursAgo)
				.expiresAt(twoHoursAgo.plus(Duration.ofHours(1))).build()))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, org.hamcrest.Matchers.containsString("expired")));
	}

	@Test
	void editingThePayloadBreaksTheSignature() throws Exception {
		String[] parts = TestLogin.token(mvc, "lerato", "boarding-pass").split("\\.");
		String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
		assertThat(payload).contains("CUSTOMER");
		String promoted = base64Url(payload.replace("CUSTOMER", "ADMIN"));

		mvc.perform(get("/passengers").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + parts[0] + "." + promoted + "." + parts[2])).andExpect(status().isUnauthorized());
	}

	@Test
	void tokenSignedWithAnotherKeyIsRejected() throws Exception {
		byte[] otherKey = new byte[32];
		new java.security.SecureRandom().nextBytes(otherKey);
		JwtEncoder attacker = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(otherKey, "HmacSHA256")));

		callWith(sign(attacker, validClaims().claim("roles", List.of("ADMIN")).build()))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void tokenFromAnotherIssuerIsRejected() throws Exception {
		callWith(sign(jwtEncoder, validClaims().issuer("someone-else").build())).andExpect(status().isUnauthorized());
	}

	@Test
	void unsignedAlgNoneTokenIsRejected() throws Exception {
		long exp = Instant.now().plus(Duration.ofHours(1)).getEpochSecond();
		String header = base64Url("{\"alg\":\"none\"}");
		String payload = base64Url("{\"iss\":\"flightservices\",\"sub\":\"lerato\",\"roles\":[\"ADMIN\"],\"exp\":" + exp + "}");

		callWith(header + "." + payload + ".").andExpect(status().isUnauthorized());
	}

	@Test
	void garbageIsRejected() throws Exception {
		callWith("not-a-jwt").andExpect(status().isUnauthorized());
	}
}
