package com.mitienda.shop;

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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AdminShopConfigIntegrationTest {

	private static final String SUPERADMIN_PHONE = "+51987654370";

	private static final String OWNER_PHONE = "+51987654371";

	private static final String SELLER_PHONE = "+51987654372";

	private static final String OTHER_OWNER_PHONE = "+51987654373";

	private static final String PASSWORD = "secret";

	private static final String NEW_OWNER_PASSWORD = "secret123";

	private static final String RESET_PASSWORD = "newsecret123";

	private static final String TEST_SECRET = "bWl0aWVuZGEtdGVzdC1zZWNyZXQtMzItYnl0ZXMhISEh";

	private static final String ADMIN_SHOPS_URL = "/api/v1/admin/shops";

	private static final String SEED_SHOP_NAME = "Tienda Base";

	private static final String SEED_SHOP_ADDRESS = "Av. Siempre Viva 123";

	private static final String SEED_SHOP_PHONE = "+51987654399";

	private static final String SEED_OWNER_EMAIL = "seed@example.com";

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

	private long seededOwnerId;

	private long seededSellerId;

	private long seededShopId;

	private long otherShopId;

	private long otherOwnerId;

	@BeforeEach
	void seedData() {
		jdbcTemplate.update("DELETE FROM shop_membership");
		jdbcTemplate.update("DELETE FROM shop");
		jdbcTemplate.update("DELETE FROM app_user");

		String passwordHash = passwordEncoder.encode(PASSWORD);
		insertUser(SUPERADMIN_PHONE, passwordHash, true, "Super Admin", null, true);
		seededOwnerId = insertUser(OWNER_PHONE, passwordHash, false, "Seed Owner", SEED_OWNER_EMAIL, true);
		seededSellerId = insertUser(SELLER_PHONE, passwordHash, false, "Seed Seller", "seller@example.com", true);
		otherOwnerId = insertUser(OTHER_OWNER_PHONE, passwordHash, false, "Other Owner", "other@example.com", true);

		seededShopId = insertShop(SEED_SHOP_NAME, true, SEED_SHOP_ADDRESS, SEED_SHOP_PHONE);
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				seededShopId, seededOwnerId, "OWNER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				seededShopId, seededSellerId, "SELLER");

		otherShopId = insertShop("Tienda Otra", false, null, null);
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				otherShopId, otherOwnerId, "OWNER");
	}

	@Test
	void superadminUpdatesShopConfiguration() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		jdbcTemplate.update("UPDATE shop SET updated_at = TIMESTAMPTZ '2000-01-01 00:00:00+00' WHERE id = ?",
				seededShopId);

		putShopRequest(token, seededShopId,
				"{\"name\":\"  Tienda Renovada  \",\"address\":\"  Jr. Comercio 456  \",\"phone\":\"+51 987-654-321\","
						+ "\"usesCashDrawer\":false}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value((int) seededShopId))
				.andExpect(jsonPath("$.name").value("Tienda Renovada"))
				.andExpect(jsonPath("$.address").value("Jr. Comercio 456"))
				.andExpect(jsonPath("$.phone").value("+51987654321"))
				.andExpect(jsonPath("$.usesCashDrawer").value(false))
				.andExpect(jsonPath("$.active").value(true))
				.andExpect(jsonPath("$.owners.length()").value(1))
				.andExpect(jsonPath("$.owners[0].id").value((int) seededOwnerId))
				.andExpect(jsonPath("$.owners[0].phone").value(OWNER_PHONE))
				.andExpect(jsonPath("$.owners[0].fullName").value("Seed Owner"))
				.andExpect(jsonPath("$.owners[0].email").value(SEED_OWNER_EMAIL));

		Boolean stored = jdbcTemplate.queryForObject(
				"SELECT name = 'Tienda Renovada' AND address = 'Jr. Comercio 456' AND phone = '+51987654321'"
						+ " AND uses_cash_drawer = false AND active = true"
						+ " AND updated_at > TIMESTAMPTZ '2000-01-01 00:00:00+00' FROM shop WHERE id = ?",
				Boolean.class, seededShopId);
		assertTrue(Boolean.TRUE.equals(stored));
	}

	@Test
	void updateShopNormalizesPhoneVariants() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);

		putShopRequest(token, seededShopId, "{\"name\":\"" + SEED_SHOP_NAME + "\",\"phone\":\"987 654 321\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.phone").value("+51987654321"));
		assertEquals("+51987654321", jdbcTemplate.queryForObject(
				"SELECT phone FROM shop WHERE id = ?", String.class, seededShopId));

		putShopRequest(token, seededShopId, "{\"name\":\"" + SEED_SHOP_NAME + "\",\"phone\":\"+51 987-654-322\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.phone").value("+51987654322"));

		putShopRequest(token, seededShopId, "{\"name\":\"" + SEED_SHOP_NAME + "\",\"phone\":\"51987654323\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.phone").value("+51987654323"));
		assertEquals("+51987654323", jdbcTemplate.queryForObject(
				"SELECT phone FROM shop WHERE id = ?", String.class, seededShopId));
	}

	@Test
	void updateShopClearsBlankAddressAndPhoneToNull() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);

		putShopRequest(token, seededShopId, "{\"name\":\"" + SEED_SHOP_NAME + "\",\"address\":\"   \",\"phone\":\"   \"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.address").value(nullValue()))
				.andExpect(jsonPath("$.phone").value(nullValue()));
		assertNull(jdbcTemplate.queryForObject("SELECT address FROM shop WHERE id = ?", String.class, seededShopId));
		assertNull(jdbcTemplate.queryForObject("SELECT phone FROM shop WHERE id = ?", String.class, seededShopId));

		putShopRequest(token, seededShopId,
				"{\"name\":\"" + SEED_SHOP_NAME + "\",\"address\":\"Calle 1\",\"phone\":\"987654321\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.address").value("Calle 1"))
				.andExpect(jsonPath("$.phone").value("+51987654321"));

		putShopRequest(token, seededShopId, "{\"name\":\"" + SEED_SHOP_NAME + "\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.address").value(nullValue()))
				.andExpect(jsonPath("$.phone").value(nullValue()));
		assertNull(jdbcTemplate.queryForObject("SELECT address FROM shop WHERE id = ?", String.class, seededShopId));
		assertNull(jdbcTemplate.queryForObject("SELECT phone FROM shop WHERE id = ?", String.class, seededShopId));
	}

	@Test
	void updateShopTogglesAndKeepsUsesCashDrawerWhenOmittedOrNull() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);

		putShopRequest(token, seededShopId, "{\"name\":\"" + SEED_SHOP_NAME + "\",\"usesCashDrawer\":false}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usesCashDrawer").value(false));

		putShopRequest(token, seededShopId, "{\"name\":\"" + SEED_SHOP_NAME + "\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usesCashDrawer").value(false));

		putShopRequest(token, seededShopId, "{\"name\":\"" + SEED_SHOP_NAME + "\",\"usesCashDrawer\":null}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usesCashDrawer").value(false));

		putShopRequest(token, seededShopId, "{\"name\":\"" + SEED_SHOP_NAME + "\",\"usesCashDrawer\":true}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usesCashDrawer").value(true));

		putShopRequest(token, seededShopId, "{\"name\":\"" + SEED_SHOP_NAME + "\",\"usesCashDrawer\":null}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.usesCashDrawer").value(true));
		Boolean stored = jdbcTemplate.queryForObject(
				"SELECT uses_cash_drawer FROM shop WHERE id = ?", Boolean.class, seededShopId);
		assertEquals(true, stored);
	}

	@Test
	void updateShopRejectsBlankNameAndInvalidPhoneWithoutChangingShop() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);

		for (String body : List.of("{\"name\":\"   \"}", "{\"name\":\"\"}", "{}")) {
			putShopRequest(token, seededShopId, body)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.detail").value("Shop name is required"));
		}
		for (String phone : List.of("abc", "123456789", "98765432")) {
			putShopRequest(token, seededShopId,
					"{\"name\":\"" + SEED_SHOP_NAME + "\",\"phone\":\"" + phone + "\"}")
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.detail").value("Invalid Peruvian mobile phone number"));
		}
		Boolean unchanged = jdbcTemplate.queryForObject(
				"SELECT name = ? AND address = ? AND phone = ? AND uses_cash_drawer = true FROM shop WHERE id = ?",
				Boolean.class, SEED_SHOP_NAME, SEED_SHOP_ADDRESS, SEED_SHOP_PHONE, seededShopId);
		assertTrue(Boolean.TRUE.equals(unchanged));
	}

	@Test
	void updateShopUnknownShopReturns404() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);

		putShopRequest(token, 999999L,
				"{\"name\":\"Bodega\",\"address\":\"Calle 1\",\"phone\":\"987654321\",\"usesCashDrawer\":true}")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Shop not found"));
	}

	@Test
	void updateShopRequiresSuperadmin() throws Exception {
		String ownerToken = login(OWNER_PHONE, PASSWORD);

		putShopRequest(ownerToken, seededShopId, "{\"name\":\"Intento\"}")
				.andExpect(status().isForbidden());
		mockMvc.perform(put(ADMIN_SHOPS_URL + "/" + seededShopId)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Intento\"}"))
				.andExpect(status().isUnauthorized());

		String storedName = jdbcTemplate.queryForObject("SELECT name FROM shop WHERE id = ?", String.class,
				seededShopId);
		assertEquals(SEED_SHOP_NAME, storedName);
	}

	@Test
	void listShopsIncludesAddressAndPhone() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);

		mockMvc.perform(get(ADMIN_SHOPS_URL).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].id").value((int) seededShopId))
				.andExpect(jsonPath("$[0].name").value(SEED_SHOP_NAME))
				.andExpect(jsonPath("$[0].address").value(SEED_SHOP_ADDRESS))
				.andExpect(jsonPath("$[0].phone").value(SEED_SHOP_PHONE))
				.andExpect(jsonPath("$[1].id").value((int) otherShopId))
				.andExpect(jsonPath("$[1].address").value(nullValue()))
				.andExpect(jsonPath("$[1].phone").value(nullValue()));
	}

	@Test
	void superadminAddsSecondOwnerWhoCanLogIn() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int shopsBefore = countShops();
		int membershipsBefore = countMemberships();
		int ownerMembershipsBefore = countOwnerMemberships(seededShopId);

		String responseBody = addOwnerRequest(token, seededShopId,
				"{\"phone\":\"987 654 322\",\"fullName\":\"  Ana Torres  \",\"email\":\"  ana@example.com  \","
						+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.phone").value("+51987654322"))
				.andExpect(jsonPath("$.fullName").value("Ana Torres"))
				.andExpect(jsonPath("$.email").value("ana@example.com"))
				.andReturn()
				.getResponse()
				.getContentAsString();
		long newOwnerId = ((Number) JsonPath.read(responseBody, "$.id")).longValue();

		assertEquals(usersBefore + 1, countUsers());
		assertEquals(shopsBefore, countShops());
		assertEquals(membershipsBefore + 1, countMemberships());
		assertEquals(ownerMembershipsBefore + 1, countOwnerMemberships(seededShopId));

		String passwordHash = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, newOwnerId);
		assertNotEquals(NEW_OWNER_PASSWORD, passwordHash);
		assertTrue(passwordEncoder.matches(NEW_OWNER_PASSWORD, passwordHash));
		assertFalse(responseBody.contains(NEW_OWNER_PASSWORD));
		assertFalse(responseBody.contains(passwordHash));

		Boolean userRow = jdbcTemplate.queryForObject(
				"SELECT is_superadmin = false AND active = true AND phone = '+51987654322'"
						+ " AND full_name = 'Ana Torres' AND email = 'ana@example.com' FROM app_user WHERE id = ?",
				Boolean.class, newOwnerId);
		assertTrue(Boolean.TRUE.equals(userRow));
		String membershipRole = jdbcTemplate.queryForObject(
				"SELECT role FROM shop_membership WHERE shop_id = ? AND user_id = ?", String.class, seededShopId,
				newOwnerId);
		assertEquals("OWNER", membershipRole);

		mockMvc.perform(get(ADMIN_SHOPS_URL).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value((int) seededShopId))
				.andExpect(jsonPath("$[0].owners.length()").value(2))
				.andExpect(jsonPath("$[0].owners[0].id").value((int) seededOwnerId))
				.andExpect(jsonPath("$[0].owners[1].id").value((int) newOwnerId))
				.andExpect(jsonPath("$[0].owners[1].phone").value("+51987654322"))
				.andExpect(jsonPath("$[0].owners[1].fullName").value("Ana Torres"))
				.andExpect(jsonPath("$[0].owners[1].email").value("ana@example.com"));

		String ownerToken = login("987654322", NEW_OWNER_PASSWORD);
		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + ownerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value((int) newOwnerId))
				.andExpect(jsonPath("$.superadmin").value(false));
		mockMvc.perform(get("/api/v1/me/shops").header("Authorization", "Bearer " + ownerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].shopId").value((int) seededShopId))
				.andExpect(jsonPath("$[0].shopName").value(SEED_SHOP_NAME))
				.andExpect(jsonPath("$[0].role").value("OWNER"));
	}

	@Test
	void addOwnerStoresBlankEmailAsNull() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);

		addOwnerRequest(token, seededShopId,
				"{\"phone\":\"987654324\",\"fullName\":\"Luis\",\"email\":\"   \",\"password\":\""
						+ NEW_OWNER_PASSWORD + "\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.phone").value("+51987654324"))
				.andExpect(jsonPath("$.email").value(nullValue()));
		String storedEmail = jdbcTemplate.queryForObject(
				"SELECT email FROM app_user WHERE phone = '+51987654324'", String.class);
		assertNull(storedEmail);
	}

	@Test
	void addOwnerRejectsDuplicatePhoneAndEmailWithoutCreating() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int shopsBefore = countShops();
		int membershipsBefore = countMemberships();

		addOwnerRequest(token, seededShopId,
				"{\"phone\":\"+51 987 654 371\",\"fullName\":\"Otra Persona\",\"email\":\"nueva@example.com\","
						+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("A user with this phone already exists"));
		addOwnerRequest(token, seededShopId,
				"{\"phone\":\"987654398\",\"fullName\":\"Otra Persona\",\"email\":\"  seed@example.com  \","
						+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("A user with this email already exists"));

		assertEquals(usersBefore, countUsers());
		assertEquals(shopsBefore, countShops());
		assertEquals(membershipsBefore, countMemberships());
	}

	@Test
	void addOwnerRejectsInvalidFieldsWithoutCreating() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int shopsBefore = countShops();
		int membershipsBefore = countMemberships();
		String validPassword = "\"password\":\"" + NEW_OWNER_PASSWORD + "\"";

		addOwnerRequest(token, seededShopId, "{\"fullName\":\"Maria\"," + validPassword + "}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Phone number is required"));
		for (String phone : List.of("abc", "123456789", "98765432")) {
			addOwnerRequest(token, seededShopId,
					"{\"phone\":\"" + phone + "\",\"fullName\":\"Maria\"," + validPassword + "}")
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.detail").value("Invalid Peruvian mobile phone number"));
		}

		for (String fullName : List.of("", "   ")) {
			addOwnerRequest(token, seededShopId,
					"{\"phone\":\"987654321\",\"fullName\":\"" + fullName + "\"," + validPassword + "}")
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.detail").value("Owner full name is required"));
		}
		addOwnerRequest(token, seededShopId, "{\"phone\":\"987654321\"," + validPassword + "}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Owner full name is required"));

		for (String email : List.of("not-an-email", "maria@", "@example.com", "maria@example", "maria @example.com")) {
			addOwnerRequest(token, seededShopId,
					"{\"phone\":\"987654321\",\"fullName\":\"Maria\",\"email\":\"" + email + "\"," + validPassword + "}")
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.detail").value("Invalid email address"));
		}

		addOwnerRequest(token, seededShopId,
				"{\"phone\":\"987654321\",\"fullName\":\"Maria\",\"password\":\"1234567\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Password must be at least 8 characters"));
		addOwnerRequest(token, seededShopId, "{\"phone\":\"987654321\",\"fullName\":\"Maria\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Password must be at least 8 characters"));

		assertEquals(usersBefore, countUsers());
		assertEquals(shopsBefore, countShops());
		assertEquals(membershipsBefore, countMemberships());
	}

	@Test
	void addOwnerUnknownShopReturns404() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int membershipsBefore = countMemberships();

		addOwnerRequest(token, 999999L,
				"{\"phone\":\"987654321\",\"fullName\":\"Maria\",\"password\":\"" + NEW_OWNER_PASSWORD + "\"}")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Shop not found"));

		assertEquals(usersBefore, countUsers());
		assertEquals(membershipsBefore, countMemberships());
	}

	@Test
	void addOwnerRequiresSuperadmin() throws Exception {
		String ownerToken = login(OWNER_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int membershipsBefore = countMemberships();
		String body = "{\"phone\":\"987654321\",\"fullName\":\"Maria\",\"password\":\"" + NEW_OWNER_PASSWORD + "\"}";

		addOwnerRequest(ownerToken, seededShopId, body)
				.andExpect(status().isForbidden());
		mockMvc.perform(post(ADMIN_SHOPS_URL + "/" + seededShopId + "/owners")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isUnauthorized());

		assertEquals(usersBefore, countUsers());
		assertEquals(membershipsBefore, countMemberships());
	}

	@Test
	void superadminResetsOwnerPassword() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		jdbcTemplate.update("UPDATE app_user SET updated_at = TIMESTAMPTZ '2000-01-01 00:00:00+00' WHERE id = ?",
				seededOwnerId);
		String hashBefore = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, seededOwnerId);

		resetPasswordRequest(token, seededShopId, seededOwnerId, "{\"password\":\"" + RESET_PASSWORD + "\"}")
				.andExpect(status().isNoContent());

		String hashAfter = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, seededOwnerId);
		assertNotEquals(hashBefore, hashAfter);
		assertNotEquals(RESET_PASSWORD, hashAfter);
		assertTrue(passwordEncoder.matches(RESET_PASSWORD, hashAfter));
		Boolean updated = jdbcTemplate.queryForObject(
				"SELECT updated_at > TIMESTAMPTZ '2000-01-01 00:00:00+00' FROM app_user WHERE id = ?",
				Boolean.class, seededOwnerId);
		assertTrue(Boolean.TRUE.equals(updated));

		mockMvc.perform(post("/api/v1/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"phone\":\"" + OWNER_PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
				.andExpect(status().isUnauthorized());
		String newToken = login(OWNER_PHONE, RESET_PASSWORD);
		mockMvc.perform(get("/api/v1/me/shops").header("Authorization", "Bearer " + newToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].shopId").value((int) seededShopId))
				.andExpect(jsonPath("$[0].role").value("OWNER"));
	}

	@Test
	void resetOwnerPasswordRejectsShortPassword() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		String hashBefore = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, seededOwnerId);

		resetPasswordRequest(token, seededShopId, seededOwnerId, "{\"password\":\"1234567\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Password must be at least 8 characters"));
		resetPasswordRequest(token, seededShopId, seededOwnerId, "{}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Password must be at least 8 characters"));

		String hashAfter = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, seededOwnerId);
		assertEquals(hashBefore, hashAfter);
	}

	@Test
	void resetOwnerPasswordReturns404ForUnknownOrNonOwner() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		String validBody = "{\"password\":\"" + RESET_PASSWORD + "\"}";

		resetPasswordRequest(token, seededShopId, 999999L, validBody)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Owner not found"));
		resetPasswordRequest(token, 999999L, seededOwnerId, validBody)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Owner not found"));
		resetPasswordRequest(token, seededShopId, seededSellerId, validBody)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Owner not found"));
		resetPasswordRequest(token, seededShopId, otherOwnerId, validBody)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Owner not found"));

		assertTrue(passwordEncoder.matches(PASSWORD, jdbcTemplate.queryForObject(
				"SELECT password_hash FROM app_user WHERE id = ?", String.class, seededOwnerId)));
		assertTrue(passwordEncoder.matches(PASSWORD, jdbcTemplate.queryForObject(
				"SELECT password_hash FROM app_user WHERE id = ?", String.class, seededSellerId)));
		assertTrue(passwordEncoder.matches(PASSWORD, jdbcTemplate.queryForObject(
				"SELECT password_hash FROM app_user WHERE id = ?", String.class, otherOwnerId)));
	}

	@Test
	void resetOwnerPasswordRequiresSuperadmin() throws Exception {
		String ownerToken = login(OWNER_PHONE, PASSWORD);
		String body = "{\"password\":\"" + RESET_PASSWORD + "\"}";

		resetPasswordRequest(ownerToken, seededShopId, seededOwnerId, body)
				.andExpect(status().isForbidden());
		mockMvc.perform(post(ADMIN_SHOPS_URL + "/" + seededShopId + "/owners/" + seededOwnerId
						+ "/reset-password")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isUnauthorized());

		assertTrue(passwordEncoder.matches(PASSWORD, jdbcTemplate.queryForObject(
				"SELECT password_hash FROM app_user WHERE id = ?", String.class, seededOwnerId)));
	}

	private ResultActions putShopRequest(String token, long shopId, String body) throws Exception {
		return mockMvc.perform(put(ADMIN_SHOPS_URL + "/" + shopId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body));
	}

	private ResultActions addOwnerRequest(String token, long shopId, String body) throws Exception {
		return mockMvc.perform(post(ADMIN_SHOPS_URL + "/" + shopId + "/owners")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body));
	}

	private ResultActions resetPasswordRequest(String token, long shopId, long userId, String body)
			throws Exception {
		return mockMvc.perform(post(ADMIN_SHOPS_URL + "/" + shopId + "/owners/" + userId + "/reset-password")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content(body));
	}

	private long insertUser(String phone, String passwordHash, boolean superadmin, String fullName, String email,
			boolean active) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO app_user (phone, email, full_name, password_hash, is_superadmin, active) VALUES (?, ?, ?, ?, ?, ?) RETURNING id",
				Long.class, phone, email, fullName, passwordHash, superadmin, active);
	}

	private long insertShop(String name, boolean usesCashDrawer, String address, String phone) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO shop (name, address, phone, active, uses_cash_drawer) VALUES (?, ?, ?, ?, ?) RETURNING id",
				Long.class, name, address, phone, true, usesCashDrawer);
	}

	private int countUsers() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_user", Integer.class);
	}

	private int countShops() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shop", Integer.class);
	}

	private int countMemberships() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shop_membership", Integer.class);
	}

	private int countOwnerMemberships(long shopId) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM shop_membership WHERE shop_id = ? AND role = 'OWNER'", Integer.class, shopId);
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
