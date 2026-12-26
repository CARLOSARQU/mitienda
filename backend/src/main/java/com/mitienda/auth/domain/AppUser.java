package com.mitienda.auth.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Application user. The phone number is the login identifier.
 */
@Entity
@Table(name = "app_user")
public class AppUser {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true)
	private String phone;

	@Column
	private String email;

	@Column(name = "full_name", nullable = false)
	private String fullName;

	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Column(name = "is_superadmin", nullable = false)
	private boolean superadmin;

	@Column(nullable = false)
	private boolean active;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected AppUser() {
	}

	/**
	 * Creates a new active, non-superadmin user.
	 * @param phone the normalized phone number
	 * @param email the email address, or {@code null}
	 * @param fullName the user's full name
	 * @param passwordHash the encoded password
	 */
	public AppUser(String phone, String email, String fullName, String passwordHash) {
		Instant now = Instant.now();
		this.phone = phone;
		this.email = email;
		this.fullName = fullName;
		this.passwordHash = passwordHash;
		this.superadmin = false;
		this.active = true;
		this.createdAt = now;
		this.updatedAt = now;
	}

	public Long getId() {
		return id;
	}

	public String getPhone() {
		return phone;
	}

	public String getEmail() {
		return email;
	}

	public String getFullName() {
		return fullName;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public boolean isSuperadmin() {
		return superadmin;
	}

	public boolean isActive() {
		return active;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	/**
	 * Replaces the user's password hash and records the modification time.
	 * @param passwordHash the encoded password
	 */
	public void updatePassword(String passwordHash) {
		this.passwordHash = passwordHash;
		this.updatedAt = Instant.now();
	}

}
