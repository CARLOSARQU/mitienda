package com.mitienda.shop;

import java.math.BigDecimal;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class SellerManagementIntegrationTest {

	private static final String OWNER_PHONE = "+51987654380";

	private static final String SELLER_PHONE = "+51987654381";

	private static final String OTHER_OWNER_PHONE = "+51987654382";

	private static final String OTHER_SELLER_PHONE = "+51987654383";

	private static final String PASSWORD = "secret";

	private static final String NEW_SELLER_PASSWORD = "seller123";

	private static final String RESET_PASSWORD = "nuevoSecret1";

	private static final String TEST_SECRET = "bWl0aWVuZGEtdGVzdC1zZWNyZXQtMzItYnl0ZXMhISEh";

	private static final String SELLERS_URL = "/api/v1/shops/%d/sellers";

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

	@Autowired
	private PasswordEncoder passwordEncoder;

	private long ownerId;

	private long sellerId;

	private long otherOwnerId;

	private long otherSellerId;

	private long shopId;

	private long otherShopId;

	private long productId;

	@BeforeEach
	void seedData() {
		jdbcTemplate.update("DELETE FROM credit_movement");
		jdbcTemplate.update("DELETE FROM stock_movement");
		jdbcTemplate.update("DELETE FROM sale_item");
		jdbcTemplate.update("DELETE FROM sale");
		jdbcTemplate.update("DELETE FROM cash_session");
		jdbcTemplate.update("DELETE FROM bottle_movement");
		jdbcTemplate.update("DELETE FROM product");
		jdbcTemplate.update("DELETE FROM shop_membership");
		jdbcTemplate.update("DELETE FROM shop");
		jdbcTemplate.update("DELETE FROM app_user");

		String passwordHash = passwordEncoder.encode(PASSWORD);
		ownerId = insertUser(OWNER_PHONE, passwordHash, "Seed Owner", "owner@example.com");
		sellerId = insertUser(SELLER_PHONE, passwordHash, "Seed Seller", "seller@example.com");
		otherOwnerId = insertUser(OTHER_OWNER_PHONE, passwordHash, "Other Owner", "other@example.com");
		otherSellerId = insertUser(OTHER_SELLER_PHONE, passwordHash, "Other Seller", null);

		shopId = insertShop("Tienda Ventas", false);
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)", shopId, ownerId,
				"OWNER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)", shopId, sellerId,
				"SELLER");

		otherShopId = insertShop("Tienda Otra", false);
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)", otherShopId,
				otherOwnerId, "OWNER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)", otherShopId,
				otherSellerId, "SELLER");

		productId = jdbcTemplate.queryForObject(
				"INSERT INTO product (shop_id, name, sale_price, active) VALUES (?, ?, ?, true) RETURNING id",
				Long.class, shopId, "Agua", new BigDecimal("2.50"));
	}

	@Test
	void ownerListsSellersOrderedByIdExcludingOwners() throws Exception {
		long secondSellerId = insertUser("+51987654386", passwordEncoder.encode(PASSWORD), "Zeta Vendedor", null);
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)", shopId,
				secondSellerId, "SELLER");
		String token = login(OWNER_PHONE, PASSWORD);

		mockMvc.perform(get(SELLERS_URL.formatted(shopId)).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].id").value((int) sellerId))
				.andExpect(jsonPath("$[0].phone").value(SELLER_PHONE))
				.andExpect(jsonPath("$[0].fullName").value("Seed Seller"))
				.andExpect(jsonPath("$[0].email").value("seller@example.com"))
				.andExpect(jsonPath("$[0].active").value(true))
				.andExpect(jsonPath("$[1].id").value((int) secondSellerId))
				.andExpect(jsonPath("$[1].fullName").value("Zeta Vendedor"))
				.andExpect(jsonPath("$[1].email").value(nullValue()));
	}

	@Test
	void ownerCreatesSellerWhoCanLogInSellAndConsultButNotAdminister() throws Exception {
		String token = login(OWNER_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int membershipsBefore = countMemberships();

		String responseBody = createSellerRequest(token, shopId,
				"{\"phone\":\"987 654 385\",\"fullName\":\"  Luis Vendedor  \",\"email\":\"  luis@example.com  \","
						+ "\"password\":\"" + NEW_SELLER_PASSWORD + "\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.phone").value("+51987654385"))
				.andExpect(jsonPath("$.fullName").value("Luis Vendedor"))
				.andExpect(jsonPath("$.email").value("luis@example.com"))
				.andExpect(jsonPath("$.active").value(true))
				.andReturn()
				.getResponse()
				.getContentAsString();
		long newSellerId = ((Number) JsonPath.read(responseBody, "$.id")).longValue();

		assertEquals(usersBefore + 1, countUsers());
		assertEquals(membershipsBefore + 1, countMemberships());

		String passwordHash = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, newSellerId);
		assertNotEquals(NEW_SELLER_PASSWORD, passwordHash);
		assertTrue(passwordEncoder.matches(NEW_SELLER_PASSWORD, passwordHash));
		assertFalse(responseBody.contains(NEW_SELLER_PASSWORD));
		assertFalse(responseBody.contains(passwordHash));

		Boolean userRow = jdbcTemplate.queryForObject(
				"SELECT is_superadmin = false AND active = true AND phone = '+51987654385'"
						+ " AND full_name = 'Luis Vendedor' AND email = 'luis@example.com' FROM app_user WHERE id = ?",
				Boolean.class, newSellerId);
		assertTrue(Boolean.TRUE.equals(userRow));
		assertEquals("SELLER", jdbcTemplate.queryForObject(
				"SELECT role FROM shop_membership WHERE shop_id = ? AND user_id = ?", String.class, shopId,
				newSellerId));

		String sellerToken = login("+51987654385", NEW_SELLER_PASSWORD);
		mockMvc.perform(get("/api/v1/me/shops").header("Authorization", "Bearer " + sellerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].shopId").value((int) shopId))
				.andExpect(jsonPath("$[0].shopName").value("Tienda Ventas"))
				.andExpect(jsonPath("$[0].role").value("SELLER"));
		mockMvc.perform(get("/api/v1/shops/" + shopId + "/products")
						.header("Authorization", "Bearer " + sellerToken))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/v1/shops/" + shopId + "/sales")
						.header("Authorization", "Bearer " + sellerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"paymentType\":\"CASH\",\"paymentMethod\":\"CASH\",\"items\":[{\"productId\":"
								+ productId + ",\"quantity\":1}]}"))
				.andExpect(status().isCreated());
		mockMvc.perform(get("/api/v1/shops/" + shopId + "/sales")
						.header("Authorization", "Bearer " + sellerToken))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/v1/admin/shops").header("Authorization", "Bearer " + sellerToken))
				.andExpect(status().isForbidden());
		mockMvc.perform(get(SELLERS_URL.formatted(shopId)).header("Authorization", "Bearer " + sellerToken))
				.andExpect(status().isForbidden());
	}

	@Test
	void createSellerNormalizesBlankEmailToNull() throws Exception {
		String token = login(OWNER_PHONE, PASSWORD);

		createSellerRequest(token, shopId,
				"{\"phone\":\"987654386\",\"fullName\":\"Sin Correo\",\"email\":\"   \",\"password\":\""
						+ NEW_SELLER_PASSWORD + "\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.email").value(nullValue()));
		assertEquals(null, jdbcTemplate.queryForObject(
				"SELECT email FROM app_user WHERE phone = '+51987654386'", String.class));
	}

	@Test
	void createSellerRejectsInvalidFieldsWithoutCreatingRows() throws Exception {
		String token = login(OWNER_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int membershipsBefore = countMemberships();

		for (String phone : List.of("abc", "123456789", "98765432")) {
			createSellerRequest(token, shopId, "{\"phone\":\"" + phone + "\",\"fullName\":\"X\",\"password\":\""
					+ NEW_SELLER_PASSWORD + "\"}")
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.detail").value("Invalid Peruvian mobile phone number"));
		}
		createSellerRequest(token, shopId, "{\"fullName\":\"X\",\"password\":\"" + NEW_SELLER_PASSWORD + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Phone number is required"));
		createSellerRequest(token, shopId,
				"{\"phone\":\"987654387\",\"fullName\":\"   \",\"password\":\"" + NEW_SELLER_PASSWORD + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Seller full name is required"));
		createSellerRequest(token, shopId,
				"{\"phone\":\"987654387\",\"fullName\":\"X\",\"email\":\"not-an-email\",\"password\":\""
						+ NEW_SELLER_PASSWORD + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Invalid email address"));
		createSellerRequest(token, shopId,
				"{\"phone\":\"987654387\",\"fullName\":\"X\",\"password\":\"1234567\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Password must be at least 8 characters"));
		createSellerRequest(token, shopId, "{\"phone\":\"987654387\",\"fullName\":\"X\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Password must be at least 8 characters"));
		createSellerRequest(token, shopId,
				"{\"phone\":\"987 654 381\",\"fullName\":\"X\",\"password\":\"" + NEW_SELLER_PASSWORD + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("A user with this phone already exists"));
		createSellerRequest(token, shopId,
				"{\"phone\":\"987654388\",\"fullName\":\"X\",\"email\":\"seller@example.com\",\"password\":\""
						+ NEW_SELLER_PASSWORD + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("A user with this email already exists"));

		assertEquals(usersBefore, countUsers());
		assertEquals(membershipsBefore, countMemberships());

		createSellerRequest(token, shopId,
				"{\"phone\":\"987654389\",\"fullName\":\"Ok\",\"password\":\"12345678\"}")
				.andExpect(status().isCreated());
	}

	@Test
	void ownerResetsSellerPasswordAndNewPasswordLogsIn() throws Exception {
		jdbcTemplate.update("UPDATE app_user SET updated_at = TIMESTAMPTZ '2000-01-01 00:00:00+00' WHERE id = ?",
				sellerId);
		String hashBefore = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, sellerId);
		String ownerHashBefore = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, ownerId);
		String token = login(OWNER_PHONE, PASSWORD);

		resetSellerRequest(token, shopId, sellerId, "{\"password\":\"" + RESET_PASSWORD + "\"}")
				.andExpect(status().isNoContent())
				.andExpect(content().string(""));

		String hashAfter = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, sellerId);
		assertNotEquals(hashBefore, hashAfter);
		assertTrue(passwordEncoder.matches(RESET_PASSWORD, hashAfter));
		assertEquals(ownerHashBefore, jdbcTemplate.queryForObject(
				"SELECT password_hash FROM app_user WHERE id = ?", String.class, ownerId));
		Boolean updated = jdbcTemplate.queryForObject(
				"SELECT updated_at > TIMESTAMPTZ '2000-01-01 00:00:00+00' FROM app_user WHERE id = ?",
				Boolean.class, sellerId);
		assertTrue(Boolean.TRUE.equals(updated));

		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"" + SELLER_PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isUnauthorized());
		String newToken = login(SELLER_PHONE, RESET_PASSWORD);
		mockMvc.perform(get("/api/v1/me/shops").header("Authorization", "Bearer " + newToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].role").value("SELLER"));
	}

	@Test
	void resetSellerPasswordRejectsShortOrMissingPassword() throws Exception {
		String token = login(OWNER_PHONE, PASSWORD);
		String hashBefore = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, sellerId);

		resetSellerRequest(token, shopId, sellerId, "{\"password\":\"1234567\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Password must be at least 8 characters"));
		resetSellerRequest(token, shopId, sellerId, "{}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Password must be at least 8 characters"));

		assertEquals(hashBefore, jdbcTemplate.queryForObject(
				"SELECT password_hash FROM app_user WHERE id = ?", String.class, sellerId));
	}

	@Test
	void resetSellerPasswordReturns404ForNonSellerTargets() throws Exception {
		String token = login(OWNER_PHONE, PASSWORD);
		String validBody = "{\"password\":\"" + RESET_PASSWORD + "\"}";

		resetSellerRequest(token, shopId, 999999L, validBody)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Seller not found"));
		resetSellerRequest(token, shopId, ownerId, validBody)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Seller not found"));
		resetSellerRequest(token, shopId, otherSellerId, validBody)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Seller not found"));
		resetSellerRequest(token, shopId, otherOwnerId, validBody)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Seller not found"));

		assertTrue(passwordEncoder.matches(PASSWORD, jdbcTemplate.queryForObject(
				"SELECT password_hash FROM app_user WHERE id = ?", String.class, sellerId)));
		assertTrue(passwordEncoder.matches(PASSWORD, jdbcTemplate.queryForObject(
				"SELECT password_hash FROM app_user WHERE id = ?", String.class, ownerId)));
		assertTrue(passwordEncoder.matches(PASSWORD, jdbcTemplate.queryForObject(
				"SELECT password_hash FROM app_user WHERE id = ?", String.class, otherSellerId)));
	}

	@Test
	void sellerAndNonMembersCannotManageSellers() throws Exception {
		String sellerToken = login(SELLER_PHONE, PASSWORD);
		String otherOwnerToken = login(OTHER_OWNER_PHONE, PASSWORD);
		String body = "{\"phone\":\"987654390\",\"fullName\":\"X\",\"password\":\"" + NEW_SELLER_PASSWORD + "\"}";
		String resetBody = "{\"password\":\"" + RESET_PASSWORD + "\"}";
		String hashBefore = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, sellerId);

		mockMvc.perform(get(SELLERS_URL.formatted(shopId)).header("Authorization", "Bearer " + sellerToken))
				.andExpect(status().isForbidden());
		createSellerRequest(sellerToken, shopId, body).andExpect(status().isForbidden());
		resetSellerRequest(sellerToken, shopId, sellerId, resetBody).andExpect(status().isForbidden());

		mockMvc.perform(get(SELLERS_URL.formatted(shopId)).header("Authorization", "Bearer " + otherOwnerToken))
				.andExpect(status().isForbidden());
		createSellerRequest(otherOwnerToken, shopId, body).andExpect(status().isForbidden());
		resetSellerRequest(otherOwnerToken, shopId, sellerId, resetBody).andExpect(status().isForbidden());

		mockMvc.perform(get(SELLERS_URL.formatted(shopId))).andExpect(status().isUnauthorized());
		mockMvc.perform(post(SELLERS_URL.formatted(shopId)).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post(SELLERS_URL.formatted(shopId) + "/" + sellerId + "/reset-password")
						.contentType(MediaType.APPLICATION_JSON)
						.content(resetBody))
				.andExpect(status().isUnauthorized());

		assertEquals(hashBefore, jdbcTemplate.queryForObject(
				"SELECT password_hash FROM app_user WHERE id = ?", String.class, sellerId));
	}

	private ResultActions createSellerRequest(String token, long targetShopId, String body) throws Exception {
		return mockMvc.perform(post(SELLERS_URL.formatted(targetShopId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body));
	}

	private ResultActions resetSellerRequest(String token, long targetShopId, long userId, String body)
			throws Exception {
		return mockMvc.perform(post(SELLERS_URL.formatted(targetShopId) + "/" + userId + "/reset-password")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body));
	}

	private long insertUser(String phone, String passwordHash, String fullName, String email) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO app_user (phone, email, full_name, password_hash, is_superadmin, active) VALUES (?, ?, ?, ?, false, true) RETURNING id",
				Long.class, phone, email, fullName, passwordHash);
	}

	private long insertShop(String name, boolean usesCashDrawer) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO shop (name, active, uses_cash_drawer) VALUES (?, true, ?) RETURNING id", Long.class,
				name, usesCashDrawer);
	}

	private int countUsers() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class);
	}

	private int countMemberships() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shop_membership", Integer.class);
	}

	private String login(String phone, String password) throws Exception {
		String body = mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"" + phone + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		return JsonPath.read(body, "$.accessToken");
	}

}
