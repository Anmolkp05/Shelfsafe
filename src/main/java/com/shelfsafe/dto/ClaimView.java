package com.shelfsafe.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.shelfsafe.entity.ClaimStatus;
import com.shelfsafe.entity.ReturnClaim;

/** What the pages may show about a claim. */
public record ClaimView(Long id, String productName, String supplierName, int quantity, BigDecimal claimAmount,
		BigDecimal receivedAmount, ClaimStatus status, LocalDate claimDate, LocalDate settledDate, String note) {

	public static ClaimView of(ReturnClaim claim) {
		return new ClaimView(claim.getId(), claim.getBatch().getProductName(),
				claim.getBatch().getSupplier().getName(), claim.getQuantity(), claim.getClaimAmount(),
				claim.getReceivedAmount(), claim.getStatus(), claim.getClaimDate(), claim.getSettledDate(),
				claim.getNote());
	}

	public boolean pending() {
		return status == ClaimStatus.PENDING;
	}

	public String claimAmountText() {
		return Rupees.format(claimAmount);
	}

	public String receivedAmountText() {
		return receivedAmount == null ? "-" : Rupees.format(receivedAmount);
	}

}
