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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CatalogBarcodeIntegrationTest {

	private static final String OWNER_PHONE = "+51987654350";

	private static final String SELLER_PHONE = "+51987654351";

	private static final String STRANGER_PHONE = "+51987654352";

	private static final String PASSWORD = "secret";

	private static final String TEST_SECRET = "bWl0aWVuZGEtdGVzdC1zZWNyZXQtMzItYnl0ZXMhISEh";

	private static final String INVALID_BARCODE_MESSAGE = "Invalid barcode: must be 8 to 14 digits";

	private static final String DUPLICATE_BARCODE_MESSAGE = "A product with this barcode already exists in this shop";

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

	private long secondShopId;

	@BeforeEach
	void seedData() {
		jdbcTemplate.update("DELETE FROM stock_movement");
		jdbcTemplate.update("DELETE FROM product");
		jdbcTemplate.update("DELETE FROM catalog_product");
		jdbcTemplate.update("DELETE FROM category");
		jdbcTemplate.update("DELETE FROM shop_membership");
		jdbcTemplate.update("DELETE FROM shop");
		jdbcTemplate.update("DELETE FROM app_user");

		String passwordHash = new BCryptPasswordEncoder().encode(PASSWORD);
		long ownerId = insertUser(OWNER_PHONE, passwordHash);
		long sellerId = insertUser(SELLER_PHONE, passwordHash);
		insertUser(STRANGER_PHONE, passwordHash);

		shopId = insertShop("Tienda A");
		secondShopId = insertShop("Tienda B");

		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopId, ownerId, "OWNER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopId, sellerId, "SELLER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				secondShopId, ownerId, "OWNER");
	}

	@Test
	void ownerCreatesProductWithBarcodeAndLeadingZerosPreserved() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"00123456\",\"salePrice\":12.50}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Arroz"))
				.andExpect(jsonPath("$.barcode").value("00123456"))
				.andExpect(jsonPath("$.category").value(nullValue()))
				.andExpect(jsonPath("$.unit").value("UNIT"));

		mockMvc.perform(get(productsUrl()).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].barcode").value("00123456"))
				.andExpect(jsonPath("$[0].unit").value("UNIT"));
	}

	@Test
	void invalidBarcodeRejectedOnCreateAndUpdate() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"123\",\"salePrice\":12.50}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(INVALID_BARCODE_MESSAGE));

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"abcdefgh\",\"salePrice\":12.50}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(INVALID_BARCODE_MESSAGE));

		long productId = createProduct(token, shopId, "Arroz", null);

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"123\",\"salePrice\":12.50}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(INVALID_BARCODE_MESSAGE));
	}

	@Test
	void duplicateBarcodeInSameShopRejected() throws Exception {
		String token = login(OWNER_PHONE);
		createProduct(token, shopId, "Arroz", "7751234567890");
		long secondProductId = createProduct(token, shopId, "Frijol", null);

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Sal\",\"barcode\":\"7751234567890\",\"salePrice\":5.00}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(DUPLICATE_BARCODE_MESSAGE));

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Sal\",\"barcode\":\" 7751234567890 \",\"salePrice\":5.00}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(DUPLICATE_BARCODE_MESSAGE));

		mockMvc.perform(put(productsUrl() + "/" + secondProductId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Frijol\",\"barcode\":\"7751234567890\",\"salePrice\":5.00}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(DUPLICATE_BARCODE_MESSAGE));

		mockMvc.perform(get(productsUrl()).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[1].name").value("Frijol"))
				.andExpect(jsonPath("$[1].barcode").value(nullValue()));
	}

	@Test
	void sameBarcodeAllowedInDifferentShop() throws Exception {
		String token = login(OWNER_PHONE);
		createProduct(token, shopId, "Arroz", "7751234567890");

		mockMvc.perform(post(productsUrl(secondShopId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"7751234567890\",\"salePrice\":12.50}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.barcode").value("7751234567890"));

		mockMvc.perform(get(productsUrl(secondShopId)).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].barcode").value("7751234567890"));
	}

	@Test
	void ownerUpdatesAndClearsBarcode() throws Exception {
		String token = login(OWNER_PHONE);
		long productId = createProduct(token, shopId, "Arroz", "7751234567890");

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\" 7751234567891 \",\"salePrice\":12.50}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.barcode").value("7751234567891"));

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"7751234567891\",\"salePrice\":13.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.barcode").value("7751234567891"));

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"\",\"salePrice\":13.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.barcode").value(nullValue()));

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"7751234567892\",\"salePrice\":13.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.barcode").value("7751234567892"));

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"   \",\"salePrice\":13.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.barcode").value(nullValue()));

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"7751234567893\",\"salePrice\":13.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.barcode").value("7751234567893"));

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"salePrice\":13.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.barcode").value(nullValue()));
	}

	@Test
	void sellerCannotCreateOrUpdateProductWithBarcode() throws Exception {
		long productId = createProduct(login(OWNER_PHONE), shopId, "Arroz", "7751234567890");
		String sellerToken = login(SELLER_PHONE);

		mockMvc.perform(post(productsUrl())
						.header("Authorization", "Bearer " + sellerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Frijol\",\"barcode\":\"7751234567891\",\"salePrice\":5.00}"))
				.andExpect(status().isForbidden());

		mockMvc.perform(put(productsUrl() + "/" + productId)
						.header("Authorization", "Bearer " + sellerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Arroz\",\"barcode\":\"7751234567891\",\"salePrice\":12.50}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void lookupReturnsCatalogProductForAuthenticatedUserWithoutMembership() throws Exception {
		long categoryId = insertCategory("Lacteos");
		long catalogId = insertCatalogProduct("7751234567890", "Leche Gloria 400g", categoryId);
		long noCategoryId = insertCatalogProduct("00123456", "Pan Frances", null);
		String token = login(STRANGER_PHONE);

		mockMvc.perform(get(lookupUrl("7751234567890")).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value((int) catalogId))
				.andExpect(jsonPath("$.barcode").value("7751234567890"))
				.andExpect(jsonPath("$.name").value("Leche Gloria 400g"))
				.andExpect(jsonPath("$.category.id").value((int) categoryId))
				.andExpect(jsonPath("$.category.name").value("Lacteos"));

		mockMvc.perform(get(lookupUrl("00123456")).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value((int) noCategoryId))
				.andExpect(jsonPath("$.barcode").value("00123456"))
				.andExpect(jsonPath("$.name").value("Pan Frances"))
				.andExpect(jsonPath("$.category").value(nullValue()));
	}

	@Test
	void lookupUnknownBarcodeReturns404() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(get(lookupUrl("7759999999999")).header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	@Test
	void lookupInvalidBarcodeReturns400() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(get(lookupUrl("123")).header("Authorization", "Bearer " + token))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(INVALID_BARCODE_MESSAGE));

		mockMvc.perform(get(lookupUrl("abcdefgh")).header("Authorization", "Bearer " + token))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(INVALID_BARCODE_MESSAGE));
	}

	@Test
	void lookupWithoutTokenReturns401() throws Exception {
		insertCatalogProduct("7751234567890", "Leche Gloria 400g");

		mockMvc.perform(get(lookupUrl("7751234567890")))
				.andExpect(status().isUnauthorized());
	}

	private long insertUser(String phone, String passwordHash) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO app_user (phone, full_name, password_hash, is_superadmin, active) VALUES (?, ?, ?, ?, ?) RETURNING id",
				Long.class, phone, "Test User", passwordHash, false, true);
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

	private ResultActions createProductRequest(String token, long targetShopId, String name, String barcode)
			throws Exception {
		String barcodeField = barcode == null ? "" : ",\"barcode\":\"" + barcode + "\"";
		return mockMvc.perform(post(productsUrl(targetShopId))
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"" + name + "\"" + barcodeField + ",\"salePrice\":12.50}"));
	}

	private long createProduct(String token, long targetShopId, String name, String barcode) throws Exception {
		String body = createProductRequest(token, targetShopId, name, barcode)
				.andExpect(status().isCreated())
				.andReturn()
				.getResponse()
				.getContentAsString();
		Number id = JsonPath.read(body, "$.id");
		return id.longValue();
	}

	private String productsUrl() {
		return productsUrl(shopId);
	}

	private String productsUrl(long targetShopId) {
		return "/api/v1/shops/" + targetShopId + "/products";
	}

	private String lookupUrl(String barcode) {
		return "/api/v1/catalog/barcodes/" + barcode;
	}

}
