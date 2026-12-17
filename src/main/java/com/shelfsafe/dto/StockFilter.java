package com.shelfsafe.dto;

import com.shelfsafe.entity.BatchStatus;

/** The choices in the stock list's Status filter. "In stock" covers several statuses; each other choice is one. */
public enum StockFilter {

	IN_STOCK("In stock", null),
	EXPIRED(BatchStatus.EXPIRED),
	RETURN_DUE(BatchStatus.RETURN_DUE),
	RETURN_MISSED(BatchStatus.RETURN_MISSED),
	NEAR_EXPIRY(BatchStatus.NEAR_EXPIRY),
	OK(BatchStatus.OK),
	NONE_LEFT(BatchStatus.NONE_LEFT),
	DISPOSED(BatchStatus.DISPOSED);

	private final String label;

	private final BatchStatus status;

	StockFilter(BatchStatus status) {
		this(status.getLabel(), status);
	}

	StockFilter(String label, BatchStatus status) {
		this.label = label;
		this.status = status;
	}

	public boolean matches(BatchView batch) {
		return status == null ? batch.quantity() > 0 : batch.statuses().contains(status);
	}

	public String getLabel() {
		return label;
	}

}
