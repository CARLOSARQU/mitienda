package com.mitienda.catalog.domain;

import java.math.BigDecimal;
import java.time.Instant;

import com.mitienda.auth.domain.AppUser;
import com.mitienda.shop.domain.Shop;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Signed stock ledger entry for a product.
 */
@Entity
@Table(name = "stock_movement")
public class StockMovement {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "shop_id", nullable = false)
	private Shop shop;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "product_id", nullable = false)
	private Product product;

	@Column(nullable = false)
	private BigDecimal quantity;

	@Enumerated(EnumType.STRING)
	@Column(name = "movement_type", nullable = false)
	private MovementType movementType;

	@Column(name = "sale_id")
	private Long saleId;

	@Column
	private String note;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "created_by", nullable = false)
	private AppUser createdBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected StockMovement() {
	}

	public StockMovement(Shop shop, Product product, BigDecimal quantity, MovementType movementType, Long saleId,
			String note, AppUser createdBy, Instant createdAt) {
		this.shop = shop;
		this.product = product;
		this.quantity = quantity;
		this.movementType = movementType;
		this.saleId = saleId;
		this.note = note;
		this.createdBy = createdBy;
		this.createdAt = createdAt;
	}

	public Long getId() {
		return id;
	}

	public Shop getShop() {
		return shop;
	}

	public Product getProduct() {
		return product;
	}

	public BigDecimal getQuantity() {
		return quantity;
	}

	public MovementType getMovementType() {
		return movementType;
	}

	public Long getSaleId() {
		return saleId;
	}

	public String getNote() {
		return note;
	}

	public AppUser getCreatedBy() {
		return createdBy;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
