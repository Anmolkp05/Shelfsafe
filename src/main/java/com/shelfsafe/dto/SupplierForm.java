package com.shelfsafe.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** What the user may type. It has no shop ID, so a shop ID sent with the form is ignored. */
public record SupplierForm(
		@NotBlank(message = "Enter the supplier name")
		@Size(max = 100, message = "Name can have at most 100 characters")
		String name,

		@Pattern(regexp = "|[0-9+ -]{10,15}", message = "Enter a valid phone number, or leave it empty")
		String phone,

		@Min(value = 0, message = "Days cannot be less than 0")
		@Max(value = 365, message = "Days cannot be more than 365")
		Integer returnWindowDays) {

	public static SupplierForm empty() {
		return new SupplierForm("", "", null);
	}

	public static SupplierForm of(SupplierView supplier) {
		return new SupplierForm(supplier.name(), supplier.phone(), supplier.returnWindowDays());
	}

}
