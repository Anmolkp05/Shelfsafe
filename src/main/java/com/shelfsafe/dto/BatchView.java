package com.shelfsafe.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.shelfsafe.entity.BatchStatus;
import com.shelfsafe.entity.StockBatch;

/** What the pages may show about a batch. */
public record BatchView(Long id, String productName, Long supplierId, String supplierName, int quantity,
		BigDecimal unitCost, BigDecimal totalCost, LocalDate expiryDate, LocalDate returnDeadline,
		List<BatchStatus> statuses, boolean expired, boolean disposed, boolean claimable, Long version) {

	public static BatchView of(StockBatch batch, LocalDate today) {
		return new BatchView(batch.getId(), batch.getProductName(), batch.getSupplier().getId(),
				batch.getSupplier().getName(), batch.getQuantity(), batch.getUnitCost(), batch.totalCost(),
				batch.getExpiryDate(), batch.returnDeadline(), batch.statuses(today), batch.isExpired(today),
				batch.isDisposed(), batch.isClaimable(today), batch.getVersion());
	}

	public boolean returnDue() {
		return statuses.contains(BatchStatus.RETURN_DUE);
	}

	public String unitCostText() {
		return Rupees.format(unitCost);
	}

	public String totalCostText() {
		return Rupees.format(totalCost);
	}

}
