package com.shelfsafe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.shelfsafe.dto.ClaimForm;
import com.shelfsafe.dto.PaymentForm;
import com.shelfsafe.support.TwoShopTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

/** Sends real requests from several threads at once to MySQL. Repeated, because timing differs each time. */
class ReturnClaimSameMomentTest extends TwoShopTest {

	@Autowired
	ReturnClaimService claimService;

	long batch;

	@BeforeEach
	void createBatchOfTen() {
		long supplier = insertSupplier(asha, "Asha Dairy", 10);
		jdbc.update("INSERT INTO stock_batches (shop_id, supplier_id, product_name, quantity, unit_cost, expiry_date) "
				+ "VALUES (?, ?, 'Milk', 10, 45.50, ?)", asha.getShopId(), supplier, TODAY.plusDays(60));
		batch = jdbc.queryForObject("SELECT id FROM stock_batches", Long.class);
	}

	@RepeatedTest(5)
	void twoLargeClaimsCannotBothSucceed() throws Exception {
		Runnable claimSeven = () -> claimService.create(asha.getShopId(), batch, new ClaimForm(7, null));

		assertThat(runTogether(List.of(claimSeven, claimSeven))).isEqualTo(1);

		assertThat(quantityLeft()).isEqualTo(3);
		assertThat(quantityClaimed()).isEqualTo(7);
	}

	@RepeatedTest(5)
	void eightClaimsOfTwoUseExactlyTheStockThereIs() throws Exception {
		Runnable claimTwo = () -> claimService.create(asha.getShopId(), batch, new ClaimForm(2, null));

		assertThat(runTogether(Collections.nCopies(8, claimTwo))).isEqualTo(5);

		assertThat(quantityLeft()).isZero();
		assertThat(quantityClaimed()).isEqualTo(10);
	}

	@RepeatedTest(5)
	void payingAndRejectingTogetherGivesOnlyOneResult() throws Exception {
		claimService.create(asha.getShopId(), batch, new ClaimForm(4, null));
		long claim = jdbc.queryForObject("SELECT id FROM return_claims", Long.class);

		assertThat(runTogether(List.of(
				() -> claimService.pay(asha.getShopId(), claim, new PaymentForm(new BigDecimal("100"))),
				() -> claimService.reject(asha.getShopId(), claim),
				() -> claimService.reject(asha.getShopId(), claim)))).isEqualTo(1);

		Map<String, Object> row = jdbc.queryForMap("SELECT * FROM return_claims");
		assertThat(quantityLeft()).isEqualTo(row.get("status").equals("PAID") ? 6 : 10);
	}

	/** Returns how many succeeded. The others must fail with a message for the user, not with a crash. */
	private static int runTogether(List<Runnable> actions) throws Exception {
		CountDownLatch start = new CountDownLatch(1);
		int succeeded = 0;
		try (var threads = Executors.newFixedThreadPool(actions.size())) {
			List<Future<Boolean>> results = new ArrayList<>();
			for (Runnable action : actions) {
				results.add(threads.submit(() -> {
					start.await();
					try {
						action.run();
						return true;
					}
					catch (RuleBrokenException ex) {
						return false;
					}
				}));
			}
			start.countDown();
			for (Future<Boolean> result : results) {
				if (result.get(30, TimeUnit.SECONDS)) {
					succeeded++;
				}
			}
		}
		return succeeded;
	}

	private int quantityLeft() {
		return jdbc.queryForObject("SELECT quantity FROM stock_batches", Integer.class);
	}

	private int quantityClaimed() {
		return jdbc.queryForObject("SELECT SUM(quantity) FROM return_claims", Integer.class);
	}

}
