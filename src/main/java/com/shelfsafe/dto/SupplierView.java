package com.shelfsafe.dto;

import com.shelfsafe.entity.Supplier;

/** What the pages may show about a supplier. */
public record SupplierView(Long id, String name, String phone, Integer returnWindowDays, boolean active) {

	public static SupplierView of(Supplier supplier) {
		return new SupplierView(supplier.getId(), supplier.getName(), supplier.getPhone(),
				supplier.getReturnWindowDays(), supplier.isActive());
	}

	public String returnWindowText() {
		if (returnWindowDays == null) {
			return "No returns";
		}
		return switch (returnWindowDays) {
			case 0 -> "Until the expiry date";
			case 1 -> "1 day before expiry";
			default -> returnWindowDays + " days before expiry";
		};
	}

}
