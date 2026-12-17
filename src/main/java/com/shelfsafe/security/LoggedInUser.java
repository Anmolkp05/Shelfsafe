package com.shelfsafe.security;

import java.util.List;

import com.shelfsafe.entity.User;

/** The person who is logged in. Their shop ID always comes from here, never from a URL or form. */
public class LoggedInUser extends org.springframework.security.core.userdetails.User {

	private final Long shopId;

	private final String shopName;

	private final String fullName;

	public LoggedInUser(User user) {
		super(user.getEmail(), user.getPasswordHash(), List.of());
		this.shopId = user.getShop().getId();
		this.shopName = user.getShop().getName();
		this.fullName = user.getFullName();
	}

	public Long getShopId() {
		return shopId;
	}

	public String getShopName() {
		return shopName;
	}

	public String getFullName() {
		return fullName;
	}

}
