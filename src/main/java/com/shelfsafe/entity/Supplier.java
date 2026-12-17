package com.shelfsafe.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "suppliers")
public class Supplier {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** Set once when the supplier is created. A supplier can never move to another shop. */
	@Column(updatable = false)
	private Long shopId;

	private String name;

	private String phone;

	/** Null means the supplier takes no returns. */
	private Integer returnWindowDays;

	private boolean active = true;

	protected Supplier() {
	}

	public Supplier(Long shopId, String name, String phone, Integer returnWindowDays) {
		this.shopId = shopId;
		update(name, phone, returnWindowDays);
	}

	public void update(String name, String phone, Integer returnWindowDays) {
		this.name = name;
		this.phone = phone;
		this.returnWindowDays = returnWindowDays;
	}

	public void deactivate() {
		this.active = false;
	}

	public void reactivate() {
		this.active = true;
	}

	public Long getId() {
		return id;
	}

	public Long getShopId() {
		return shopId;
	}

	public String getName() {
		return name;
	}

	public String getPhone() {
		return phone;
	}

	public Integer getReturnWindowDays() {
		return returnWindowDays;
	}

	public boolean isActive() {
		return active;
	}

}
