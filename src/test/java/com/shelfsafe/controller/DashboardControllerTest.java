package com.shelfsafe.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import com.shelfsafe.dto.BatchForm;
import com.shelfsafe.dto.ClaimForm;
import com.shelfsafe.dto.PaymentForm;
import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.service.ReturnClaimService;
import com.shelfsafe.service.StockBatchService;
import com.shelfsafe.support.TwoShopTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Every expected total below was worked out by hand. Suppliers have a 10-day return window. */
class DashboardControllerTest extends TwoShopTest {

	@Autowired
	StockBatchService batchService;

	@Autowired
	ReturnClaimService claimService;

	long ashaSupplier;

	long raviSupplier;

	@BeforeEach
	void createSuppliers() {
		ashaSupplier = insertSupplier(asha, "Asha Dairy", 10);
		raviSupplier = insertSupplier(ravi, "Ravi Biscuits", 10);
	}

	/**
	 * At risk:   Butter 4 left x 50 = 200, Bread 8 x 25 = 200, pending claim 2 x 50 = 100. Total 500.
	 * Recovered: 180 from the paid claim.
	 * Lost:      Milk 10 x 20 = 200, Curd 5 x 30 = 150, unpaid part 200 - 180 = 20. Total 370.
	 * Rice (1,200) is OK, so it is in no total.
	 */
	@Test
	void totalsMatchTheNumbersWorkedOutByHand() throws Exception {
		addExampleStock(asha, ashaSupplier);

		assertTotals(asha, "₹500.00", "₹180.00", "₹370.00");
		assertThat(page(asha)).contains("Stock ₹400.00 + pending claims ₹100.00",
				"Expired stock ₹350.00 + unpaid part of claims ₹20.00");
	}

	@Test
	void anotherShopsMoneyAndStockAreNotIncluded() throws Exception {
		addExampleStock(asha, ashaSupplier);
		long cake = add(ravi, raviSupplier, "Cake", 10, "1000", 12); // due and near expiry
		add(ravi, raviSupplier, "Old cake", 1, "77", -1);
		claim(ravi, cake, 1);
		pay(ravi, cake, "999");

		assertTotals(asha, "₹500.00", "₹180.00", "₹370.00");
		assertTotals(ravi, "₹9,000.00", "₹999.00", "₹78.00"); // 9 x 1000; 77 + 1 unpaid
		assertThat(page(asha)).contains("Butter").doesNotContain("Cake", "Ravi Biscuits", "/batches/" + cake + "/");
		assertThat(page(ravi)).contains("Cake").doesNotContain("Butter", "Asha Dairy");
	}

	@Test
	void batchWithTwoWarningsIsCountedAndListedOnce() throws Exception {
		add(asha, ashaSupplier, "Butter", 10, "50", 12);

		assertTotals(asha, "₹500.00", "₹0.00", "₹0.00");
		assertThat(needsAction(page(asha))).contains(">Return due · Near expiry<").containsOnlyOnce(">Butter</span>");
	}

	@Test
	void stockMovesFromAtRiskToLostTheDayAfterExpiry() throws Exception {
		add(asha, ashaSupplier, "Expires today", 1, "100", 0);
		assertTotals(asha, "₹100.00", "₹0.00", "₹0.00");

		long yesterday = add(asha, ashaSupplier, "Expired yesterday", 1, "7", -1);
		assertTotals(asha, "₹100.00", "₹0.00", "₹7.00");

		// An old label left over before the 6 AM job must not count the batch in both totals.
		jdbc.update("UPDATE stock_batches SET near_expiry = TRUE WHERE id = ?", yesterday);
		assertTotals(asha, "₹100.00", "₹0.00", "₹7.00");
	}

	@Test
	void eachClaimStatusMovesTheMoney() throws Exception {
		long batch = add(asha, ashaSupplier, "Butter", 3, "33.33", 12);
		assertTotals(asha, "₹99.99", "₹0.00", "₹0.00");

		claim(asha, batch, 3); // pending: still at risk
		assertTotals(asha, "₹99.99", "₹0.00", "₹0.00");

		claimService.reject(asha.getShopId(), lastClaim()); // back on the shelf
		assertTotals(asha, "₹99.99", "₹0.00", "₹0.00");

		claim(asha, batch, 3);
		claimService.pay(asha.getShopId(), lastClaim(), new PaymentForm(new BigDecimal("50.50")));
		assertTotals(asha, "₹0.00", "₹50.50", "₹49.49"); // 99.99 - 50.50
	}

