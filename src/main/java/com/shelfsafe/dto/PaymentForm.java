package com.shelfsafe.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

public record PaymentForm(
		@NotNull(message = "Enter the amount received")
		@DecimalMin(value = "0.01", message = "Amount must be more than 0. If you received nothing, reject the claim")
		@Digits(integer = 14, fraction = 2, message = "Enter an amount with at most 2 decimal places")
		BigDecimal receivedAmount) {
}
