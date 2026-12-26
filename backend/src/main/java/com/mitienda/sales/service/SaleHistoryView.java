package com.mitienda.sales.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Read model of a sale in the sales history API.
 */
public record SaleHistoryView(long id, BigDecimal total, String paymentType, String paymentMethod,
		Long cashSessionId, Long customerId, String customerName, String soldByFullName, String note,
		Instant createdAt, List<ItemView> items) {

	/**
	 * Read model of a sale line item in the sales history API.
	 */
	public record ItemView(long productId, String productName, BigDecimal unitPrice, BigDecimal quantity,
			BigDecimal subtotal) {
	}

}
