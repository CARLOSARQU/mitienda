package com.mitienda.bottles.domain;

import java.math.BigDecimal;
import java.time.Instant;

import com.mitienda.auth.domain.AppUser;
import com.mitienda.credit.domain.Customer;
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
 * Signed bottle deposit ledger entry for a customer; OUT is positive and
 * RETURNED is negative.
 */
@Entity
@Table(name = "bottle_movement")
public class BottleMovement {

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
	private BottleMovementType movementType;

	@Column(name = "bottle_qty", nullable = false)
	private Integer bottleQty;

	@Column(name = "deposit_amount", nullable = false)
	private BigDecimal depositAmount;

	@Column
	private String note;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "created_by", nullable = false)
	private AppUser createdBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected BottleMovement() {
	}

	public BottleMovement(Shop shop, Customer customer, BottleMovementType movementType, Integer bottleQty,
			BigDecimal depositAmount, String note, AppUser createdBy, Instant createdAt) {
		this.shop = shop;
		this.customer = customer;
		this.movementType = movementType;
		this.bottleQty = bottleQty;
		this.depositAmount = depositAmount;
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

	public BottleMovementType getMovementType() {
		return movementType;
	}

	public Integer getBottleQty() {
		return bottleQty;
	}

	public BigDecimal getDepositAmount() {
		return depositAmount;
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
