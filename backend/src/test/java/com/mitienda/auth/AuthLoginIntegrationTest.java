package com.mitienda.auth;

import java.time.Instant;
import java.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AuthLoginIntegrationTest {

	private static final String PHONE = "+51987654321";

	private static final String INACTIVE_PHONE = "+51987654322";

	private static final String UNKNOWN_PHONE = "+51999999999";

	private static final String PASSWORD = "secret";

	private static final String TEST_SECRET = "bWl0aWVuZGEtdGVzdC1zZWNyZXQtMzItYnl0ZXMhISEh";

	private static final String OTHER_SECRET = "bWl0aWVuZGEtb3RoZXItc2VjcmV0LTMyLWJ5dGVzISEh";

	private static final String BASE64URL_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";

	@Container
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

	@DynamicPropertySource
	static void datasourceProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
		registry.add("spring.datasource.username", POSTGRES::getUsername);
		registry.add("spring.datasource.password", POSTGRES::getPassword);
		registry.add("app.jwt.secret", () -> TEST_SECRET);
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void createUser() {
		jdbcTemplate.update("DELETE FROM app_user");
		String passwordHash = new BCryptPasswordEncoder().encode(PASSWORD);
		jdbcTemplate.update(
				"INSERT INTO app_user (phone, full_name, password_hash, is_superadmin, active) VALUES (?, ?, ?, ?, ?)",
				PHONE, "Test User", passwordHash, false, true);
	}

	@Test
	void loginReturnsTokenAndMeWorks() throws Exception {
		String body = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"" + PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.expiresIn").isNumber())
				.andReturn()
				.getResponse()
				.getContentAsString();

		String accessToken = JsonPath.read(body, "$.accessToken");
		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + accessToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.phone").value(PHONE))
				.andExpect(jsonPath("$.superadmin").value(false));
	}

	@Test
	void loginAcceptsLocalPeruvianFormat() throws Exception {
		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"987654321\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty());
	}

	@Test
	void wrongPasswordReturns401() throws Exception {
		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"" + PHONE + "\",\"password\":\"wrong-password\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void inactiveUserReturns401() throws Exception {
		String passwordHash = new BCryptPasswordEncoder().encode(PASSWORD);
		jdbcTemplate.update(
				"INSERT INTO app_user (phone, full_name, password_hash, is_superadmin, active) VALUES (?, ?, ?, ?, ?)",
				INACTIVE_PHONE, "Inactive User", passwordHash, false, false);

		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"" + INACTIVE_PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void unknownPhoneReturns401WithSameBodyAsWrongPassword() throws Exception {
		String unknownPhoneBody = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"" + UNKNOWN_PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isUnauthorized())
				.andReturn()
				.getResponse()
				.getContentAsString();

		String wrongPasswordBody = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"" + PHONE + "\",\"password\":\"wrong-password\"}"))
				.andExpect(status().isUnauthorized())
				.andReturn()
				.getResponse()
				.getContentAsString();

		assertEquals(wrongPasswordBody, unknownPhoneBody);
	}

	@Test
	void meWithoutTokenReturns401() throws Exception {
		mockMvc.perform(get("/api/v1/me"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void tokenSignedWithDifferentSecretReturns401() throws Exception {
		String token = accessTokenFor(OTHER_SECRET, "mitienda", Instant.now().minusSeconds(5),
				Instant.now().plusSeconds(300));

		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void tokenWithForeignIssuerReturns401() throws Exception {
		String token = accessTokenFor(TEST_SECRET, "other-issuer", Instant.now().minusSeconds(5),
				Instant.now().plusSeconds(300));

		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void expiredTokenReturns401() throws Exception {
		String token = accessTokenFor(TEST_SECRET, "mitienda", Instant.now().minusSeconds(120),
				Instant.now().minusSeconds(60));

		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void tamperedTokenReturns401() throws Exception {
		String body = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"" + PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		String accessToken = JsonPath.read(body, "$.accessToken");

		int lastIndex = accessToken.length() - 1;
		int characterIndex = BASE64URL_ALPHABET.indexOf(accessToken.charAt(lastIndex));
		char replacement = BASE64URL_ALPHABET.charAt((characterIndex + 16) % BASE64URL_ALPHABET.length());
		String tamperedToken = accessToken.substring(0, lastIndex) + replacement;

		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + tamperedToken))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void invalidPhoneReturns400() throws Exception {
		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"abc\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isBadRequest());
	}

	private static String accessTokenFor(String base64Secret, String issuer, Instant issuedAt, Instant expiresAt) {
		SecretKey secretKey = new SecretKeySpec(Base64.getDecoder().decode(base64Secret), "HmacSHA256");
		JwtEncoder encoder = new NimbusJwtEncoder(
				new ImmutableSecret<com.nimbusds.jose.proc.SecurityContext>(secretKey));
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(issuer)
				.subject("1")
				.issuedAt(issuedAt)
				.expiresAt(expiresAt)
				.claim("phone", PHONE)
				.claim("superadmin", false)
				.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

}
