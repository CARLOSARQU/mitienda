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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AdminShopIntegrationTest {

	private static final String SUPERADMIN_PHONE = "+51987654370";

	private static final String OWNER_PHONE = "+51987654371";

	private static final String PASSWORD = "secret";

	private static final String NEW_OWNER_PASSWORD = "secret123";

	private static final String TEST_SECRET = "bWl0aWVuZGEtdGVzdC1zZWNyZXQtMzItYnl0ZXMhISEh";

	private static final String ADMIN_SHOPS_URL = "/api/v1/admin/shops";

	private static final String ADMIN_CATALOG_URL = "/api/v1/admin/catalog-products";

	private static final String SEED_SHOP_NAME = "Tienda Base";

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

	private long seededShopId;

	@BeforeEach
	void seedData() {
		jdbcTemplate.update("DELETE FROM shop_membership");
		jdbcTemplate.update("DELETE FROM shop");
		jdbcTemplate.update("DELETE FROM app_user");

		String passwordHash = passwordEncoder.encode(PASSWORD);
		insertUser(SUPERADMIN_PHONE, passwordHash, true, "Super Admin", null, true);
		seededOwnerId = insertUser(OWNER_PHONE, passwordHash, false, "Seed Owner", SEED_OWNER_EMAIL, true);
		seededShopId = insertShop(SEED_SHOP_NAME, true);
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				seededShopId, seededOwnerId, "OWNER");
	}

	@Test
	void superadminCreatesShopWithOwnerAndOwnerCanUseOwnerEndpoints() throws Exception {
		String superadminToken = login(SUPERADMIN_PHONE, PASSWORD);

		String responseBody = createShopRequest(superadminToken,
				"{\"name\":\"Bodega Nueva\",\"usesCashDrawer\":true,\"owner\":{\"phone\":\"987654321\","
						+ "\"fullName\":\"Maria Perez\",\"email\":\"maria@example.com\",\"password\":\""
						+ NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.name").value("Bodega Nueva"))
				.andExpect(jsonPath("$.address").value(nullValue()))
				.andExpect(jsonPath("$.phone").value(nullValue()))
				.andExpect(jsonPath("$.usesCashDrawer").value(true))
				.andExpect(jsonPath("$.active").value(true))
				.andExpect(jsonPath("$.owners.length()").value(1))
				.andExpect(jsonPath("$.owners[0].id").isNumber())
				.andExpect(jsonPath("$.owners[0].phone").value("+51987654321"))
				.andExpect(jsonPath("$.owners[0].fullName").value("Maria Perez"))
				.andExpect(jsonPath("$.owners[0].email").value("maria@example.com"))
				.andReturn()
				.getResponse()
				.getContentAsString();

		Number shopIdNumber = JsonPath.read(responseBody, "$.id");
		long shopId = shopIdNumber.longValue();
		Number ownerIdNumber = JsonPath.read(responseBody, "$.owners[0].id");
		long ownerId = ownerIdNumber.longValue();

		String passwordHash = jdbcTemplate.queryForObject("SELECT password_hash FROM app_user WHERE id = ?",
				String.class, ownerId);
		assertNotEquals(NEW_OWNER_PASSWORD, passwordHash);
		assertTrue(passwordEncoder.matches(NEW_OWNER_PASSWORD, passwordHash));
		assertFalse(responseBody.contains(NEW_OWNER_PASSWORD));
		assertFalse(responseBody.contains(passwordHash));

		Boolean ownerFlags = jdbcTemplate.queryForObject(
				"SELECT is_superadmin = false AND active = true FROM app_user WHERE id = ?", Boolean.class, ownerId);
		assertTrue(Boolean.TRUE.equals(ownerFlags));

		Boolean shopFlags = jdbcTemplate.queryForObject(
				"SELECT active = true AND uses_cash_drawer = true AND address IS NULL AND phone IS NULL FROM shop WHERE id = ?",
				Boolean.class, shopId);
		assertTrue(Boolean.TRUE.equals(shopFlags));

		String membershipRole = jdbcTemplate.queryForObject(
				"SELECT role FROM shop_membership WHERE shop_id = ? AND user_id = ?", String.class, shopId, ownerId);
		assertEquals("OWNER", membershipRole);

		String ownerToken = login("987654321", NEW_OWNER_PASSWORD);
		mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + ownerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value((int) ownerId))
				.andExpect(jsonPath("$.phone").value("+51987654321"))
				.andExpect(jsonPath("$.superadmin").value(false));

		mockMvc.perform(get("/api/v1/me/shops").header("Authorization", "Bearer " + ownerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].shopId").value((int) shopId))
				.andExpect(jsonPath("$[0].shopName").value("Bodega Nueva"))
				.andExpect(jsonPath("$[0].role").value("OWNER"));

		mockMvc.perform(get(ADMIN_SHOPS_URL).header("Authorization", "Bearer " + ownerToken))
				.andExpect(status().isForbidden());
		mockMvc.perform(get(ADMIN_CATALOG_URL).header("Authorization", "Bearer " + ownerToken))
				.andExpect(status().isForbidden());
	}

	@Test
	void phoneVariantsAreNormalizedToE164() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);

		createShopRequest(token, "{\"name\":\"Bodega Uno\",\"owner\":{\"phone\":\"987 654 321\","
				+ "\"fullName\":\"Uno\",\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.owners[0].phone").value("+51987654321"));
		createShopRequest(token, "{\"name\":\"Bodega Dos\",\"owner\":{\"phone\":\"+51 987-654-322\","
				+ "\"fullName\":\"Dos\",\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.owners[0].phone").value("+51987654322"));
		createShopRequest(token, "{\"name\":\"Bodega Tres\",\"owner\":{\"phone\":\"51987654323\","
				+ "\"fullName\":\"Tres\",\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.owners[0].phone").value("+51987654323"));

		List<String> storedPhones = jdbcTemplate.queryForList(
				"SELECT phone FROM app_user WHERE phone IN ('+51987654321', '+51987654322', '+51987654323') ORDER BY phone",
				String.class);
		assertEquals(List.of("+51987654321", "+51987654322", "+51987654323"), storedPhones);
	}

	@Test
	void invalidPhoneReturns400() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int shopsBefore = countShops();

		createShopRequest(token, "{\"name\":\"Bodega\",\"owner\":{\"phone\":\"abc\",\"fullName\":\"Maria\","
				+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Invalid Peruvian mobile phone number"));
		createShopRequest(token, "{\"name\":\"Bodega\",\"owner\":{\"phone\":\"123456789\",\"fullName\":\"Maria\","
				+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Invalid Peruvian mobile phone number"));
		createShopRequest(token, "{\"name\":\"Bodega\",\"owner\":{\"fullName\":\"Maria\",\"password\":\""
				+ NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Phone number is required"));

		assertEquals(usersBefore, countUsers());
		assertEquals(shopsBefore, countShops());
	}

	@Test
	void duplicatePhoneReturns400WithoutCreatingAnything() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		createShopRequest(token, "{\"name\":\"Primera\",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"Maria\","
				+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isCreated());
		int usersBefore = countUsers();
		int shopsBefore = countShops();
		int membershipsBefore = countMemberships();

		createShopRequest(token, "{\"name\":\"Segunda\",\"owner\":{\"phone\":\"+51 987 654 321\","
				+ "\"fullName\":\"Otra Maria\",\"email\":\"otra@example.com\",\"password\":\""
				+ NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("A user with this phone already exists"));

		assertEquals(usersBefore, countUsers());
		assertEquals(shopsBefore, countShops());
		assertEquals(membershipsBefore, countMemberships());
	}

	@Test
	void duplicateEmailReturns400WithoutCreatingAnything() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		createShopRequest(token, "{\"name\":\"Primera\",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"Maria\","
				+ "\"email\":\"maria@example.com\",\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isCreated());
		int usersBefore = countUsers();
		int shopsBefore = countShops();
		int membershipsBefore = countMemberships();

		createShopRequest(token, "{\"name\":\"Segunda\",\"owner\":{\"phone\":\"987654322\","
				+ "\"fullName\":\"Otra Maria\",\"email\":\"  maria@example.com  \",\"password\":\""
				+ NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("A user with this email already exists"));

		assertEquals(usersBefore, countUsers());
		assertEquals(shopsBefore, countShops());
		assertEquals(membershipsBefore, countMemberships());
	}

	@Test
	void blankEmailIsStoredAsNullAndEmailIsTrimmed() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);

		createShopRequest(token, "{\"name\":\"Bodega Blanca\",\"owner\":{\"phone\":\"987654321\","
				+ "\"fullName\":\"Maria\",\"email\":\"   \",\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.owners[0].email").value(nullValue()));
		String storedEmail = jdbcTemplate.queryForObject("SELECT email FROM app_user WHERE phone = '+51987654321'",
				String.class);
		assertNull(storedEmail);

		createShopRequest(token, "{\"name\":\"Bodega Trim\",\"owner\":{\"phone\":\"987654322\",\"fullName\":\"Luis\","
				+ "\"email\":\"  luis@example.com  \",\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.owners[0].email").value("luis@example.com"));
	}

	@Test
	void invalidEmailReturns400() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int shopsBefore = countShops();
		int membershipsBefore = countMemberships();

		for (String email : List.of("not-an-email", "maria@", "@example.com", "maria@example", "maria @example.com")) {
			createShopRequest(token, "{\"name\":\"Bodega\",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"Maria\","
					+ "\"email\":\"" + email + "\",\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.detail").value("Invalid email address"));
		}

		assertEquals(usersBefore, countUsers());
		assertEquals(shopsBefore, countShops());
		assertEquals(membershipsBefore, countMemberships());
	}

	@Test
	void validationErrorsReturn400AndCreateNothing() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int shopsBefore = countShops();
		int membershipsBefore = countMemberships();

		createShopRequest(token, "{\"name\":\"\",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"Maria\","
				+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Shop name is required"));
		createShopRequest(token, "{\"name\":\"   \",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"Maria\","
				+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Shop name is required"));
		createShopRequest(token, "{\"owner\":{\"phone\":\"987654321\",\"fullName\":\"Maria\",\"password\":\""
				+ NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Shop name is required"));

		createShopRequest(token, "{\"name\":\"Bodega\",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"\","
				+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Owner full name is required"));
		createShopRequest(token, "{\"name\":\"Bodega\",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"   \","
				+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Owner full name is required"));
		createShopRequest(token, "{\"name\":\"Bodega\",\"owner\":{\"phone\":\"987654321\",\"password\":\""
				+ NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Owner full name is required"));

		createShopRequest(token, "{\"name\":\"Bodega\",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"Maria\","
				+ "\"password\":\"1234567\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Password must be at least 8 characters"));
		createShopRequest(token, "{\"name\":\"Bodega\",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"Maria\"}}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Password must be at least 8 characters"));

		createShopRequest(token, "{\"name\":\"Bodega\",\"usesCashDrawer\":true,\"owner\":null}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Owner is required"));
		createShopRequest(token, "{\"name\":\"Bodega\",\"usesCashDrawer\":true}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Owner is required"));

		assertEquals(usersBefore, countUsers());
		assertEquals(shopsBefore, countShops());
		assertEquals(membershipsBefore, countMemberships());
	}

	@Test
	void usesCashDrawerDefaultsFalseAndHonorsExplicitValue() throws Exception {
		String token = login(SUPERADMIN_PHONE, PASSWORD);

		createShopRequest(token, "{\"name\":\"Bodega Sin Caja\",\"owner\":{\"phone\":\"987654321\","
				+ "\"fullName\":\"Maria\",\"password\":\"12345678\"}}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.usesCashDrawer").value(false))
				.andExpect(jsonPath("$.owners[0].email").value(nullValue()));
		Boolean storedDefault = jdbcTemplate.queryForObject(
				"SELECT uses_cash_drawer FROM shop WHERE name = 'Bodega Sin Caja'", Boolean.class);
		assertEquals(false, storedDefault);

		createShopRequest(token, "{\"name\":\"Bodega Con Caja\",\"usesCashDrawer\":true,"
				+ "\"owner\":{\"phone\":\"987654322\",\"fullName\":\"Luis\",\"password\":\"12345678\"}}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.usesCashDrawer").value(true));
		Boolean storedTrue = jdbcTemplate.queryForObject(
				"SELECT uses_cash_drawer FROM shop WHERE name = 'Bodega Con Caja'", Boolean.class);
		assertEquals(true, storedTrue);

		createShopRequest(token, "{\"name\":\"Bodega Nula\",\"usesCashDrawer\":null,"
				+ "\"owner\":{\"phone\":\"987654323\",\"fullName\":\"Ana\",\"password\":\"12345678\"}}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.usesCashDrawer").value(false));
	}

	@Test
	void listShopsOrdersByNameAndListsOnlyOwnersOrderedByUserId() throws Exception {
		String passwordHash = passwordEncoder.encode(PASSWORD);
		long ownerOneId = insertUser("+51987654381", passwordHash, false, "Owner One", null, true);
		long ownerTwoId = insertUser("+51987654382", passwordHash, false, "Owner Two", "two@example.com", true);
		long sellerId = insertUser("+51987654383", passwordHash, false, "Seller", "seller@example.com", true);

		long alfaId = insertShop("Alfa", true);
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				alfaId, ownerTwoId, "OWNER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				alfaId, ownerOneId, "OWNER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				alfaId, sellerId, "SELLER");

		long zetaId = insertShop("Zeta", false);
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				zetaId, ownerOneId, "OWNER");

		String token = login(SUPERADMIN_PHONE, PASSWORD);
		mockMvc.perform(get(ADMIN_SHOPS_URL).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].id").value((int) alfaId))
				.andExpect(jsonPath("$[0].name").value("Alfa"))
				.andExpect(jsonPath("$[0].usesCashDrawer").value(true))
				.andExpect(jsonPath("$[0].active").value(true))
				.andExpect(jsonPath("$[0].owners.length()").value(2))
				.andExpect(jsonPath("$[0].owners[0].id").value((int) ownerOneId))
				.andExpect(jsonPath("$[0].owners[0].phone").value("+51987654381"))
				.andExpect(jsonPath("$[0].owners[0].fullName").value("Owner One"))
				.andExpect(jsonPath("$[0].owners[0].email").value(nullValue()))
				.andExpect(jsonPath("$[0].owners[1].id").value((int) ownerTwoId))
				.andExpect(jsonPath("$[0].owners[1].email").value("two@example.com"))
				.andExpect(jsonPath("$[1].id").value((int) seededShopId))
				.andExpect(jsonPath("$[1].name").value(SEED_SHOP_NAME))
				.andExpect(jsonPath("$[1].owners.length()").value(1))
				.andExpect(jsonPath("$[1].owners[0].id").value((int) seededOwnerId))
				.andExpect(jsonPath("$[1].owners[0].email").value(SEED_OWNER_EMAIL))
				.andExpect(jsonPath("$[2].id").value((int) zetaId))
				.andExpect(jsonPath("$[2].name").value("Zeta"))
				.andExpect(jsonPath("$[2].usesCashDrawer").value(false))
				.andExpect(jsonPath("$[2].owners.length()").value(1))
				.andExpect(jsonPath("$[2].owners[0].id").value((int) ownerOneId));
	}

	@Test
	void nonSuperadminOwnerGets403OnAdminShops() throws Exception {
		String ownerToken = login(OWNER_PHONE, PASSWORD);
		int usersBefore = countUsers();
		int shopsBefore = countShops();

		mockMvc.perform(get(ADMIN_SHOPS_URL).header("Authorization", "Bearer " + ownerToken))
				.andExpect(status().isForbidden());
		createShopRequest(ownerToken, "{\"name\":\"Bodega\",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"Maria\","
				+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}")
				.andExpect(status().isForbidden());

		assertEquals(usersBefore, countUsers());
		assertEquals(shopsBefore, countShops());
	}

	@Test
	void unauthenticatedGets401OnAdminShops() throws Exception {
		mockMvc.perform(get(ADMIN_SHOPS_URL))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post(ADMIN_SHOPS_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Bodega\",\"owner\":{\"phone\":\"987654321\",\"fullName\":\"Maria\","
								+ "\"password\":\"" + NEW_OWNER_PASSWORD + "\"}}"))
				.andExpect(status().isUnauthorized());
	}

	private ResultActions createShopRequest(String token, String body) throws Exception {
		return mockMvc.perform(post(ADMIN_SHOPS_URL)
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

	private long insertShop(String name, boolean usesCashDrawer) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO shop (name, active, uses_cash_drawer) VALUES (?, ?, ?) RETURNING id",
				Long.class, name, true, usesCashDrawer);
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
