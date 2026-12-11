package com.mitienda.sales;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class SalesIntegrationTest {

	private static final String OWNER_PHONE = "+51987654350";

	private static final String SELLER_PHONE = "+51987654351";

	private static final String STRANGER_PHONE = "+51987654352";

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

	private long riceId;

	private long oilId;

	private long soapId;

	@BeforeEach
	void seedData() {
		jdbcTemplate.update("DELETE FROM stock_movement");
		jdbcTemplate.update("DELETE FROM sale_item");
		jdbcTemplate.update("DELETE FROM sale");
		jdbcTemplate.update("DELETE FROM cash_session");
		jdbcTemplate.update("DELETE FROM product");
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

		riceId = insertProduct(shopAId, "Rice", "2.50");
		oilId = insertProduct(shopAId, "Oil", "10.00");
		soapId = insertProduct(shopBId, "Soap", "5.00");
	}

	@Test
	void sellerCreatesCashSaleWithItemsAndDecrementsStock() throws Exception {
		String token = login(SELLER_PHONE);
		openSession(token, shopAId, "50.00");

		createSale(token, shopAId, saleBody("CASH", item(riceId, "4"), item(oilId, "2")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.total").value(30.0))
				.andExpect(jsonPath("$.paymentType").value("CASH"))
				.andExpect(jsonPath("$.paymentMethod").value("CASH"))
				.andExpect(jsonPath("$.cashSessionId").isNumber())
				.andExpect(jsonPath("$.createdAt").isNotEmpty())
				.andExpect(jsonPath("$.items.length()").value(2))
				.andExpect(jsonPath("$.items[0].productId").value((int) riceId))
				.andExpect(jsonPath("$.items[0].productName").value("Rice"))
				.andExpect(jsonPath("$.items[0].unitPrice").value(2.5))
				.andExpect(jsonPath("$.items[0].quantity").value(4))
				.andExpect(jsonPath("$.items[0].subtotal").value(10.0))
				.andExpect(jsonPath("$.items[1].productId").value((int) oilId))
				.andExpect(jsonPath("$.items[1].productName").value("Oil"))
				.andExpect(jsonPath("$.items[1].unitPrice").value(10.0))
				.andExpect(jsonPath("$.items[1].quantity").value(2))
				.andExpect(jsonPath("$.items[1].subtotal").value(20.0));

		mockMvc.perform(get(stockUrl(shopAId, riceId)).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(-4.0));
	}

	@Test
	void saleRequiresOpenCashSessionWhenShopUsesDrawer() throws Exception {
		String token = login(SELLER_PHONE);

		createSale(token, shopAId, saleBody("CASH", item(riceId, "1")))
				.andExpect(status().isConflict());
	}

	@Test
	void shopWithoutDrawerSellsWithoutSession() throws Exception {
		String token = login(OWNER_PHONE);

		createSale(token, shopBId, saleBody("CASH", item(soapId, "1")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.total").value(5.0))
				.andExpect(jsonPath("$.cashSessionId").doesNotExist());
	}

	@Test
	void closeSessionCountsOnlyPhysicalCash() throws Exception {
		String token = login(OWNER_PHONE);
		long sessionId = openSession(token, shopAId, "50.00");
		createSale(token, shopAId, saleBody("CASH", item(oilId, "2"))).andExpect(status().isCreated());
		createSale(token, shopAId, saleBody("YAPE", item(oilId, "3"))).andExpect(status().isCreated());

		mockMvc.perform(post(cashSessionsUrl(shopAId) + "/" + sessionId + "/close")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"countedAmount\":70.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.countedAmount").value(70.0))
				.andExpect(jsonPath("$.expectedAmount").value(70.0))
				.andExpect(jsonPath("$.difference").value(0.0))
				.andExpect(jsonPath("$.closedAt").isNotEmpty());
	}

	@Test
	void closeWithMismatchRecordsDifference() throws Exception {
		String token = login(OWNER_PHONE);
		long sessionId = openSession(token, shopAId, "50.00");
		createSale(token, shopAId, saleBody("CASH", item(oilId, "2"))).andExpect(status().isCreated());

		mockMvc.perform(post(cashSessionsUrl(shopAId) + "/" + sessionId + "/close")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"countedAmount\":65.00}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.expectedAmount").value(70.0))
				.andExpect(jsonPath("$.difference").value(-5.0));
	}

	@Test
	void secondOpenSessionRejected() throws Exception {
		String token = login(OWNER_PHONE);
		openSession(token, shopAId, "50.00");

		mockMvc.perform(post(cashSessionsUrl(shopAId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"openingAmount\":50.00}"))
				.andExpect(status().isConflict());
	}

	@Test
	void currentSessionReturnsOpenOrNoContent() throws Exception {
		String token = login(SELLER_PHONE);

		mockMvc.perform(get(cashSessionsUrl(shopAId) + "/current").header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());

		openSession(token, shopAId, "50.00");

		mockMvc.perform(get(cashSessionsUrl(shopAId) + "/current").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.openingAmount").value(50.0))
				.andExpect(jsonPath("$.closedAt").doesNotExist());
	}

	@Test
	void strangerCannotSell() throws Exception {
		String token = login(STRANGER_PHONE);

		createSale(token, shopAId, saleBody("CASH", item(riceId, "1")))
				.andExpect(status().isForbidden());
	}

	@Test
	void invalidItemQuantityRejected() throws Exception {
		String token = login(SELLER_PHONE);

		createSale(token, shopAId, saleBody("CASH", item(riceId, "0")))
				.andExpect(status().isBadRequest());
	}

	@Test
	void productFromAnotherShopRejected() throws Exception {
		String token = login(SELLER_PHONE);
		openSession(token, shopAId, "50.00");

		createSale(token, shopAId, saleBody("CASH", item(soapId, "1")))
				.andExpect(status().isNotFound());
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

	private long openSession(String token, long shopId, String openingAmount) throws Exception {
		String body = mockMvc.perform(post(cashSessionsUrl(shopId))
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"openingAmount\":" + openingAmount + "}"))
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

	private static String saleBody(String paymentMethod, String... items) {
		return "{\"paymentMethod\":\"" + paymentMethod + "\",\"items\":[" + String.join(",", items) + "]}";
	}

	private String salesUrl(long shopId) {
		return "/api/v1/shops/" + shopId + "/sales";
	}

	private String cashSessionsUrl(long shopId) {
		return "/api/v1/shops/" + shopId + "/cash-sessions";
	}

	private String stockUrl(long shopId, long productId) {
		return "/api/v1/shops/" + shopId + "/products/" + productId + "/stock";
	}

}
