package com.mitienda.catalog;

import java.util.ArrayList;
import java.util.List;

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
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.hamcrest.Matchers.nullValue;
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
class AdminCatalogIntegrationTest {

	private static final String SUPERADMIN_PHONE = "+51987654360";

	private static final String OWNER_PHONE = "+51987654361";

	private static final String PASSWORD = "secret";

	private static final String TEST_SECRET = "bWl0aWVuZGEtdGVzdC1zZWNyZXQtMzItYnl0ZXMhISEh";

	private static final String INVALID_BARCODE_MESSAGE = "Invalid barcode: must be 8 to 14 digits";

	private static final String DUPLICATE_BARCODE_MESSAGE = "A catalog product with this barcode already exists";

	private static final String CATEGORY_NOT_FOUND_MESSAGE = "Category not found";

	private static final String ADMIN_CATALOG_URL = "/api/v1/admin/catalog-products";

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
	void superadminCreatesCatalogProduct() throws Exception {
		long categoryId = insertCategory("Lacteos");
		String token = login(SUPERADMIN_PHONE);

		String body = mockMvc.perform(post(ADMIN_CATALOG_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"Leche Gloria 400g\",\"categoryId\":"
								+ categoryId + "}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.barcode").value("7751234567890"))
				.andExpect(jsonPath("$.name").value("Leche Gloria 400g"))
				.andExpect(jsonPath("$.category.id").value((int) categoryId))
				.andExpect(jsonPath("$.category.name").value("Lacteos"))
				.andReturn()
				.getResponse()
				.getContentAsString();
		Number id = JsonPath.read(body, "$.id");

		Boolean timestampsSet = jdbcTemplate.queryForObject(
				"SELECT created_at IS NOT NULL AND updated_at IS NOT NULL FROM catalog_product WHERE id = ?",
				Boolean.class, id.longValue());
		assertTrue(Boolean.TRUE.equals(timestampsSet));

		Long storedCategoryId = jdbcTemplate.queryForObject(
				"SELECT category_id FROM catalog_product WHERE id = ?", Long.class, id.longValue());
		assertEquals(categoryId, storedCategoryId.longValue());
	}

	@Test
	void createTrimsFieldsAndHandlesOptionalCategory() throws Exception {
		String token = login(SUPERADMIN_PHONE);
		long categoryId = insertCategory("Granos");

		mockMvc.perform(post(ADMIN_CATALOG_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"00123456\",\"name\":\"  Arroz  \"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.barcode").value("00123456"))
				.andExpect(jsonPath("$.name").value("Arroz"))
				.andExpect(jsonPath("$.category").value(nullValue()));

		mockMvc.perform(post(ADMIN_CATALOG_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567891\",\"name\":\" Frijol \",\"categoryId\":"
								+ categoryId + "}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.barcode").value("7751234567891"))
				.andExpect(jsonPath("$.name").value("Frijol"))
				.andExpect(jsonPath("$.category.id").value((int) categoryId))
				.andExpect(jsonPath("$.category.name").value("Granos"));

		mockMvc.perform(post(ADMIN_CATALOG_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567892\",\"name\":\"Sal\",\"categoryId\":null}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.category").value(nullValue()));
	}

