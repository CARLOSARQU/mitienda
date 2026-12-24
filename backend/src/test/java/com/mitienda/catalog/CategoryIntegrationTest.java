package com.mitienda.catalog;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CategoryIntegrationTest {

	private static final String SUPERADMIN_PHONE = "+51987654380";

	private static final String OWNER_PHONE = "+51987654381";

	private static final String PASSWORD = "secret";

	private static final String TEST_SECRET = "bWl0aWVuZGEtdGVzdC1zZWNyZXQtMzItYnl0ZXMhISEh";

	private static final String CATEGORIES_URL = "/api/v1/categories";

	private static final String ADMIN_CATEGORIES_URL = "/api/v1/admin/categories";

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
	void seedData() {
		jdbcTemplate.update("DELETE FROM catalog_product");
		jdbcTemplate.update("DELETE FROM stock_movement");
		jdbcTemplate.update("DELETE FROM product");
		jdbcTemplate.update("DELETE FROM category");
		jdbcTemplate.update("DELETE FROM shop_membership");
		jdbcTemplate.update("DELETE FROM shop");
		jdbcTemplate.update("DELETE FROM app_user");

		String passwordHash = new BCryptPasswordEncoder().encode(PASSWORD);
		insertUser(SUPERADMIN_PHONE, passwordHash, true);
		long ownerId = insertUser(OWNER_PHONE, passwordHash, false);
		long shopId = insertShop("Tienda A");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopId, ownerId, "OWNER");
	}

	@Test
	void authenticatedUserListsCategoriesOrderedByName() throws Exception {
		long bebidasId = insertCategory("Bebidas");
		long abarrotesId = insertCategory("Abarrotes");
		long limpiezaId = insertCategory("Limpieza");
		String token = login(OWNER_PHONE);

		mockMvc.perform(get(CATEGORIES_URL).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].id").value((int) abarrotesId))
				.andExpect(jsonPath("$[0].name").value("Abarrotes"))
				.andExpect(jsonPath("$[1].id").value((int) bebidasId))
				.andExpect(jsonPath("$[1].name").value("Bebidas"))
				.andExpect(jsonPath("$[2].id").value((int) limpiezaId))
				.andExpect(jsonPath("$[2].name").value("Limpieza"));
	}

	@Test
	void unauthenticatedGets401OnCategoryEndpoints() throws Exception {
		mockMvc.perform(get(CATEGORIES_URL))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post(ADMIN_CATEGORIES_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Bebidas\"}"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(put(ADMIN_CATEGORIES_URL + "/1")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Bebidas\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void superadminCreatesCategory() throws Exception {
		String token = login(SUPERADMIN_PHONE);

		String body = mockMvc.perform(post(ADMIN_CATEGORIES_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\" Bebidas \"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.name").value("Bebidas"))
				.andReturn()
				.getResponse()
				.getContentAsString();
		Number id = JsonPath.read(body, "$.id");

		Boolean timestampsSet = jdbcTemplate.queryForObject(
				"SELECT created_at IS NOT NULL AND updated_at IS NOT NULL FROM category WHERE id = ?",
				Boolean.class, id.longValue());
		assertTrue(Boolean.TRUE.equals(timestampsSet));
	}

	@Test
	void superadminRenamesCategory() throws Exception {
		long categoryId = insertCategory("Bebidas");
		jdbcTemplate.update(
				"UPDATE category SET created_at = now() - interval '1 day', updated_at = now() - interval '1 day' WHERE id = ?",
				categoryId);
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(put(ADMIN_CATEGORIES_URL + "/" + categoryId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"  Refrescos  \"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value((int) categoryId))
				.andExpect(jsonPath("$.name").value("Refrescos"));

		String storedName = jdbcTemplate.queryForObject(
				"SELECT name FROM category WHERE id = ?", String.class, categoryId);
		assertEquals("Refrescos", storedName);
		Boolean updatedAfterCreated = jdbcTemplate.queryForObject(
				"SELECT updated_at > created_at FROM category WHERE id = ?", Boolean.class, categoryId);
		assertTrue(Boolean.TRUE.equals(updatedAfterCreated));
	}

	@Test
	void ownerGets403OnAdminCategoryEndpoints() throws Exception {
		long categoryId = insertCategory("Bebidas");
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(ADMIN_CATEGORIES_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Lacteos\"}"))
				.andExpect(status().isForbidden());

		mockMvc.perform(put(ADMIN_CATEGORIES_URL + "/" + categoryId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Lacteos\"}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void blankCategoryNameReturns400() throws Exception {
		long categoryId = insertCategory("Bebidas");
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(post(ADMIN_CATEGORIES_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Category name is required"));

		mockMvc.perform(post(ADMIN_CATEGORIES_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"   \"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Category name is required"));

		mockMvc.perform(post(ADMIN_CATEGORIES_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Category name is required"));

		mockMvc.perform(put(ADMIN_CATEGORIES_URL + "/" + categoryId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"   \"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Category name is required"));
	}

	@Test
	void duplicateCategoryNameCaseInsensitiveReturns400() throws Exception {
		insertCategory("Bebidas");
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(post(ADMIN_CATEGORIES_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"bebidas\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("A category with this name already exists"));

		mockMvc.perform(post(ADMIN_CATEGORIES_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\" BEBIDAS \"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("A category with this name already exists"));

		Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM category", Integer.class);
		assertEquals(1, count);
	}

	@Test
	void updateToExistingNameReturns400() throws Exception {
		insertCategory("Bebidas");
		long lacteosId = insertCategory("Lacteos");
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(put(ADMIN_CATEGORIES_URL + "/" + lacteosId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"bebidas\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("A category with this name already exists"));

		String storedName = jdbcTemplate.queryForObject(
				"SELECT name FROM category WHERE id = ?", String.class, lacteosId);
		assertEquals("Lacteos", storedName);
	}

	@Test
	void updateKeepingOwnNameSucceeds() throws Exception {
		long categoryId = insertCategory("Bebidas");
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(put(ADMIN_CATEGORIES_URL + "/" + categoryId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\" Bebidas \"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value((int) categoryId))
				.andExpect(jsonPath("$.name").value("Bebidas"));
	}

	@Test
	void updateNonexistentCategoryReturns404WithProblemDetail() throws Exception {
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(put(ADMIN_CATEGORIES_URL + "/999999")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Bebidas\"}"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.title").value("Not Found"))
				.andExpect(jsonPath("$.detail").value("Category not found"));
	}

	private long insertUser(String phone, String passwordHash, boolean superadmin) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO app_user (phone, full_name, password_hash, is_superadmin, active) VALUES (?, ?, ?, ?, ?) RETURNING id",
				Long.class, phone, "Test User", passwordHash, superadmin, true);
	}

	private long insertShop(String name) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO shop (name, active) VALUES (?, ?) RETURNING id", Long.class, name, true);
	}

	private long insertCategory(String name) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO category (name) VALUES (?) RETURNING id", Long.class, name);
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
