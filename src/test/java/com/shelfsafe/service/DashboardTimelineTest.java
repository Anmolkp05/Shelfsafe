package com.shelfsafe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.shelfsafe.dto.BatchForm;
import com.shelfsafe.dto.ClaimForm;
import com.shelfsafe.dto.TimelinePart;
import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.support.TwoShopTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/** Today is 1 January 2027. */
class DashboardTimelineTest extends TwoShopTest {

	@Autowired
	DashboardService dashboardService;

	@Autowired
	StockBatchService batchService;

	@Autowired
	ReturnClaimService claimService;

	long noReturns;

	long sixtyDays;

	@BeforeEach
	void createSuppliers() {
		noReturns = insertSupplier(asha, "No returns", null);
		sixtyDays = insertSupplier(asha, "Sixty days", 60);
	}

	/** The first and last day of each group, for stock that can be returned and stock that cannot. */
	@ParameterizedTest
	@CsvSource({ "0, 0", "7, 0", "8, 1", "14, 1", "15, 2", "21, 2", "22, 3", "30, 3" })
	void firstAndLastDaysFallInTheRightGroup(int day, int group) {
		add(asha, noReturns, "Expires", "10", day);
		add(asha, sixtyDays, "Return by", "10", day + 60);

		List<List<String>> products = products(asha);

		assertThat(products.get(group)).containsExactly("Expires", "Return by");
		assertThat(products.stream().mapToInt(List::size).sum()).isEqualTo(2);
	}

	@Test
	void yesterdayAndDay31AreInNoGroup() {
		add(asha, noReturns, "Expired yesterday", "10", -1);
		add(asha, noReturns, "Expires on day 31", "10", 31);
		add(asha, sixtyDays, "Return by day 31", "10", 91);

		assertThat(products(asha)).containsOnly(List.of());
	}

	@Test
	void groupsShowTheirFirstAndLastDates() {
		assertThat(timeline(asha)).extracting(TimelinePart::from).containsExactly(LocalDate.of(2027, 1, 1),
				LocalDate.of(2027, 1, 9), LocalDate.of(2027, 1, 16), LocalDate.of(2027, 1, 23));
		assertThat(timeline(asha)).extracting(TimelinePart::to).containsExactly(LocalDate.of(2027, 1, 8),
				LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 22), LocalDate.of(2027, 1, 31));
	}

	@Test
	void batchWithTwoDeadlinesIn30DaysIsCountedOnceOnTheFirst() {
		long tenDays = insertSupplier(asha, "Ten days", 10);
		add(asha, tenDays, "Butter", "50", 28); // return by day 18, expires on day 28

		assertThat(products(asha)).containsExactly(List.of(), List.of(), List.of("Butter"), List.of());
		assertThat(dashboardService.get(asha.getShopId()).timelineTotal()).isEqualByComparingTo("50");
	}

	@Test
	void returnDeadlineIsUsedUntilItPassesAndThenTheExpiryDate() {
		add(asha, sixtyDays, "Return in 20 days", "10", 80); // no warning yet, but it has a deadline this month
		add(asha, sixtyDays, "Return due", "10", 65); // due on day 5, long before it is near expiry
		add(asha, sixtyDays, "Return missed", "10", 25); // expires on day 25
		add(asha, sixtyDays, "Missed, expires later", "10", 50);

		assertThat(products(asha)).containsExactly(List.of("Return due"), List.of(), List.of("Return in 20 days"),
				List.of("Return missed"));
		assertThat(dashboardService.get(asha.getShopId()).needsAction())
				.extracting(item -> item.batch().productName())
				.containsExactly("Return due", "Return missed", "Missed, expires later");
	}

	@Test
	void amountsAndBarsAddUp() {
		add(asha, noReturns, "Bread", "60", 2);
		add(asha, noReturns, "Butter", "40.50", 5);
		add(asha, noReturns, "Juice", "100.50", 10);

		List<TimelinePart> timeline = timeline(asha);

		assertThat(timeline).extracting(TimelinePart::value).usingElementComparator(BigDecimal::compareTo)
				.containsExactly(new BigDecimal("100.50"), new BigDecimal("100.50"), BigDecimal.ZERO, BigDecimal.ZERO);
		assertThat(timeline).extracting(TimelinePart::percentOfTotal).containsExactly(50, 50, 0, 0);
		assertThat(timeline).extracting(TimelinePart::footText).containsExactly("2 batches", "1 batch", "Nothing due", "Nothing due");
		assertThat(dashboardService.get(asha.getShopId()).timelineTotal()).isEqualByComparingTo("201");
	}

	@Test
	void fullyClaimedStockAndOtherShopsStockAreLeftOut() {
		long claimed = add(asha, sixtyDays, "Claimed", "10", 63);
		claimService.create(asha.getShopId(), claimed, new ClaimForm(1, null));
		add(ravi, insertSupplier(ravi, "Ravi Biscuits", null), "Cake", "99", 3);

		assertThat(products(asha)).containsOnly(List.of());
		assertThat(products(ravi).getFirst()).containsExactly("Cake");
	}

	private long add(LoggedInUser owner, long supplier, String product, String cost, int daysLeft) {
		batchService.create(owner.getShopId(),
				new BatchForm(product, supplier, 1, new BigDecimal(cost), TODAY.plusDays(daysLeft), null));
		return jdbc.queryForObject("SELECT MAX(id) FROM stock_batches", Long.class);
	}

	private List<TimelinePart> timeline(LoggedInUser owner) {
		return dashboardService.get(owner.getShopId()).timeline();
	}

	private List<List<String>> products(LoggedInUser owner) {
		return timeline(owner).stream()
				.map(part -> part.items().stream().map(item -> item.batch().productName()).toList()).toList();
	}

}
