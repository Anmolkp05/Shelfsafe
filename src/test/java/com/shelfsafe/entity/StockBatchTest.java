package com.shelfsafe.entity;

import static com.shelfsafe.entity.BatchStatus.DISPOSED;
import static com.shelfsafe.entity.BatchStatus.EXPIRED;
import static com.shelfsafe.entity.BatchStatus.NEAR_EXPIRY;
import static com.shelfsafe.entity.BatchStatus.NONE_LEFT;
import static com.shelfsafe.entity.BatchStatus.OK;
import static com.shelfsafe.entity.BatchStatus.RETURN_DUE;
import static com.shelfsafe.entity.BatchStatus.RETURN_MISSED;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class StockBatchTest {

	private static final LocalDate TODAY = LocalDate.of(2027, 1, 1);

	@Test
	void showsEveryWarningThatApplies() {
		assertThat(batch(60, 5, null).statuses(TODAY)).containsExactly(OK);
		assertThat(batch(30, 5, null).statuses(TODAY)).containsExactly(NEAR_EXPIRY);
		assertThat(batch(47, 5, 45).statuses(TODAY)).containsExactly(RETURN_DUE);
		assertThat(batch(44, 5, 45).statuses(TODAY)).containsExactly(RETURN_MISSED);
		assertThat(batch(12, 5, 10).statuses(TODAY)).containsExactly(RETURN_DUE, NEAR_EXPIRY);
		assertThat(batch(9, 5, 10).statuses(TODAY)).containsExactly(RETURN_MISSED, NEAR_EXPIRY);
		assertThat(batch(-1, 5, 10).statuses(TODAY)).containsExactly(EXPIRED);
	}

	@Test
	void saysNoneLeftInsteadOfAWarningOrOk() {
		for (int daysUntilExpiry : new int[] { 60, 9, -1 }) {
			assertThat(batch(daysUntilExpiry, 0, 10).statuses(TODAY)).containsExactly(NONE_LEFT);
		}
	}

	@Test
	void disposedBatchKeepsItsCost() {
		StockBatch batch = batch(-1, 5, 10);

		batch.dispose(TODAY);

		assertThat(batch.statuses(TODAY)).containsExactly(DISPOSED);
		assertThat(batch.totalCost()).isEqualByComparingTo("52.50");
	}

	private static StockBatch batch(int daysUntilExpiry, int quantity, Integer returnWindowDays) {
		StockBatch batch = new StockBatch(1L);
		batch.update(new Supplier(1L, "Supplier", null, returnWindowDays), "Milk", quantity,
				new BigDecimal("10.50"), TODAY.plusDays(daysUntilExpiry), TODAY);
		return batch;
	}

}
