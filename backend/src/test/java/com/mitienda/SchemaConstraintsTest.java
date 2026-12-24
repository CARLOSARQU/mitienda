package com.mitienda;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.concurrent.atomic.AtomicLong;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.fail;

@Testcontainers
class SchemaConstraintsTest {

	@Container
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

	private static final AtomicLong PHONE_SEQUENCE = new AtomicLong(System.nanoTime());

	@BeforeAll
	static void migrate() {
		Flyway.configure()
				.dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
				.load()
				.migrate();
	}

	@Test
	void secondOpenCashSessionRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);
			insertCashSession(connection, shopId, userId);

			assertRejected(connection,
					"INSERT INTO cash_session (shop_id, opened_by, opening_amount) VALUES (?, ?, ?)",
					shopId, userId, new BigDecimal("0.00"));
		}
	}

	@Test
	void saleStockMovementWithoutSaleLinkRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);
			long productId = insertProduct(connection, shopId, "Product", "10.00");

			assertRejected(connection,
					"INSERT INTO stock_movement (shop_id, product_id, quantity, movement_type, sale_id, created_by) VALUES (?, ?, ?, ?, ?, ?)",
					shopId, productId, new BigDecimal("-1.000"), "SALE", null, userId);
		}
	}

	@Test
	void purchaseWithNegativeQuantityRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);
			long productId = insertProduct(connection, shopId, "Product", "10.00");

			assertRejected(connection,
					"INSERT INTO stock_movement (shop_id, product_id, quantity, movement_type, sale_id, created_by) VALUES (?, ?, ?, ?, ?, ?)",
					shopId, productId, new BigDecimal("-1.000"), "PURCHASE", null, userId);
		}
	}

	@Test
	void initialWithNegativeQuantityRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);
			long productId = insertProduct(connection, shopId, "Product", "10.00");

			assertRejected(connection,
					"INSERT INTO stock_movement (shop_id, product_id, quantity, movement_type, sale_id, created_by) VALUES (?, ?, ?, ?, ?, ?)",
					shopId, productId, new BigDecimal("-1.000"), "INITIAL", null, userId);
		}
	}

	@Test
	void positiveCreditPaymentRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);
			long customerId = insertCustomer(connection, shopId, "Customer");

			assertRejected(connection,
					"INSERT INTO credit_movement (shop_id, customer_id, movement_type, amount, payment_method, sale_id, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
					shopId, customerId, "PAYMENT", new BigDecimal("5.00"), "CASH", null, userId);
		}
	}

	@Test
	void creditPaymentWithSaleLinkRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);
			long customerId = insertCustomer(connection, shopId, "Customer");
			long saleId = insertCashSale(connection, shopId, userId, "10.00");

			assertRejected(connection,
					"INSERT INTO credit_movement (shop_id, customer_id, movement_type, amount, payment_method, sale_id, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
					shopId, customerId, "PAYMENT", new BigDecimal("-5.00"), "CASH", saleId, userId);
		}
	}

	@Test
	void cashSaleWithoutPaymentMethodRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);

			assertRejected(connection,
					"INSERT INTO sale (shop_id, sold_by, payment_type, payment_method, total) VALUES (?, ?, ?, ?, ?)",
					shopId, userId, "CASH", null, new BigDecimal("10.00"));
		}
	}

	@Test
	void malformedPhoneRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			assertRejected(connection,
					"INSERT INTO app_user (phone, full_name, password_hash) VALUES (?, ?, ?)",
					"987654321", "Test User", "password-hash");
		}
	}

	@Test
	void crossShopCustomerRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopA = insertShop(connection, "Shop A");
			long shopB = insertShop(connection, "Shop B");
			long userId = insertUser(connection);
			long customerA = insertCustomer(connection, shopA, "Customer A");

			assertRejected(connection,
					"INSERT INTO sale (shop_id, customer_id, sold_by, payment_type, payment_method, total) VALUES (?, ?, ?, ?, ?, ?)",
					shopB, customerA, userId, "CASH", "CASH", new BigDecimal("10.00"));
		}
	}

	@Test
	void crossShopSaleItemRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopA = insertShop(connection, "Shop A");
			long shopB = insertShop(connection, "Shop B");
			long userId = insertUser(connection);
			long saleA = insertCashSale(connection, shopA, userId, "10.00");
			long productB = insertProduct(connection, shopB, "Product B", "5.00");

			assertRejected(connection,
					"INSERT INTO sale_item (sale_id, shop_id, product_id, product_name, unit_price, quantity, subtotal) VALUES (?, ?, ?, ?, ?, ?, ?)",
					saleA, shopA, productB, "Product B", new BigDecimal("5.00"), new BigDecimal("1.000"), new BigDecimal("5.00"));
		}
	}

	@Test
	void inconsistentSessionClosureRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);
			long sessionId = insertCashSession(connection, shopId, userId);

			assertRejectedUpdate(connection,
					"UPDATE cash_session SET closed_at = now(), closed_by = ?, counted_amount = ?, expected_amount = ?, difference = ? WHERE id = ?",
					userId, new BigDecimal("10.00"), new BigDecimal("8.00"), new BigDecimal("5.00"), sessionId);
		}
	}

	@Test
	void crossShopCreditSaleLinkRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopA = insertShop(connection, "Shop A");
			long shopB = insertShop(connection, "Shop B");
			long userId = insertUser(connection);
			long customerA = insertCustomer(connection, shopA, "Customer A");
			long saleB = insertCashSale(connection, shopB, userId, "10.00");

			assertRejected(connection,
					"INSERT INTO credit_movement (shop_id, customer_id, movement_type, amount, payment_method, sale_id, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
					shopA, customerA, "CHARGE", new BigDecimal("5.00"), null, saleB, userId);
		}
	}

	@Test
	void fractionalQuantityAccepted() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);
			long productId = insertProduct(connection, shopId, "Product", "10.00");
			long saleId = insertCashSale(connection, shopId, userId, "5.00");

			assertAccepted(connection,
					"INSERT INTO sale_item (sale_id, shop_id, product_id, product_name, unit_price, quantity, subtotal) VALUES (?, ?, ?, ?, ?, ?, ?)",
					saleId, shopId, productId, "Product", new BigDecimal("10.00"), new BigDecimal("0.500"), new BigDecimal("5.00"));
		}
	}

	@Test
	void yapeCashSaleAccepted() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);

			assertAccepted(connection,
					"INSERT INTO sale (shop_id, sold_by, payment_type, payment_method, total) VALUES (?, ?, ?, ?, ?)",
					shopId, userId, "CASH", "YAPE", new BigDecimal("10.00"));
		}
	}

	@Test
	void consistentClosureAccepted() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			long userId = insertUser(connection);
			long sessionId = insertCashSession(connection, shopId, userId);

			assertAccepted(connection,
					"UPDATE cash_session SET closed_at = now(), closed_by = ?, counted_amount = ?, expected_amount = ?, difference = ? WHERE id = ?",
					userId, new BigDecimal("10.00"), new BigDecimal("8.00"), new BigDecimal("2.00"), sessionId);
		}
	}

	@Test
	void duplicateShopProductBarcodeRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			insertProductWithBarcode(connection, shopId, "Product A", "7751234567890");

			assertRejected(connection,
					"INSERT INTO product (shop_id, name, sale_price, barcode) VALUES (?, ?, ?, ?)",
					shopId, "Product B", new BigDecimal("5.00"), "7751234567890");
		}
	}

	@Test
	void sameShopProductBarcodeInDifferentShopsAccepted() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopA = insertShop(connection, "Shop A");
			long shopB = insertShop(connection, "Shop B");
			insertProductWithBarcode(connection, shopA, "Product A", "7751234567891");

			assertAccepted(connection,
					"INSERT INTO product (shop_id, name, sale_price, barcode) VALUES (?, ?, ?, ?)",
					shopB, "Product B", new BigDecimal("5.00"), "7751234567891");
		}
	}

	@Test
	void multipleNullShopProductBarcodesAccepted() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");
			insertProduct(connection, shopId, "Product A", "5.00");

			assertAccepted(connection,
					"INSERT INTO product (shop_id, name, sale_price, barcode) VALUES (?, ?, ?, ?)",
					shopId, "Product B", new BigDecimal("5.00"), null);
		}
	}

	@Test
	void malformedShopProductBarcodeRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");

			assertRejected(connection,
					"INSERT INTO product (shop_id, name, sale_price, barcode) VALUES (?, ?, ?, ?)",
					shopId, "Product A", new BigDecimal("5.00"), "123");
		}
	}

	@Test
	void duplicateCatalogProductBarcodeRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			insert(connection, "INSERT INTO catalog_product (barcode, name) VALUES (?, ?)",
					"8800000000001", "Catalog Product");

			assertRejected(connection, "INSERT INTO catalog_product (barcode, name) VALUES (?, ?)",
					"8800000000001", "Another Product");
		}
	}

	@Test
	void malformedCatalogProductBarcodeRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			assertRejected(connection, "INSERT INTO catalog_product (barcode, name) VALUES (?, ?)",
					"abcdefgh", "Catalog Product");
		}
	}

	@Test
	void blankCatalogProductNameRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			assertRejected(connection, "INSERT INTO catalog_product (barcode, name) VALUES (?, ?)",
					"8800000000002", "   ");
		}
	}

	@Test
	void validCatalogProductAccepted() throws SQLException {
		try (Connection connection = openConnection()) {
			assertAccepted(connection,
					"INSERT INTO catalog_product (barcode, name) VALUES (?, ?)",
					"8800000000003", "Catalog Product");
		}
	}

	@Test
	void blankCategoryNameRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			assertRejected(connection, "INSERT INTO category (name) VALUES (?)", "   ");
		}
	}

	@Test
	void duplicateCategoryNameRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			insert(connection, "INSERT INTO category (name) VALUES (?)", "Bebidas");

			assertRejected(connection, "INSERT INTO category (name) VALUES (?)", "Bebidas");
		}
	}

	@Test
	void duplicateCategoryNameIgnoringCaseAndSpacesRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			insert(connection, "INSERT INTO category (name) VALUES (?)", "Abarrotes");

			assertRejected(connection, "INSERT INTO category (name) VALUES (?)", "abarrotes");
			assertRejected(connection, "INSERT INTO category (name) VALUES (?)", "  Abarrotes  ");
		}
	}

	@Test
	void unknownProductUnitRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");

			assertRejected(connection,
					"INSERT INTO product (shop_id, name, sale_price, unit) VALUES (?, ?, ?, ?)",
					shopId, "Product", new BigDecimal("5.00"), "BOX");
		}
	}

	@Test
	void unknownProductCategoryRejected() throws SQLException {
		try (Connection connection = openConnection()) {
			long shopId = insertShop(connection, "Shop");

			assertRejected(connection,
					"INSERT INTO product (shop_id, name, sale_price, category_id) VALUES (?, ?, ?, ?)",
					shopId, "Product", new BigDecimal("5.00"), 999999L);
		}
	}

	private static Connection openConnection() throws SQLException {
		return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
	}

	private static long insert(Connection connection, String sql, Object... params) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement(sql, new String[] { "id" })) {
			bind(statement, params);
			statement.executeUpdate();
			try (ResultSet keys = statement.getGeneratedKeys()) {
				if (!keys.next()) {
					throw new SQLException("Insert did not return a generated key: " + sql);
				}
				return keys.getLong(1);
			}
		}
	}

	private static long insertShop(Connection connection, String name) throws SQLException {
		return insert(connection, "INSERT INTO shop (name) VALUES (?)", name);
	}

	private static long insertUser(Connection connection) throws SQLException {
		String phone = "+519" + String.format("%06d", Math.floorMod(PHONE_SEQUENCE.incrementAndGet(), 1_000_000L));
		return insert(connection, "INSERT INTO app_user (phone, full_name, password_hash) VALUES (?, ?, ?)",
				phone, "Test User", "password-hash");
	}

	private static long insertCustomer(Connection connection, long shopId, String name) throws SQLException {
		return insert(connection, "INSERT INTO customer (shop_id, name) VALUES (?, ?)", shopId, name);
	}

	private static long insertProduct(Connection connection, long shopId, String name, String salePrice) throws SQLException {
		return insert(connection, "INSERT INTO product (shop_id, name, sale_price) VALUES (?, ?, ?)",
				shopId, name, new BigDecimal(salePrice));
	}

	private static long insertProductWithBarcode(Connection connection, long shopId, String name, String barcode)
			throws SQLException {
		return insert(connection, "INSERT INTO product (shop_id, name, sale_price, barcode) VALUES (?, ?, ?, ?)",
				shopId, name, new BigDecimal("10.00"), barcode);
	}

	private static long insertCashSession(Connection connection, long shopId, long openedBy) throws SQLException {
		return insert(connection, "INSERT INTO cash_session (shop_id, opened_by, opening_amount) VALUES (?, ?, ?)",
				shopId, openedBy, new BigDecimal("0.00"));
	}

	private static long insertCashSale(Connection connection, long shopId, long soldBy, String total) throws SQLException {
		return insert(connection,
				"INSERT INTO sale (shop_id, sold_by, payment_type, payment_method, total) VALUES (?, ?, 'CASH', 'CASH', ?)",
				shopId, soldBy, new BigDecimal(total));
	}

	private static void assertRejected(Connection connection, String sql, Object... params) throws SQLException {
		executeExpectingIntegrityViolation(connection, sql, params);
	}

	private static void assertRejectedUpdate(Connection connection, String sql, Object... params) throws SQLException {
		executeExpectingIntegrityViolation(connection, sql, params);
	}

	private static void executeExpectingIntegrityViolation(Connection connection, String sql, Object... params) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			bind(statement, params);
			try {
				statement.executeUpdate();
			}
			catch (SQLException exception) {
				String sqlState = exception.getSQLState();
				if (sqlState == null || !sqlState.startsWith("23")) {
					throw exception;
				}
				return;
			}
		}
		fail("Expected the statement to be rejected with SQLState 23xxx but it succeeded: " + sql);
	}

	private static void assertAccepted(Connection connection, String sql, Object... params) {
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			bind(statement, params);
			statement.executeUpdate();
		}
		catch (SQLException exception) {
			fail("Expected the statement to succeed but it failed: " + exception.getMessage());
		}
	}

	private static void bind(PreparedStatement statement, Object... params) throws SQLException {
		for (int index = 0; index < params.length; index++) {
			if (params[index] == null) {
				statement.setNull(index + 1, Types.OTHER);
			}
			else {
				statement.setObject(index + 1, params[index]);
			}
		}
	}

}
