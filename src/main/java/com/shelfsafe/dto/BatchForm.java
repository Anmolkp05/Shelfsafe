package com.shelfsafe.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

/** What the user may type. It has no shop ID and no flags, so those cannot be sent from a browser. */
public record BatchForm(
		@NotBlank(message = "Enter the product name")
		@Size(max = 100, message = "Product name can have at most 100 characters")
		String productName,

		@NotNull(message = "Choose a supplier")
		Long supplierId,

		@NotNull(message = "Enter the quantity")
		@Min(value = 0, message = "Quantity cannot be less than 0")
		@Max(value = 1_000_000, message = "Quantity cannot be more than 10,00,000")
		Integer quantity,

		@NotNull(message = "Enter the cost of one item")
		@DecimalMin(value = "0.01", message = "Cost must be more than 0")
		@Digits(integer = 8, fraction = 2, message = "Enter a cost with at most 2 decimal places")
		BigDecimal unitCost,

		@NotNull(message = "Enter the expiry date")
		@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
		LocalDate expiryDate,

		Long version) {

	public static BatchForm empty() {
		return new BatchForm("", null, null, null, null, null);
	}

	public static BatchForm of(BatchView batch) {
		return new BatchForm(batch.productName(), batch.supplierId(), batch.quantity(), batch.unitCost(),
				batch.expiryDate(), batch.version());
	}

}
