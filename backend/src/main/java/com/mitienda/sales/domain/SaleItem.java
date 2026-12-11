package com.mitienda.sales.domain;

import java.math.BigDecimal;

import com.mitienda.catalog.domain.Product;
import com.mitienda.shop.domain.Shop;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Sale line item; product name and prices are snapshots taken at sale time.
 */
@Entity
@Table(name = "sale_item")
public class SaleItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "sale_id", nullable = false)
	private Sale sale;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "shop_id", nullable = false)
	private Shop shop;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "product_id", nullable = false)
	private Product product;

	@Column(name = "product_name", nullable = false)
	private String productName;

	@Column(name = "unit_price", nullable = false)
	private BigDecimal unitPrice;

	@Column(nullable = false)
	private BigDecimal quantity;

	@Column(nullable = false)
	private BigDecimal subtotal;

	protected SaleItem() {
	}

	public SaleItem(Shop shop, Product product, String productName, BigDecimal unitPrice, BigDecimal quantity,
			BigDecimal subtotal) {
		this.shop = shop;
		this.product = product;
		this.productName = productName;
		this.unitPrice = unitPrice;
		this.quantity = quantity;
		this.subtotal = subtotal;
	}

	void setSale(Sale sale) {
		this.sale = sale;
	}

	public Long getId() {
		return id;
	}

	public Sale getSale() {
		return sale;
	}

	public Shop getShop() {
		return shop;
	}

	public Product getProduct() {
		return product;
	}

	public String getProductName() {
		return productName;
	}

	public BigDecimal getUnitPrice() {
		return unitPrice;
	}

	public BigDecimal getQuantity() {
		return quantity;
	}

	public BigDecimal getSubtotal() {
		return subtotal;
	}

}
