package com.mitienda.sales;

import java.time.Instant;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
class SalesHistoryIntegrationTest {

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

	private long riceId;

	private long oilId;

	private long soapId;

	private long ownerUserId;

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
		ownerUserId = insertUser(OWNER_PHONE, "Dueño de Prueba", passwordHash);
		long sellerId = insertUser(SELLER_PHONE, "Vendedor Prueba", passwordHash);
		long strangerId = insertUser(STRANGER_PHONE, "Dueño de Otra Tienda", passwordHash);

		shopAId = insertShop("Tienda A", true);
		shopBId = insertShop("Tienda B", false);

		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopAId, ownerUserId, "OWNER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopAId, sellerId, "SELLER");
		jdbcTemplate.update("INSERT INTO shop_membership (shop_id, user_id, role) VALUES (?, ?, ?)",
				shopBId, strangerId, "OWNER");

		riceId = insertProduct(shopAId, "Rice", "2.50");
		oilId = insertProduct(shopAId, "Oil", "10.00");
		soapId = insertProduct(shopBId, "Soap", "5.00");
	}

	@Test
	void emptyShopReturnsEmptyArray() throws Exception {
		String token = login(OWNER_PHONE);

		listSales(token, shopAId, null)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void historyReturnsAllFieldsNewestFirst() throws Exception {
		String ownerToken = login(OWNER_PHONE);
		String sellerToken = login(SELLER_PHONE);
		long sessionId = openSession(ownerToken, shopAId, "50.00");
		long customerId = insertCustomer(shopAId, "Cliente Fiado");

		long cashSaleId = createSaleForId(ownerToken, shopAId,
				cashSaleBody("CASH", "nota uno", item(riceId, "2")));
		long yapeSaleId = createSaleForId(sellerToken, shopAId,
				cashSaleBody("YAPE", null, item(oilId, "1")));
		long creditSaleId = createSaleForId(ownerToken, shopAId,
				creditSaleBody(customerId, "fiado", item(riceId, "3")));

		setCreatedAt(cashSaleId, "2026-12-26T10:00:00Z");
		setCreatedAt(yapeSaleId, "2026-12-26T12:00:00Z");
		setCreatedAt(creditSaleId, "2026-12-26T14:00:00Z");

		listSales(ownerToken, shopAId, null)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].id").value((int) creditSaleId))
				.andExpect(jsonPath("$[0].total").value(7.5))
				.andExpect(jsonPath("$[0].paymentType").value("CREDIT"))
				.andExpect(jsonPath("$[0].paymentMethod").doesNotExist())
				.andExpect(jsonPath("$[0].cashSessionId").doesNotExist())
				.andExpect(jsonPath("$[0].customerId").value((int) customerId))
				.andExpect(jsonPath("$[0].customerName").value("Cliente Fiado"))
				.andExpect(jsonPath("$[0].soldByFullName").value("Dueño de Prueba"))
				.andExpect(jsonPath("$[0].note").value("fiado"))
				.andExpect(jsonPath("$[0].createdAt").value("2026-12-26T14:00:00Z"))
				.andExpect(jsonPath("$[0].items.length()").value(1))
				.andExpect(jsonPath("$[0].items[0].productId").value((int) riceId))
				.andExpect(jsonPath("$[0].items[0].productName").value("Rice"))
				.andExpect(jsonPath("$[0].items[0].unitPrice").value(2.5))
				.andExpect(jsonPath("$[0].items[0].quantity").value(3))
				.andExpect(jsonPath("$[0].items[0].subtotal").value(7.5))
				.andExpect(jsonPath("$[1].id").value((int) yapeSaleId))
				.andExpect(jsonPath("$[1].total").value(10.0))
				.andExpect(jsonPath("$[1].paymentType").value("CASH"))
				.andExpect(jsonPath("$[1].paymentMethod").value("YAPE"))
				.andExpect(jsonPath("$[1].cashSessionId").value((int) sessionId))
				.andExpect(jsonPath("$[1].customerId").doesNotExist())
				.andExpect(jsonPath("$[1].customerName").doesNotExist())
				.andExpect(jsonPath("$[1].soldByFullName").value("Vendedor Prueba"))
				.andExpect(jsonPath("$[1].note").doesNotExist())
				.andExpect(jsonPath("$[1].createdAt").value("2026-12-26T12:00:00Z"))
				.andExpect(jsonPath("$[1].items.length()").value(1))
				.andExpect(jsonPath("$[1].items[0].productId").value((int) oilId))
				.andExpect(jsonPath("$[1].items[0].productName").value("Oil"))
				.andExpect(jsonPath("$[1].items[0].unitPrice").value(10.0))
				.andExpect(jsonPath("$[1].items[0].quantity").value(1))
				.andExpect(jsonPath("$[1].items[0].subtotal").value(10.0))
				.andExpect(jsonPath("$[2].id").value((int) cashSaleId))
				.andExpect(jsonPath("$[2].total").value(5.0))
				.andExpect(jsonPath("$[2].paymentType").value("CASH"))
				.andExpect(jsonPath("$[2].paymentMethod").value("CASH"))
				.andExpect(jsonPath("$[2].cashSessionId").value((int) sessionId))
				.andExpect(jsonPath("$[2].customerId").doesNotExist())
				.andExpect(jsonPath("$[2].customerName").doesNotExist())
				.andExpect(jsonPath("$[2].soldByFullName").value("Dueño de Prueba"))
				.andExpect(jsonPath("$[2].note").value("nota uno"))
				.andExpect(jsonPath("$[2].createdAt").value("2026-12-26T10:00:00Z"))
				.andExpect(jsonPath("$[2].items.length()").value(1))
				.andExpect(jsonPath("$[2].items[0].productId").value((int) riceId))
				.andExpect(jsonPath("$[2].items[0].productName").value("Rice"))
				.andExpect(jsonPath("$[2].items[0].unitPrice").value(2.5))
				.andExpect(jsonPath("$[2].items[0].quantity").value(2))
				.andExpect(jsonPath("$[2].items[0].subtotal").value(5.0));
	}

	@Test
	void creditSalesResolveEachCustomerName() throws Exception {
		String token = login(OWNER_PHONE);
		long firstCustomerId = insertCustomer(shopAId, "Rosa");
		long secondCustomerId = insertCustomer(shopAId, "Miguel");

		long firstSaleId = createSaleForId(token, shopAId,
				creditSaleBody(firstCustomerId, null, item(riceId, "1")));
		long secondSaleId = createSaleForId(token, shopAId,
				creditSaleBody(secondCustomerId, null, item(oilId, "1")));
		setCreatedAt(firstSaleId, "2026-12-26T10:00:00Z");
		setCreatedAt(secondSaleId, "2026-12-26T11:00:00Z");

		listSales(token, shopAId, null)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].id").value((int) secondSaleId))
				.andExpect(jsonPath("$[0].customerId").value((int) secondCustomerId))
				.andExpect(jsonPath("$[0].customerName").value("Miguel"))
				.andExpect(jsonPath("$[1].id").value((int) firstSaleId))
				.andExpect(jsonPath("$[1].customerId").value((int) firstCustomerId))
				.andExpect(jsonPath("$[1].customerName").value("Rosa"));
	}

	@Test
	void fromAndToFilterUseInclusiveFromExclusiveTo() throws Exception {
		String token = login(OWNER_PHONE);
		openSession(token, shopAId, "50.00");
		long firstId = createSaleForId(token, shopAId, cashSaleBody("CASH", null, item(riceId, "1")));
		long secondId = createSaleForId(token, shopAId, cashSaleBody("CASH", null, item(riceId, "1")));
		long thirdId = createSaleForId(token, shopAId, cashSaleBody("CASH", null, item(riceId, "1")));
		setCreatedAt(firstId, "2026-12-26T10:00:00Z");
		setCreatedAt(secondId, "2026-12-26T12:00:00Z");
		setCreatedAt(thirdId, "2026-12-26T14:00:00Z");

		listSales(token, shopAId, "from=2026-12-26T10:00:00Z&to=2026-12-26T14:00:00Z")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].id").value((int) secondId))
				.andExpect(jsonPath("$[1].id").value((int) firstId));

		listSales(token, shopAId, "from=2026-12-26T05:00:00-05:00&to=2026-12-26T09:00:00-05:00")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].id").value((int) secondId))
				.andExpect(jsonPath("$[1].id").value((int) firstId));

		listSales(token, shopAId, "from=2026-12-26T12:00:00Z")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].id").value((int) thirdId))
				.andExpect(jsonPath("$[1].id").value((int) secondId));

		listSales(token, shopAId, "to=2026-12-26T12:00:00Z")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value((int) firstId));
	}

	@Test
	void invalidTimestampRejectedWithExactDetail() throws Exception {
		String token = login(OWNER_PHONE);

		listSales(token, shopAId, "from=not-a-timestamp")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Invalid 'from' timestamp: expected ISO-8601 with offset"));

		listSales(token, shopAId, "to=2026-12-26T10:00:00")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Invalid 'to' timestamp: expected ISO-8601 with offset"));

		listSales(token, shopAId, "from=2026-12-26T10:00:00Z&to=2026-12-26T10:00:00Z")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("The 'from' timestamp must be before 'to'"));

		listSales(token, shopAId, "from=2026-12-26T12:00:00Z&to=2026-12-26T10:00:00Z")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("The 'from' timestamp must be before 'to'"));
	}

	@Test
	void defaultHistoryReturnsLatestFiftySales() throws Exception {
		String token = login(OWNER_PHONE);
		openSession(token, shopAId, "50.00");
		List<Long> saleIds = new ArrayList<>();
		for (int i = 0; i < 55; i++) {
			saleIds.add(createSaleForId(token, shopAId, cashSaleBody("CASH", null, item(riceId, "1"))));
		}
		Instant base = Instant.parse("2026-12-26T00:00:00Z");
		for (int i = 0; i < saleIds.size(); i++) {
			setCreatedAt(saleIds.get(i), base.plusSeconds(i).toString());
		}

		listSales(token, shopAId, null)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(50))
				.andExpect(jsonPath("$[0].id").value((int) saleIds.get(54).longValue()))
				.andExpect(jsonPath("$[0].createdAt").value("2026-12-26T00:00:54Z"))
				.andExpect(jsonPath("$[49].id").value((int) saleIds.get(5).longValue()))
				.andExpect(jsonPath("$[49].createdAt").value("2026-12-26T00:00:05Z"));
	}

	@Test
	void filteredHistoryCapsAtTwoHundredSales() throws Exception {
		String token = login(OWNER_PHONE);
		List<Long> saleIds = new ArrayList<>();
		Instant base = Instant.parse("2026-12-26T00:00:00Z");
		for (int i = 0; i < 205; i++) {
			Long id = jdbcTemplate.queryForObject(
					"INSERT INTO sale (shop_id, sold_by, payment_type, payment_method, total, created_at) VALUES (?, ?, 'CASH', 'CASH', 1.00, ?::timestamptz) RETURNING id",
					Long.class, shopAId, ownerUserId, base.plusSeconds(i).toString());
			saleIds.add(id);
		}

		listSales(token, shopAId, "from=2026-12-26T00:00:00Z")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(200))
				.andExpect(jsonPath("$[0].id").value((int) saleIds.get(204).longValue()))
				.andExpect(jsonPath("$[0].items.length()").value(0))
				.andExpect(jsonPath("$[199].id").value((int) saleIds.get(5).longValue()));
	}

	@Test
	void sellerCanReadHistory() throws Exception {
		String ownerToken = login(OWNER_PHONE);
		String sellerToken = login(SELLER_PHONE);
		openSession(ownerToken, shopAId, "50.00");
		long saleId = createSaleForId(ownerToken, shopAId, cashSaleBody("CASH", null, item(riceId, "1")));

		listSales(sellerToken, shopAId, null)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value((int) saleId));
	}

	@Test
	void memberOfAnotherShopCannotReadHistory() throws Exception {
		String strangerToken = login(STRANGER_PHONE);

		listSales(strangerToken, shopAId, null)
				.andExpect(status().isForbidden());
	}

	@Test
	void unauthenticatedRequestRejected() throws Exception {
		listSales(null, shopAId, null)
				.andExpect(status().isUnauthorized());
	}

	@Test
	void otherShopSalesAreNotReturned() throws Exception {
		String token = login(OWNER_PHONE);
		String strangerToken = login(STRANGER_PHONE);
		createSaleForId(strangerToken, shopBId, cashSaleBody("CASH", null, item(soapId, "1")));

		listSales(token, shopAId, null)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	private long insertUser(String phone, String fullName, String passwordHash) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO app_user (phone, full_name, password_hash, is_superadmin, active) VALUES (?, ?, ?, ?, ?) RETURNING id",
				Long.class, phone, fullName, passwordHash, false, true);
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

	private long insertCustomer(long shopId, String name) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO customer (shop_id, name, active) VALUES (?, ?, ?) RETURNING id",
				Long.class, shopId, name, true);
	}

	private void setCreatedAt(long saleId, String timestamp) {
		jdbcTemplate.update("UPDATE sale SET created_at = ?::timestamptz WHERE id = ?", timestamp, saleId);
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

	private ResultActions listSales(String token, long shopId, String query) throws Exception {
		String url = salesUrl(shopId) + (query == null ? "" : "?" + query);
		MockHttpServletRequestBuilder request = get(url);
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		return mockMvc.perform(request);
	}

	private ResultActions createSale(String token, long shopId, String body) throws Exception {
		return mockMvc.perform(post(salesUrl(shopId))
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private long createSaleForId(String token, long shopId, String body) throws Exception {
		String response = createSale(token, shopId, body)
				.andExpect(status().isCreated())
				.andReturn()
				.getResponse()
				.getContentAsString();
		Number id = JsonPath.read(response, "$.id");
		return id.longValue();
	}

	private static String item(long productId, String quantity) {
		return "{\"productId\":" + productId + ",\"quantity\":" + quantity + "}";
	}

	private static String cashSaleBody(String paymentMethod, String note, String... items) {
		String notePart = (note == null) ? "" : ",\"note\":\"" + note + "\"";
		return "{\"paymentMethod\":\"" + paymentMethod + "\",\"items\":[" + String.join(",", items) + "]"
				+ notePart + "}";
	}

	private static String creditSaleBody(long customerId, String note, String... items) {
		String notePart = (note == null) ? "" : ",\"note\":\"" + note + "\"";
		return "{\"paymentType\":\"CREDIT\",\"customerId\":" + customerId + ",\"items\":["
				+ String.join(",", items) + "]" + notePart + "}";
	}

	private String salesUrl(long shopId) {
		return "/api/v1/shops/" + shopId + "/sales";
	}

	private String cashSessionsUrl(long shopId) {
		return "/api/v1/shops/" + shopId + "/cash-sessions";
	}

}
