package com.mitienda.credit;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CreditIntegrationTest {

	private static final String OWNER_PHONE = "+51987654360";

	private static final String SELLER_PHONE = "+51987654361";

	private static final String STRANGER_PHONE = "+51987654362";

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

	private long productAId;

	private long productBId;

	@BeforeEach
	void seedData() {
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
		shopBId = insertShop("Tienda B", false);

		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopAId, ownerId, "OWNER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopAId, sellerId, "SELLER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopBId, ownerId, "OWNER");

		productAId = insertProduct(shopAId, "P1", "5.00");
		productBId = insertProduct(shopBId, "P2", "5.00");
	}

	@Test
	void ownerCreatesCustomerWithNormalizedPhone() throws Exception {
		String token = login(OWNER_PHONE);

		mockMvc.perform(post(customersUrl(shopAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Vecina Rosa\",\"phone\":\"987654321\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.name").value("Vecina Rosa"))
				.andExpect(jsonPath("$.phone").value("+51987654321"))
				.andExpect(jsonPath("$.active").value(true));
	}

	@Test
	void sellerCreatesCustomer() throws Exception {
		String token = login(SELLER_PHONE);

		mockMvc.perform(post(customersUrl(shopAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Cliente del vendedor\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Cliente del vendedor"))
				.andExpect(jsonPath("$.active").value(true));
	}

	@Test
	void strangerCannotCreateCustomer() throws Exception {
		String token = login(STRANGER_PHONE);

		mockMvc.perform(post(customersUrl(shopAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Intruso\"}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void creditSaleCreatesChargeAndDebt() throws Exception {
		String token = login(OWNER_PHONE);
		long customerId = createCustomer(token, shopAId, "Cliente Fiado", null);

		String body = createSale(token, shopAId, creditSaleBody(customerId, item(productAId, "2")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.total").value(10.0))
				.andExpect(jsonPath("$.paymentType").value("CREDIT"))
				.andExpect(jsonPath("$.paymentMethod").doesNotExist())
				.andExpect(jsonPath("$.cashSessionId").doesNotExist())
				.andReturn()
				.getResponse()
				.getContentAsString();
		Number saleId = JsonPath.read(body, "$.id");

		mockMvc.perform(get(customerUrl(shopAId, customerId) + "/debt")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.customerId").value((int) customerId))
				.andExpect(jsonPath("$.balance").value(10.0));

		mockMvc.perform(get(customerUrl(shopAId, customerId) + "/movements")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].movementType").value("CHARGE"))
				.andExpect(jsonPath("$[0].amount").value(10.0))
				.andExpect(jsonPath("$[0].paymentMethod").doesNotExist())
				.andExpect(jsonPath("$[0].saleId").value(saleId.intValue()))
				.andExpect(jsonPath("$[0].note").value("Credit sale " + saleId.longValue()))
				.andExpect(jsonPath("$[0].createdAt").isNotEmpty());

		mockMvc.perform(get(stockUrl(shopAId, productAId)).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(-2.0));
	}

	@Test
	void creditSaleRequiresCustomer() throws Exception {
		String token = login(OWNER_PHONE);

		createSale(token, shopAId, "{\"paymentType\":\"CREDIT\",\"items\":[" + item(productAId, "1") + "]}")
				.andExpect(status().isBadRequest());
	}

	@Test
	void cashSaleRejectsCustomerId() throws Exception {
		String token = login(OWNER_PHONE);
		long customerId = createCustomer(token, shopAId, "Cliente Efectivo", null);

		createSale(token, shopAId,
				"{\"paymentMethod\":\"CASH\",\"customerId\":" + customerId + ",\"items\":[" + item(productAId, "1")
						+ "]}")
				.andExpect(status().isBadRequest());
	}

	@Test
	void paymentReducesDebt() throws Exception {
		String token = login(OWNER_PHONE);
		long customerId = createCustomer(token, shopAId, "Cliente Pago", null);
		createSale(token, shopAId, creditSaleBody(customerId, item(productAId, "2")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.total").value(10.0));

		mockMvc.perform(post(customerUrl(shopAId, customerId) + "/payments")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":4.00,\"paymentMethod\":\"CASH\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.movementType").value("PAYMENT"))
				.andExpect(jsonPath("$.amount").value(-4.0))
				.andExpect(jsonPath("$.paymentMethod").value("CASH"))
				.andExpect(jsonPath("$.saleId").doesNotExist())
				.andExpect(jsonPath("$.createdAt").isNotEmpty());

		mockMvc.perform(get(customerUrl(shopAId, customerId) + "/debt")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(6.0));
	}

	@Test
	void paymentAmountMustBePositive() throws Exception {
		String token = login(OWNER_PHONE);
		long customerId = createCustomer(token, shopAId, "Cliente Cero", null);

		mockMvc.perform(post(customerUrl(shopAId, customerId) + "/payments")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":0,\"paymentMethod\":\"CASH\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void customerFromAnotherShopRejected() throws Exception {
		String token = login(OWNER_PHONE);
		long customerId = createCustomer(token, shopAId, "Cliente Tienda A", null);

		createSale(token, shopBId, creditSaleBody(customerId, item(productBId, "1")))
				.andExpect(status().isNotFound());
	}

	@Test
	void sellerCanRegisterPayment() throws Exception {
		String token = login(SELLER_PHONE);
		long customerId = createCustomer(token, shopAId, "Cliente Vendedor", null);

		mockMvc.perform(post(customerUrl(shopAId, customerId) + "/payments")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":3.00,\"paymentMethod\":\"YAPE\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.movementType").value("PAYMENT"))
				.andExpect(jsonPath("$.amount").value(-3.0))
				.andExpect(jsonPath("$.paymentMethod").value("YAPE"));
	}

	@Test
	void creditSaleDoesNotRequireOpenCashSession() throws Exception {
		String token = login(OWNER_PHONE);
		long customerId = createCustomer(token, shopAId, "Cliente Sin Caja", null);

		createSale(token, shopAId, creditSaleBody(customerId, item(productAId, "1")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.cashSessionId").doesNotExist());
	}

	@Test
	void inactiveCustomerCreditSaleRejected() throws Exception {
		String token = login(OWNER_PHONE);
		long customerId = createCustomer(token, shopAId, "Cliente Inactivo", null);

		mockMvc.perform(put(customerUrl(shopAId, customerId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Cliente Inactivo\",\"active\":false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false));

		createSale(token, shopAId, creditSaleBody(customerId, item(productAId, "1")))
				.andExpect(status().isBadRequest());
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

	private long insertProduct(long shopId, String name, String salePrice) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO product (shop_id, name, sale_price, active) VALUES (?, ?, ?, ?) RETURNING id",
				Long.class, shopId, name, new java.math.BigDecimal(salePrice), true);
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

	private long createCustomer(String token, long shopId, String name, String phone) throws Exception {
		String content = (phone == null) ? "{\"name\":\"" + name + "\"}"
				: "{\"name\":\"" + name + "\",\"phone\":\"" + phone + "\"}";
		String body = mockMvc.perform(post(customersUrl(shopId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content(content))
				.andExpect(status().isCreated())
				.andReturn()
				.getResponse()
				.getContentAsString();
		Number id = JsonPath.read(body, "$.id");
		return id.longValue();
	}

	private ResultActions createSale(String token, long shopId, String body) throws Exception {
		return mockMvc.perform(post(salesUrl(shopId))
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private static String item(long productId, String quantity) {
		return "{\"productId\":" + productId + ",\"quantity\":" + quantity + "}";
	}

	private static String creditSaleBody(long customerId, String... items) {
		return "{\"paymentType\":\"CREDIT\",\"customerId\":" + customerId + ",\"items\":["
				+ String.join(",", items) + "]}";
	}

	private String customersUrl(long shopId) {
		return "/api/v1/shops/" + shopId + "/customers";
	}

	private String customerUrl(long shopId, long customerId) {
		return customersUrl(shopId) + "/" + customerId;
	}

	private String salesUrl(long shopId) {
		return "/api/v1/shops/" + shopId + "/sales";
	}

	private String stockUrl(long shopId, long productId) {
		return "/api/v1/shops/" + shopId + "/products/" + productId + "/stock";
	}

}
