package com.mitienda.sales.domain;

import java.math.BigDecimal;
import java.time.Instant;

import com.mitienda.auth.domain.AppUser;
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
 * Cash drawer session; at most one open session per shop.
 */
@Entity
@Table(name = "cash_session")
public class CashSession {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "shop_id", nullable = false)
	private Shop shop;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "opened_by", nullable = false)
	private AppUser openedBy;

	@Column(name = "opened_at", nullable = false)
	private Instant openedAt;

	@Column(name = "opening_amount", nullable = false)
	private BigDecimal openingAmount;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "closed_by")
	private AppUser closedBy;

	@Column(name = "closed_at")
	private Instant closedAt;

	@Column(name = "counted_amount")
	private BigDecimal countedAmount;

	@Column(name = "expected_amount")
	private BigDecimal expectedAmount;

	@Column
	private BigDecimal difference;

	protected CashSession() {
	}

	public CashSession(Shop shop, AppUser openedBy, BigDecimal openingAmount) {
		this.shop = shop;
		this.openedBy = openedBy;
		this.openingAmount = openingAmount;
		this.openedAt = Instant.now();
	}

	/**
	 * Records the closing count and the computed drawer totals.
	 * @param closedBy the user closing the session
	 * @param closedAt when the session was closed
	 * @param countedAmount the physical cash counted
	 * @param expectedAmount the opening amount plus cash sales
	 * @param difference the counted amount minus the expected amount
	 */
	public void close(AppUser closedBy, Instant closedAt, BigDecimal countedAmount, BigDecimal expectedAmount,
			BigDecimal difference) {
		this.closedBy = closedBy;
		this.closedAt = closedAt;
		this.countedAmount = countedAmount;
		this.expectedAmount = expectedAmount;
		this.difference = difference;
	}

	public Long getId() {
		return id;
	}

	public Shop getShop() {
		return shop;
	}

	public AppUser getOpenedBy() {
		return openedBy;
	}

	public Instant getOpenedAt() {
		return openedAt;
	}

	public BigDecimal getOpeningAmount() {
		return openingAmount;
	}

	public AppUser getClosedBy() {
		return closedBy;
	}

	public Instant getClosedAt() {
		return closedAt;
	}

	public BigDecimal getCountedAmount() {
		return countedAmount;
	}

	public BigDecimal getExpectedAmount() {
		return expectedAmount;
	}

	public BigDecimal getDifference() {
		return difference;
	}

}
