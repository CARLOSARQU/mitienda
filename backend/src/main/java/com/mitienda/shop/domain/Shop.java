package com.mitienda.shop.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Physical shop managed by the application.
 */
@Entity
@Table(name = "shop")
public class Shop {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String name;

	@Column
	private String address;

	@Column
	private String phone;

	@Column(nullable = false)
	private boolean active;

	@Column(name = "uses_cash_drawer", nullable = false)
	private boolean usesCashDrawer;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Shop() {
	}

	/**
	 * Creates a new active shop.
	 * @param name the shop name
	 * @param usesCashDrawer whether the shop uses a cash drawer
	 */
	public Shop(String name, boolean usesCashDrawer) {
		Instant now = Instant.now();
		this.name = name;
		this.usesCashDrawer = usesCashDrawer;
		this.active = true;
		this.createdAt = now;
		this.updatedAt = now;
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getAddress() {
		return address;
	}

	public String getPhone() {
		return phone;
	}

	public boolean isActive() {
		return active;
	}

	public boolean isUsesCashDrawer() {
		return usesCashDrawer;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	/**
	 * Updates the shop configuration.
	 * @param name the shop name
	 * @param address the shop address, or {@code null}
	 * @param phone the normalized phone number, or {@code null}
	 * @param usesCashDrawer the new cash drawer flag, or {@code null} to keep the
	 * current value
	 */
	public void update(String name, String address, String phone, Boolean usesCashDrawer) {
		this.name = name;
		this.address = address;
		this.phone = phone;
		if (usesCashDrawer != null) {
			this.usesCashDrawer = usesCashDrawer;
		}
		this.updatedAt = Instant.now();
	}

}