	@Test
	void claimRejectedAfterDisposalIsLost() throws Exception {
		long batch = add(asha, ashaSupplier, "Butter", 10, "50", 12);
		claim(asha, batch, 4);
		jdbc.update("UPDATE stock_batches SET expiry_date = ? WHERE id = ?", TODAY.minusDays(1), batch);
		batchService.dispose(asha.getShopId(), batch);
		assertTotals(asha, "₹200.00", "₹0.00", "₹300.00");

		claimService.reject(asha.getShopId(), lastClaim());

		assertTotals(asha, "₹0.00", "₹0.00", "₹500.00");
	}

	@Test
	void needsActionShowsNearestDeadlineFirstWithTheRightLink() throws Exception {
		long tomorrow = add(asha, ashaSupplier, "Return by tomorrow", 1, "10", 11);
		long fiveDays = add(asha, ashaSupplier, "Expires in five days", 1, "10", 5); // return missed
		long today = add(asha, ashaSupplier, "Return by today", 1, "10", 10);
		long notDueYet = add(asha, ashaSupplier, "Near expiry only", 1, "10", 28); // return by day 18
		add(asha, ashaSupplier, "Fine", 1, "10", 90);
		add(asha, ashaSupplier, "Expired", 1, "10", -1);

		String page = needsAction(page(asha));

		assertThat(page).containsSubsequence(
				">Return by today</span>", "Last day", "Return by 1 Jan", "/batches/" + today + "/claims/new",
				">Return by tomorrow</span>", "1 day left", "Return by 2 Jan", "/batches/" + tomorrow + "/claims/new",
				">Expires in five days</span>", "5 days left", "Expires 6 Jan", "/batches/" + fiveDays + "/edit",
				">Near expiry only</span>", "18 days left", "Return by 19 Jan", "/batches/" + notDueYet + "/claims/new");
		assertThat(page).contains("5 batches").doesNotContain(">Fine</span>");
		assertThat(page).containsSubsequence(">Expired</span>", "Expired yesterday", ">Return by today</span>");
	}

	@Test
	void expiredStockNeedsActionOldestFirstUntilItIsDisposed() throws Exception {
		long milk = add(asha, ashaSupplier, "Milk", 10, "20", -1);
		long curd = add(asha, ashaSupplier, "Curd", 5, "30", -7);
		assertThat(page(asha)).contains("2 batches").containsSubsequence(
				">Curd</span>", "Expired 7 days ago", "/batches/" + curd + "/dispose", "Mark as disposed",
				">Milk</span>", "Expired yesterday", "/batches/" + milk + "/dispose", "Mark as disposed");

		mvc.perform(post("/batches/{id}/dispose", curd).param("from", "dashboard").with(user(asha)).with(csrf()))
				.andExpect(redirectedUrl("/dashboard"))
				.andExpect(flash().attribute("message", "Batch marked as disposed."));

		assertThat(page(asha)).contains("1 batch<", ">Milk</span>").doesNotContain(">Curd</span>");
		assertTotals(asha, "₹0.00", "₹0.00", "₹350.00"); // 10 x 20 + 5 x 30, the same as before
	}

	@Test
	void stockExpiringTodayCannotBeDisposedYet() throws Exception {
		long bread = add(asha, ashaSupplier, "Bread", 8, "25", 0);

		assertThat(page(asha)).contains("Expires 1 Jan", "/batches/" + bread + "/edit").doesNotContain("Mark as disposed");
	}

	@Test
	void expiredBatchWithNothingOnTheShelfNeedsNoAction() throws Exception {
		long batch = add(asha, ashaSupplier, "Butter", 4, "50", 12);
		claim(asha, batch, 4);
		jdbc.update("UPDATE stock_batches SET expiry_date = ? WHERE id = ?", TODAY.minusDays(1), batch);
		assertThat(page(asha)).contains("Nothing needs your attention today.").doesNotContain(">Butter</span>");

		claimService.reject(asha.getShopId(), lastClaim()); // back on the shelf, and now expired

		assertThat(page(asha)).contains("1 batch<", ">Butter</span>", "Mark as disposed");
	}

	@Test
	void anotherShopsExpiredStockIsNotShownAndCannotBeDisposed() throws Exception {
		long cake = add(ravi, raviSupplier, "Cake", 1, "77", -1);
		add(asha, ashaSupplier, "Fine", 1, "10", 90);

		assertThat(page(asha)).contains("Nothing needs your attention today.").doesNotContain("Cake");
		mvc.perform(post("/batches/{id}/dispose", cake).param("from", "dashboard").with(user(asha)).with(csrf()))
				.andExpect(status().isNotFound());
		assertThat(page(ravi)).contains(">Cake</span>", "Mark as disposed");
	}

	@Test
	void disposeReturnsToAnotherPageOnlyWhenItIsTheDashboard() throws Exception {
		long milk = add(asha, ashaSupplier, "Milk", 10, "20", -1);

		mvc.perform(post("/batches/{id}/dispose", milk).param("from", "https://example.com").with(user(asha))
				.with(csrf())).andExpect(redirectedUrl("/batches"));
	}

