package com.mitienda.sales.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.mitienda.auth.domain.AppUser;
import com.mitienda.shop.domain.Shop;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/**
 * Sale with its line items; totals and names are snapshots taken at sale time.
 */
@Entity
@Table(name = "sale")
public class Sale {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "shop_id", nullable = false)
	private Shop shop;

	@Column(name = "customer_id")
	private Long customerId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "sold_by", nullable = false)
	private AppUser soldBy;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "cash_session_id")
	private CashSession cashSession;

	@Enumerated(EnumType.STRING)
	@Column(name = "payment_type", nullable = false)
	private PaymentType paymentType;

	@Enumerated(EnumType.STRING)
	@Column(name = "payment_method")
	private PaymentMethod paymentMethod;

	@Column(nullable = false)
	private BigDecimal total;

	@Column
	private String note;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@OneToMany(mappedBy = "sale", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<SaleItem> items = new ArrayList<>();

	protected Sale() {
	}

	public Sale(Shop shop, AppUser soldBy, CashSession cashSession, PaymentType paymentType,
			PaymentMethod paymentMethod, String note, Instant createdAt) {
		this.shop = shop;
		this.soldBy = soldBy;
		this.cashSession = cashSession;
		this.paymentType = paymentType;
		this.paymentMethod = paymentMethod;
		this.note = note;
		this.createdAt = createdAt;
	}

	/**
	 * Links a line item to this sale.
	 * @param item the item to add
	 */
	public void addItem(SaleItem item) {
		item.setSale(this);
		items.add(item);
	}

	public Long getId() {
		return id;
	}

	public Shop getShop() {
		return shop;
	}

	public Long getCustomerId() {
		return customerId;
	}

	public void setCustomerId(Long customerId) {
		this.customerId = customerId;
	}

	public AppUser getSoldBy() {
		return soldBy;
	}

	public CashSession getCashSession() {
		return cashSession;
	}

	public PaymentType getPaymentType() {
		return paymentType;
	}

	public PaymentMethod getPaymentMethod() {
		return paymentMethod;
	}

	public BigDecimal getTotal() {
		return total;
	}

	public void setTotal(BigDecimal total) {
		this.total = total;
	}

	public String getNote() {
		return note;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public List<SaleItem> getItems() {
		return items;
	}

}
