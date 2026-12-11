package com.mitienda.shop;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ShopAccessIntegrationTest {

	private static final String OWNER_PHONE = "+51987654330";

	private static final String SELLER_PHONE = "+51987654331";

	private static final String STRANGER_PHONE = "+51987654332";

	private static final String PASSWORD = "secret";

	private static final String TEST_SECRET = "bWl0aWVuZGEtdGVzdC1zZWNyZXQtMzItYnl0ZXMhISEh";

	private static final String SHOP_NAME = "Tienda A";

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

	private long shopId;

	@BeforeEach
	void seedData() {
		jdbcTemplate.update("DELETE FROM shop_membership");
		jdbcTemplate.update("DELETE FROM shop");
		jdbcTemplate.update("DELETE FROM app_user");

		String passwordHash = new BCryptPasswordEncoder().encode(PASSWORD);
		long ownerId = insertUser(OWNER_PHONE, passwordHash);
		long sellerId = insertUser(SELLER_PHONE, passwordHash);
		insertUser(STRANGER_PHONE, passwordHash);

		shopId = jdbcTemplate.queryForObject(
				"INSERT INTO shop (name, active) VALUES (?, ?) RETURNING id", Long.class, SHOP_NAME, true);

		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopId, ownerId, "OWNER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopId, sellerId, "SELLER");
	}

	@Test
	void myShopsReturnsMembershipForOwner() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(get("/api/v1/me/shops").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].shopId").value((int) shopId))
				.andExpect(jsonPath("$[0].shopName").value(SHOP_NAME))
				.andExpect(jsonPath("$[0].role").value("OWNER"));
	}

	@Test
	void myShopsIsEmptyForUserWithoutMemberships() throws Exception {
		String token = login(STRANGER_PHONE);

		mockMvc.perform(get("/api/v1/me/shops").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void shopDetailsRequiresMembership() throws Exception {
		String token = login(STRANGER_PHONE);

		mockMvc.perform(get("/api/v1/shops/" + shopId).header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());
	}

	@Test
	void shopDetailsReturnsShopForSeller() throws Exception {
		String token = login(SELLER_PHONE);

		mockMvc.perform(get("/api/v1/shops/" + shopId).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value((int) shopId))
				.andExpect(jsonPath("$.name").value(SHOP_NAME))
				.andExpect(jsonPath("$.active").value(true));
	}

	@Test
	void myShopsWithoutTokenReturns401() throws Exception {
		mockMvc.perform(get("/api/v1/me/shops"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void shopDetailsWithoutTokenReturns401() throws Exception {
		mockMvc.perform(get("/api/v1/shops/" + shopId))
				.andExpect(status().isUnauthorized());
	}

	private long insertUser(String phone, String passwordHash) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO app_user (phone, full_name, password_hash, is_superadmin, active) VALUES (?, ?, ?, ?, ?) RETURNING id",
				Long.class, phone, "Test User", passwordHash, false, true);
	}

	private String login(String phone) throws Exception {
		String body = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"" + phone + "\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		return JsonPath.read(body, "$.accessToken");
	}

}
