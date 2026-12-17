package com.shelfsafe.entity;

import java.util.Locale;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "shop_id")
	private Shop shop;

	private String fullName;

	private String email;

	private String passwordHash;

	protected User() {
	}

	public User(Shop shop, String fullName, String email, String passwordHash) {
		this.shop = shop;
		this.fullName = fullName;
		this.email = normalizeEmail(email);
		this.passwordHash = passwordHash;
	}

	/** Registration and login both use this, so "Asha@Shop.in" and "asha@shop.in" are the same account. */
	public static String normalizeEmail(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

	public Long getId() {
		return id;
	}

	public Shop getShop() {
		return shop;
	}

	public String getFullName() {
		return fullName;
	}

	public String getEmail() {
		return email;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

}
