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
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CatalogIntegrationTest {

	private static final String OWNER_PHONE = "+51987654340";

	private static final String SELLER_PHONE = "+51987654341";

	private static final String STRANGER_PHONE = "+51987654342";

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
		jdbcTemplate.update("DELETE FROM stock_movement");
		jdbcTemplate.update("DELETE FROM product");
		jdbcTemplate.update("DELETE FROM category");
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
	void ownerCreatesAndListsProduct() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"salePrice\":12.50}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Arroz"))
				.andExpect(jsonPath("$.category").value(nullValue()))
				.andExpect(jsonPath("$.unit").value("UNIT"))
				.andExpect(jsonPath("$.salePrice").value(12.5))
				.andExpect(jsonPath("$.active").value(true));

		mockMvc.perform(get(productsUrl()).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].name").value("Arroz"))
				.andExpect(jsonPath("$[0].category").value(nullValue()))
				.andExpect(jsonPath("$[0].unit").value("UNIT"))
				.andExpect(jsonPath("$[0].salePrice").value(12.5))
				.andExpect(jsonPath("$[0].active").value(true));
	}

	@Test
	void ownerCreatesProductWithCategoryAndUnit() throws Exception {
		long categoryId = insertCategory("Granos");
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"categoryId\":" + categoryId
								+ ",\"unit\":\"KG\",\"salePrice\":12.50}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Arroz"))
				.andExpect(jsonPath("$.category.id").value((int) categoryId))
				.andExpect(jsonPath("$.category.name").value("Granos"))
				.andExpect(jsonPath("$.unit").value("KG"));

		mockMvc.perform(get(productsUrl()).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].category.id").value((int) categoryId))
				.andExpect(jsonPath("$[0].category.name").value("Granos"))
				.andExpect(jsonPath("$[0].unit").value("KG"));
	}

	@Test
	void ownerCreatesProductWithUnknownCategoryReturns400() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"categoryId\":999999,\"salePrice\":12.50}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Category not found"));

		Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM product", Integer.class);
		assertEquals(0, count);
	}

	@Test
	void sellerCannotCreateProduct() throws Exception {
		String token = login(SELLER_PHONE);

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"salePrice\":12.50}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void strangerCannotListProducts() throws Exception {
		String token = login(STRANGER_PHONE);

		mockMvc.perform(get(productsUrl()).header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());
	}

	@Test
	void sellerListsProducts() throws Exception {
		long productId = createProduct(login(OWNER_PHONE));
		String token = login(SELLER_PHONE);

		mockMvc.perform(get(productsUrl()).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value((int) productId))
				.andExpect(jsonPath("$[0].name").value("Arroz"));
	}

	@Test
	void ownerUpdatesProductPrice() throws Exception {
		String token = login(OWNER_PHONE);
		long productId = createProduct(token);

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"salePrice\":15.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.salePrice").value(15.0))
				.andExpect(jsonPath("$.category").value(nullValue()))
				.andExpect(jsonPath("$.unit").value("UNIT"));
	}

	@Test
	void ownerUpdatesProductCategoryAndUnit() throws Exception {
		long granosId = insertCategory("Granos");
		long lacteosId = insertCategory("Lacteos");
		String token = login(OWNER_PHONE);
		long productId = createProductWithCategory(token, granosId, "KG");

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"categoryId\":" + lacteosId
								+ ",\"unit\":\"L\",\"salePrice\":15.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.category.id").value((int) lacteosId))
				.andExpect(jsonPath("$.category.name").value("Lacteos"))
				.andExpect(jsonPath("$.unit").value("L"));

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"salePrice\":15.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.category").value(nullValue()))
				.andExpect(jsonPath("$.unit").value("L"));

		mockMvc.perform(get(productsUrl()).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].category").value(nullValue()))
				.andExpect(jsonPath("$[0].unit").value("L"));
	}

	@Test
	void ownerUpdatesProductWithUnknownCategoryReturns400() throws Exception {
		long granosId = insertCategory("Granos");
		String token = login(OWNER_PHONE);
		long productId = createProductWithCategory(token, granosId, "UNIT");

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"categoryId\":999999,\"salePrice\":15.00}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Category not found"));

		Long storedCategoryId = jdbcTemplate.queryForObject(
				"SELECT category_id FROM product WHERE id = ?", Long.class, productId);
		assertEquals(granosId, storedCategoryId.longValue());
	}

	@Test
	void invalidUnitRejectedOnCreateAndUpdate() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"unit\":\"BOX\",\"salePrice\":12.50}"))
				.andExpect(status().isBadRequest());

		long productId = createProduct(token);

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"unit\":\"BOX\",\"salePrice\":12.50}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void ownerRegistersInitialStockAndReadsBalance() throws Exception {
		String token = login(OWNER_PHONE);
		long productId = createProduct(token);

		registerMovement(token, productId, "INITIAL", "10")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.movementType").value("INITIAL"))
				.andExpect(jsonPath("$.quantity").value(10));

		mockMvc.perform(get(stockUrl(productId)).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.productId").value((int) productId))
				.andExpect(jsonPath("$.balance").value(10.0));
	}

	@Test
	void negativeInitialStockRejected() throws Exception {
		String token = login(OWNER_PHONE);
		long productId = createProduct(token);

		registerMovement(token, productId, "INITIAL", "-1").andExpect(status().isBadRequest());
	}

	@Test
	void adjustmentWithNegativeQuantityUpdatesBalance() throws Exception {
		String token = login(OWNER_PHONE);
		long productId = createProduct(token);

		registerMovement(token, productId, "INITIAL", "10").andExpect(status().isCreated());
		registerMovement(token, productId, "ADJUSTMENT", "-2.5").andExpect(status().isCreated());

		mockMvc.perform(get(stockUrl(productId)).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(7.5));
	}

	@Test
	void saleMovementTypeRejected() throws Exception {
		String token = login(OWNER_PHONE);
		long productId = createProduct(token);

		registerMovement(token, productId, "SALE", "-1").andExpect(status().isBadRequest());
	}

	@Test
	void sellerCannotRegisterStock() throws Exception {
		long productId = createProduct(login(OWNER_PHONE));
		String token = login(SELLER_PHONE);

		registerMovement(token, productId, "INITIAL", "10").andExpect(status().isForbidden());
	}

	@Test
	void unknownProductReturns404() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(get(stockUrl(999999L)).header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	private long insertUser(String phone, String passwordHash) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO app_user (phone, full_name, password_hash, is_superadmin, active) VALUES (?, ?, ?, ?, ?) RETURNING id",
				Long.class, phone, "Test User", passwordHash, false, true);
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

	private long createProduct(String token) throws Exception {
		return createProduct(token, "Arroz", "12.50");
	}

	private long createProduct(String token, String name, String salePrice) throws Exception {
		String body = mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"" + name + "\",\"salePrice\":" + salePrice + "}"))
				.andExpect(status().isCreated())
				.andReturn()
				.getResponse()
				.getContentAsString();
		Number id = JsonPath.read(body, "$.id");
		return id.longValue();
	}

	private long createProductWithCategory(String token, long categoryId, String unit) throws Exception {
		String body = mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"categoryId\":" + categoryId + ",\"unit\":\"" + unit
								+ "\",\"salePrice\":12.50}"))
				.andExpect(status().isCreated())
				.andReturn()
				.getResponse()
				.getContentAsString();
		Number id = JsonPath.read(body, "$.id");
		return id.longValue();
	}

	private ResultActions registerMovement(String token, long productId, String movementType, String quantity)
			throws Exception {
		return mockMvc.perform(post(productsUrl() + "/" + productId + "/stock-movements")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"movementType\":\"" + movementType + "\",\"quantity\":" + quantity + "}"));
	}

	private String productsUrl() {
		return "/api/v1/shops/" + shopId + "/products";
	}

	private String stockUrl(long productId) {
		return productsUrl() + "/" + productId + "/stock";
	}

}
