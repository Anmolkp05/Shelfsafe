package com.shelfsafe.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ClaimForm(
		@NotNull(message = "Enter the quantity to return")
		@Min(value = 1, message = "Return at least 1")
		Integer quantity,

		@Size(max = 255, message = "Note can have at most 255 characters")
		String note) {
}
