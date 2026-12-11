package com.mitienda.credit.domain;

import java.math.BigDecimal;
import java.time.Instant;

import com.mitienda.auth.domain.AppUser;
import com.mitienda.sales.domain.PaymentMethod;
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
 * Signed credit ledger entry for a customer; CHARGE is positive and PAYMENT is
 * negative.
 */
@Entity
@Table(name = "credit_movement")
public class CreditMovement {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "shop_id", nullable = false)
	private Shop shop;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "customer_id", nullable = false)
	private Customer customer;

	@Enumerated(EnumType.STRING)
	@Column(name = "movement_type", nullable = false)
	private CreditMovementType movementType;

	@Column(nullable = false)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(name = "payment_method")
	private PaymentMethod paymentMethod;

	@Column(name = "sale_id")
	private Long saleId;

	@Column
	private String note;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "created_by", nullable = false)
	private AppUser createdBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected CreditMovement() {
	}

	public CreditMovement(Shop shop, Customer customer, CreditMovementType movementType, BigDecimal amount,
			PaymentMethod paymentMethod, Long saleId, String note, AppUser createdBy, Instant createdAt) {
		this.shop = shop;
		this.customer = customer;
		this.movementType = movementType;
		this.amount = amount;
		this.paymentMethod = paymentMethod;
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

	public Customer getCustomer() {
		return customer;
	}

	public CreditMovementType getMovementType() {
		return movementType;
	}

	public BigDecimal getAmount() {
		return amount;
	}

	public PaymentMethod getPaymentMethod() {
		return paymentMethod;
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
