package com.shelfsafe.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;

import java.lang.reflect.Modifier;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.shelfsafe.job.DailyFlagJob.Result;
import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.support.TwoShopTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Runs the job against shelfsafe_test. The fixed clock from TwoShopTest says it is 1 January 2027 in India. */
@ExtendWith(OutputCaptureExtension.class)
class DailyFlagJobTest extends TwoShopTest {

	@Autowired
	DailyFlagJob job;

	@MockitoSpyBean
	AllShopsBatchRepository batches;

	@Autowired
	ApplicationContext context;

	long ashaSupplier;

	long raviSupplier;

	@BeforeEach
	void createSuppliers() {
		ashaSupplier = insertSupplier(asha, "Asha Dairy", 10);
		raviSupplier = insertSupplier(ravi, "Ravi Biscuits", 45);
	}

	@Test
	void updatesOldFlagsInEveryShop() {
		long due = insertBatch(asha, ashaSupplier, TODAY.plusDays(10), false, false, false);
		long missedSinceToday = insertBatch(asha, ashaSupplier, TODAY.plusDays(9), true, true, false);
		long expiredSinceToday = insertBatch(asha, ashaSupplier, TODAY.minusDays(1), true, false, true);
		long otherShop = insertBatch(ravi, raviSupplier, TODAY.plusDays(44), false, true, false);
		long alreadyRight = insertBatch(ravi, raviSupplier, TODAY.plusDays(90), false, false, false);

		assertThat(job.run()).isEqualTo(new Result(4, 1, 0));

		assertFlags(due, true, true, false);
		assertFlags(missedSinceToday, true, false, true);
		assertFlags(expiredSinceToday, false, false, false);
		assertFlags(otherShop, false, false, true);
		assertFlags(alreadyRight, false, false, false);
	}

	@Test
	void runningTwiceGivesTheSameResult() {
		insertBatch(asha, ashaSupplier, TODAY.plusDays(10), false, false, false);
		insertBatch(ravi, raviSupplier, TODAY.plusDays(44), false, true, false);

		assertThat(job.run()).isEqualTo(new Result(2, 0, 0));
		List<Map<String, Object>> afterFirstRun = allBatches();

		assertThat(job.run()).isEqualTo(new Result(0, 2, 0));
		assertThat(allBatches()).isEqualTo(afterFirstRun);
	}

	@Test
	void skipsDisposedBatches() {
		long disposed = insertBatch(asha, ashaSupplier, TODAY.plusDays(10), false, false, true);
		jdbc.update("UPDATE stock_batches SET disposed_on = ? WHERE id = ?", TODAY, disposed);
		List<Map<String, Object>> before = allBatches();

		assertThat(job.run()).isEqualTo(new Result(0, 0, 0));

		assertThat(allBatches()).isEqualTo(before);
	}

	@Test
	void oneFailureIsLoggedAndTheOthersAreStillUpdated(CapturedOutput output) {
		long first = insertBatch(asha, ashaSupplier, TODAY.plusDays(10), false, false, false);
		long broken = insertBatch(asha, ashaSupplier, TODAY.plusDays(10), false, false, false);
		long last = insertBatch(ravi, raviSupplier, TODAY.plusDays(44), false, false, false);
		doThrow(new IllegalStateException("test failure")).when(batches).findByIdAndDisposedOnIsNull(broken);

		assertThat(job.run()).isEqualTo(new Result(2, 0, 1));

		assertFlags(first, true, true, false);
		assertFlags(broken, false, false, false);
		assertFlags(last, false, false, true);
		assertThat(output).contains("Daily job could not update batch " + broken);
	}

	@Test
	void jobDoesNotRunByItselfInTests() {
		assertThat(context.getBeansOfType(DailyFlagSchedule.class)).isEmpty();
	}

	@Test
	void otherPackagesCannotUseTheAllShopsQuery() {
		for (Class<?> type : List.of(AllShopsBatchRepository.class, DailyFlagJob.class, DailyFlagSchedule.class)) {
			assertThat(Modifier.isPublic(type.getModifiers())).as(type.getSimpleName()).isFalse();
		}
	}

	private long insertBatch(LoggedInUser owner, long supplier, LocalDate expiry, boolean near, boolean due,
			boolean missed) {
		jdbc.update("INSERT INTO stock_batches (shop_id, supplier_id, product_name, quantity, unit_cost, expiry_date, "
				+ "near_expiry, return_due, return_missed) VALUES (?, ?, 'Milk', 5, 10.50, ?, ?, ?, ?)",
				owner.getShopId(), supplier, expiry, near, due, missed);
		return jdbc.queryForObject("SELECT MAX(id) FROM stock_batches", Long.class);
	}

	private List<Map<String, Object>> allBatches() {
		return jdbc.queryForList("SELECT * FROM stock_batches ORDER BY id");
	}

	private void assertFlags(long batch, boolean near, boolean due, boolean missed) {
		assertThat(jdbc.queryForMap("SELECT * FROM stock_batches WHERE id = ?", batch))
				.containsEntry("near_expiry", near)
				.containsEntry("return_due", due)
				.containsEntry("return_missed", missed);
	}

}