	@Test
	void invalidCategoryIdOnCreateAndUpdateReturns400() throws Exception {
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(post(ADMIN_CATALOG_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"Leche Gloria 400g\",\"categoryId\":999999}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(CATEGORY_NOT_FOUND_MESSAGE));

		Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM catalog_product", Integer.class);
		assertEquals(0, count);

		long categoryId = insertCategory("Lacteos");
		long catalogId = insertCatalogProduct("7751234567890", "Leche Gloria 400g", categoryId);

		mockMvc.perform(put(ADMIN_CATALOG_URL + "/" + catalogId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"Leche Gloria 400g\",\"categoryId\":999999}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(CATEGORY_NOT_FOUND_MESSAGE));

		Long storedCategoryId = jdbcTemplate.queryForObject(
				"SELECT category_id FROM catalog_product WHERE id = ?", Long.class, catalogId);
		assertEquals(categoryId, storedCategoryId.longValue());
	}

	@Test
	void duplicateBarcodeOnCreateReturns400() throws Exception {
		String token = login(SUPERADMIN_PHONE);
		createCatalogProduct(token, "7751234567890", "Leche Gloria 400g", null);

		mockMvc.perform(post(ADMIN_CATALOG_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"Another Product\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(DUPLICATE_BARCODE_MESSAGE));

		Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM catalog_product", Integer.class);
		assertEquals(1, count);
	}

	@Test
	void invalidBarcodeOnCreateAndUpdateReturns400() throws Exception {
		String token = login(SUPERADMIN_PHONE);

		for (String barcode : List.of("123", "abcdefgh", "1234567", "123456789012345")) {
			mockMvc.perform(post(ADMIN_CATALOG_URL)
							.header("Authorization", "Bearer " + token)
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"barcode\":\"" + barcode + "\",\"name\":\"Product\"}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.detail").value(INVALID_BARCODE_MESSAGE));
		}

		long catalogId = insertCatalogProduct("7751234567890", "Leche Gloria 400g");

		mockMvc.perform(put(ADMIN_CATALOG_URL + "/" + catalogId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"123\",\"name\":\"Leche Gloria 400g\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(INVALID_BARCODE_MESSAGE));

		String storedBarcode = jdbcTemplate.queryForObject(
				"SELECT barcode FROM catalog_product WHERE id = ?", String.class, catalogId);
		assertEquals("7751234567890", storedBarcode);
	}

	@Test
	void blankNameReturns400() throws Exception {
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(post(ADMIN_CATALOG_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"\"}"))
				.andExpect(status().isBadRequest());

		mockMvc.perform(post(ADMIN_CATALOG_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567891\",\"name\":\"   \"}"))
				.andExpect(status().isBadRequest());

		mockMvc.perform(post(ADMIN_CATALOG_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567892\"}"))
				.andExpect(status().isBadRequest());

		long catalogId = insertCatalogProduct("7751234567893", "Leche Gloria 400g");

		mockMvc.perform(put(ADMIN_CATALOG_URL + "/" + catalogId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567893\",\"name\":\"   \"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void listCatalogProductsOrderedByName() throws Exception {
		long catZ = insertCategory("Cat Z");
		insertCatalogProduct("7750000000001", "Zeta", catZ);
		insertCatalogProduct("7750000000002", "Alfa");
		insertCatalogProduct("7750000000003", "Mango");
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(get(ADMIN_CATALOG_URL).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].name").value("Alfa"))
				.andExpect(jsonPath("$[0].barcode").value("7750000000002"))
				.andExpect(jsonPath("$[0].category").value(nullValue()))
				.andExpect(jsonPath("$[1].name").value("Mango"))
				.andExpect(jsonPath("$[2].name").value("Zeta"))
				.andExpect(jsonPath("$[2].category.id").value((int) catZ))
				.andExpect(jsonPath("$[2].category.name").value("Cat Z"));
	}

	@Test
	void listCatalogProductsLimitsTo100() throws Exception {
		List<Object[]> rows = new ArrayList<>();
		for (int index = 1; index <= 105; index++) {
			rows.add(new Object[] { String.format("8800000%04d", index), String.format("Product %03d", index) });
		}
		jdbcTemplate.batchUpdate("INSERT INTO catalog_product (barcode, name) VALUES (?, ?)", rows);
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(get(ADMIN_CATALOG_URL).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(100))
				.andExpect(jsonPath("$[0].name").value("Product 001"))
				.andExpect(jsonPath("$[99].name").value("Product 100"));
	}

	@Test
	void listSearchMatchesBarcodePrefixAndNameCaseInsensitively() throws Exception {
		long lacteosId = insertCategory("Lacteos");
		long granosId = insertCategory("Granos");
		insertCatalogProduct("7750000000001", "Leche Gloria", lacteosId);
		insertCatalogProduct("7750000000002", "Arroz Extra", granosId);
		insertCatalogProduct("2010000000001", "Leche Deslactosada", lacteosId);
		insertCatalogProduct("7750000000003", "Pan Frances");
		insertCatalogProduct("2010000000002", "Bolsa 775");
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(get(ADMIN_CATALOG_URL).param("query", "775")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(4))
				.andExpect(jsonPath("$[0].name").value("Arroz Extra"))
				.andExpect(jsonPath("$[1].name").value("Bolsa 775"))
				.andExpect(jsonPath("$[2].name").value("Leche Gloria"))
				.andExpect(jsonPath("$[3].name").value("Pan Frances"));

		mockMvc.perform(get(ADMIN_CATALOG_URL).param("query", "leche")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].name").value("Leche Deslactosada"))
				.andExpect(jsonPath("$[1].name").value("Leche Gloria"));

		mockMvc.perform(get(ADMIN_CATALOG_URL).param("query", "LECHE")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].name").value("Leche Deslactosada"))
				.andExpect(jsonPath("$[1].name").value("Leche Gloria"));

		mockMvc.perform(get(ADMIN_CATALOG_URL).param("query", "2010000000001")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].name").value("Leche Deslactosada"));

		mockMvc.perform(get(ADMIN_CATALOG_URL).param("query", "999")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		mockMvc.perform(get(ADMIN_CATALOG_URL).param("query", "   ")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(5))
				.andExpect(jsonPath("$[0].name").value("Arroz Extra"))
				.andExpect(jsonPath("$[4].name").value("Pan Frances"));
	}

	@Test
	void superadminUpdatesCatalogProduct() throws Exception {
		String token = login(SUPERADMIN_PHONE);
		long oldCategoryId = insertCategory("Old Category");
		long newCategoryId = insertCategory("New Category");
		long catalogId = createCatalogProduct(token, "7751234567890", "Old Name", oldCategoryId);
		jdbcTemplate.update(
				"UPDATE catalog_product SET created_at = now() - interval '1 day', updated_at = now() - interval '1 day' WHERE id = ?",
				catalogId);

		mockMvc.perform(put(ADMIN_CATALOG_URL + "/" + catalogId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567891\",\"name\":\" New Name \",\"categoryId\":"
								+ newCategoryId + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value((int) catalogId))
				.andExpect(jsonPath("$.barcode").value("7751234567891"))
				.andExpect(jsonPath("$.name").value("New Name"))
				.andExpect(jsonPath("$.category.id").value((int) newCategoryId))
				.andExpect(jsonPath("$.category.name").value("New Category"));

		Boolean updatedAfterCreated = jdbcTemplate.queryForObject(
				"SELECT updated_at > created_at FROM catalog_product WHERE id = ?", Boolean.class, catalogId);
		assertTrue(Boolean.TRUE.equals(updatedAfterCreated));

		mockMvc.perform(put(ADMIN_CATALOG_URL + "/" + catalogId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567891\",\"name\":\"Same Barcode\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.barcode").value("7751234567891"))
				.andExpect(jsonPath("$.name").value("Same Barcode"))
				.andExpect(jsonPath("$.category").value(nullValue()));
	}

	@Test
	void updateNonexistentCatalogProductReturns404() throws Exception {
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(put(ADMIN_CATALOG_URL + "/999999")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"Leche Gloria 400g\"}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void updateDuplicateBarcodeReturns400() throws Exception {
		long firstId = insertCatalogProduct("7751234567890", "First");
		long secondId = insertCatalogProduct("7751234567891", "Second");
		String token = login(SUPERADMIN_PHONE);

		mockMvc.perform(put(ADMIN_CATALOG_URL + "/" + secondId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"Second\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(DUPLICATE_BARCODE_MESSAGE));

		String storedBarcode = jdbcTemplate.queryForObject(
				"SELECT barcode FROM catalog_product WHERE id = ?", String.class, secondId);
		assertEquals("7751234567891", storedBarcode);

		mockMvc.perform(put(ADMIN_CATALOG_URL + "/" + firstId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"First Renamed\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.barcode").value("7751234567890"))
				.andExpect(jsonPath("$.name").value("First Renamed"));
	}

	@Test
	void nonSuperadminOwnerGets403OnAdminCatalog() throws Exception {
		long catalogId = insertCatalogProduct("7751234567890", "Leche Gloria 400g");
		String token = login(OWNER_PHONE);

		mockMvc.perform(get(ADMIN_CATALOG_URL).header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());

		mockMvc.perform(post(ADMIN_CATALOG_URL)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567891\",\"name\":\"Frijol\"}"))
				.andExpect(status().isForbidden());

		mockMvc.perform(put(ADMIN_CATALOG_URL + "/" + catalogId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"Frijol\"}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void unauthenticatedGets401OnAdminCatalog() throws Exception {
		mockMvc.perform(get(ADMIN_CATALOG_URL))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post(ADMIN_CATALOG_URL)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"Leche Gloria 400g\"}"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(put(ADMIN_CATALOG_URL + "/1")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"barcode\":\"7751234567890\",\"name\":\"Leche Gloria 400g\"}"))
				.andExpect(status().isUnauthorized());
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

	private long insertCatalogProduct(String barcode, String name) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO catalog_product (barcode, name) VALUES (?, ?) RETURNING id",
				Long.class, barcode, name);
	}

	private long insertCatalogProduct(String barcode, String name, Long categoryId) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO catalog_product (barcode, name, category_id) VALUES (?, ?, ?) RETURNING id",
				Long.class, barcode, name, categoryId);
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

	private ResultActions createCatalogProductRequest(String token, String barcode, String name, Long categoryId)
			throws Exception {
		String categoryField = categoryId == null ? "" : ",\"categoryId\":" + categoryId;
		return mockMvc.perform(post(ADMIN_CATALOG_URL)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"barcode\":\"" + barcode + "\",\"name\":\"" + name + "\"" + categoryField + "}"));
	}

	private long createCatalogProduct(String token, String barcode, String name, Long categoryId) throws Exception {
		String body = createCatalogProductRequest(token, barcode, name, categoryId)
				.andExpect(status().isCreated())
				.andReturn()
				.getResponse()
				.getContentAsString();
		Number id = JsonPath.read(body, "$.id");
		return id.longValue();
	}

}