	@Test
	void topBarMarksOnlyTheCurrentPage() throws Exception {
		assertThat(page(asha)).containsOnlyOnce("aria-current=\"page\"")
				.contains("<a href=\"/dashboard\" aria-current=\"page\">");
		String newBatch = mvc.perform(get("/batches/new").with(user(asha))).andReturn().getResponse().getContentAsString();
		assertThat(newBatch).containsOnlyOnce("aria-current=\"page\"")
				.contains("<a href=\"/batches\" aria-current=\"page\">");
	}

	@Test
	void atRiskCardCountsOnlyOwnPendingClaims() throws Exception {
		long cake = add(ravi, raviSupplier, "Cake", 10, "1000", 12);
		claim(ravi, cake, 1);
		long butter = add(asha, ashaSupplier, "Butter", 10, "50", 12);
		assertThat(page(asha)).contains("id=\"pending-claims\">0 pending claims<");

		claim(asha, butter, 1);
		assertThat(page(asha)).contains("id=\"pending-claims\">1 pending claim<");

		claim(asha, butter, 2);
		assertThat(page(asha)).contains("id=\"pending-claims\">2 pending claims<");

		claimService.reject(asha.getShopId(), lastClaim()); // a settled claim no longer counts
		assertThat(page(asha)).contains("id=\"pending-claims\">1 pending claim<");
	}

	@Test
	void disposeLabelIsRedOnlyWhenThereIsSomethingToDispose() throws Exception {
		add(asha, ashaSupplier, "Fine", 1, "10", 90);
		assertThat(page(asha)).contains("<span class=\"badge tone-neutral\">Nothing to dispose</span>");

		add(asha, ashaSupplier, "Milk", 1, "10", -1);
		assertThat(page(asha)).contains("<span class=\"badge tone-red\">1 to dispose</span>");
	}

	@Test
	void newShopSeesHowToStart() throws Exception {
		add(ravi, raviSupplier, "Cake", 10, "1000", 12);

		assertThat(page(asha)).contains("No stock yet", "/suppliers/new", "/batches/new")
				.doesNotContain("₹ at risk", "30-day timeline", "Needs action");
	}

	@Test
	void saysSoWhenNothingIsUrgent() throws Exception {
		add(asha, ashaSupplier, "Fine", 1, "10", 90);

		assertThat(page(asha)).contains("Nothing needs your attention today.").doesNotContain("No stock yet");
		assertTotals(asha, "₹0.00", "₹0.00", "₹0.00");
	}

	@Test
	void dashboardNeedsLogin() throws Exception {
		mvc.perform(get("/dashboard")).andExpect(redirectedUrl("/login"));
	}

	private void addExampleStock(LoggedInUser owner, long supplier) {
		long butter = add(owner, supplier, "Butter", 10, "50", 15);
		add(owner, supplier, "Bread", 8, "25", 3);
		add(owner, supplier, "Rice", 20, "60", 180);
		add(owner, supplier, "Milk", 10, "20", -7);
		batchService.dispose(owner.getShopId(), add(owner, supplier, "Curd", 5, "30", -5));
		claim(owner, butter, 4);
		pay(owner, butter, "180");
		claim(owner, butter, 2);
	}

	private long add(LoggedInUser owner, long supplier, String product, int quantity, String cost, int daysLeft) {
		batchService.create(owner.getShopId(), new BatchForm(product, supplier, quantity, new BigDecimal(cost),
				TODAY.plusDays(daysLeft), null));
		return jdbc.queryForObject("SELECT MAX(id) FROM stock_batches", Long.class);
	}

	private void claim(LoggedInUser owner, long batch, int quantity) {
		claimService.create(owner.getShopId(), batch, new ClaimForm(quantity, null));
	}

	private void pay(LoggedInUser owner, long batch, String amount) {
		claimService.pay(owner.getShopId(), jdbc.queryForObject(
				"SELECT id FROM return_claims WHERE batch_id = ? AND status = 'PENDING'", Long.class, batch),
				new PaymentForm(new BigDecimal(amount)));
	}

	private long lastClaim() {
		return jdbc.queryForObject("SELECT MAX(id) FROM return_claims", Long.class);
	}

	private void assertTotals(LoggedInUser owner, String atRisk, String recovered, String lost) throws Exception {
		assertThat(page(owner)).contains("id=\"at-risk\">" + atRisk + "<", "id=\"recovered\">" + recovered + "<",
				"id=\"lost\">" + lost + "<");
	}

	/** Only the "Needs action" part, because the timeline above it shows the same products. */
	private static String needsAction(String page) {
		return page.substring(page.indexOf("id=\"needs-action\""));
	}

	private String page(LoggedInUser owner) throws Exception {
		return mvc.perform(get("/dashboard").with(user(owner))).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
	}

}
