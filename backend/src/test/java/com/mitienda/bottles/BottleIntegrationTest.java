package com.mitienda.bottles;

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
class BottleIntegrationTest {

	private static final String OWNER_PHONE = "+51987654370";

	private static final String SELLER_PHONE = "+51987654371";

	private static final String STRANGER_PHONE = "+51987654372";

	private static final String PASSWORD = "secret";

	private static final String TEST_SECRET = "bWl0aWVuZGEtdGVzdC1zZWNyZXQtMzItYnl0ZXMhISEh";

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

	private long shopAId;

	private long shopBId;

	private long customerAId;

	private long customerBId;

	@BeforeEach
	void seedData() {
		jdbcTemplate.update("DELETE FROM bottle_movement");
		jdbcTemplate.update("DELETE FROM credit_movement");
		jdbcTemplate.update("DELETE FROM stock_movement");
		jdbcTemplate.update("DELETE FROM sale_item");
		jdbcTemplate.update("DELETE FROM sale");
		jdbcTemplate.update("DELETE FROM cash_session");
		jdbcTemplate.update("DELETE FROM product");
		jdbcTemplate.update("DELETE FROM customer");
		jdbcTemplate.update("DELETE FROM shop_membership");
		jdbcTemplate.update("DELETE FROM shop");
		jdbcTemplate.update("DELETE FROM app_user");

		String passwordHash = new BCryptPasswordEncoder().encode(PASSWORD);
		long ownerId = insertUser(OWNER_PHONE, passwordHash);
		long sellerId = insertUser(SELLER_PHONE, passwordHash);
		insertUser(STRANGER_PHONE, passwordHash);

		shopAId = insertShop("Tienda A", true);
		shopBId = insertShop("Tienda B", true);

		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopAId, ownerId, "OWNER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopAId, sellerId, "SELLER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopBId, ownerId, "OWNER");

		customerAId = insertCustomer(shopAId, "Vecina Rosa", "+51987654321");
		customerBId = insertCustomer(shopBId, "Cliente B", null);
	}

	@Test
	void ownerRegistersBottleOutAndReadsBalances() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"OUT\",\"bottleQty\":3,\"depositAmount\":6.00,\"note\":\"Botellas verdes\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.movementType").value("OUT"))
				.andExpect(jsonPath("$.bottleQty").value(3))
				.andExpect(jsonPath("$.depositAmount").value(6.0))
				.andExpect(jsonPath("$.note").value("Botellas verdes"))
				.andExpect(jsonPath("$.createdAt").isNotEmpty());

		mockMvc.perform(get(bottlesUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.customerId").value((int) customerAId))
				.andExpect(jsonPath("$.bottlesHeld").value(3))
				.andExpect(jsonPath("$.depositHeld").value(6.0));
	}

	@Test
	void returnReducesBalances() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"OUT\",\"bottleQty\":3,\"depositAmount\":6.00}"))
				.andExpect(status().isCreated());

		mockMvc.perform(post(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"RETURNED\",\"bottleQty\":2,\"depositAmount\":4.00}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.bottleQty").value(-2))
				.andExpect(jsonPath("$.depositAmount").value(-4.0));

		mockMvc.perform(get(bottlesUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.bottlesHeld").value(1))
				.andExpect(jsonPath("$.depositHeld").value(2.0));
	}

	@Test
	void sellerCanRegisterBottleMovement() throws Exception {
		String token = login(SELLER_PHONE);

		mockMvc.perform(post(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"OUT\",\"bottleQty\":1,\"depositAmount\":2.00}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.bottleQty").value(1));
	}

	@Test
	void strangerCannotRegisterBottleMovement() throws Exception {
		String token = login(STRANGER_PHONE);

		mockMvc.perform(post(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"OUT\",\"bottleQty\":1,\"depositAmount\":2.00}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void invalidBottleQtyRejected() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"OUT\",\"bottleQty\":0,\"depositAmount\":2.00}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void returnStoresSignedValues() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"RETURNED\",\"bottleQty\":1,\"depositAmount\":2.50}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.movementType").value("RETURNED"))
				.andExpect(jsonPath("$.bottleQty").value(-1))
				.andExpect(jsonPath("$.depositAmount").value(-2.5));
	}

	@Test
	void customerFromAnotherShopRejected() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(movementsUrl(shopAId, customerBId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"OUT\",\"bottleQty\":1,\"depositAmount\":2.00}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void movementsListedNewestFirst() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"OUT\",\"bottleQty\":3,\"depositAmount\":6.00}"))
				.andExpect(status().isCreated());

		mockMvc.perform(post(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"RETURNED\",\"bottleQty\":1,\"depositAmount\":2.00}"))
				.andExpect(status().isCreated());

		mockMvc.perform(get(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].movementType").value("RETURNED"))
				.andExpect(jsonPath("$[1].movementType").value("OUT"));
	}

	@Test
	void zeroDepositAllowed() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(movementsUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"OUT\",\"bottleQty\":1}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.bottleQty").value(1))
				.andExpect(jsonPath("$.depositAmount").value(0));

		mockMvc.perform(get(bottlesUrl(shopAId, customerAId))
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.bottlesHeld").value(1))
				.andExpect(jsonPath("$.depositHeld").value(0));
	}

	private long insertUser(String phone, String passwordHash) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO app_user (phone, full_name, password_hash, is_superadmin, active) VALUES (?, ?, ?, ?, ?) RETURNING id",
				Long.class, phone, "Test User", passwordHash, false, true);
	}

	private long insertShop(String name, boolean usesCashDrawer) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO shop (name, active, uses_cash_drawer) VALUES (?, ?, ?) RETURNING id",
				Long.class, name, true, usesCashDrawer);
	}

	private long insertCustomer(long shopId, String name, String phone) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO customer (shop_id, name, phone, active) VALUES (?, ?, ?, ?) RETURNING id",
				Long.class, shopId, name, phone, true);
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

	private static String bottlesUrl(long shopId, long customerId) {
		return "/api/v1/shops/" + shopId + "/customers/" + customerId + "/bottles";
	}

	private static String movementsUrl(long shopId, long customerId) {
		return "/api/v1/shops/" + shopId + "/customers/" + customerId + "/bottle-movements";
	}

}
