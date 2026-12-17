package com.shelfsafe.controller;

import static com.shelfsafe.support.TestDatabase.count;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.support.TwoShopTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The supplier's return window is 10 days, and every batch starts with 10 items at ₹45.50 each. */
class ReturnClaimControllerTest extends TwoShopTest {

	private static final String LOCKED = "Locked, because this batch has a return claim";

	long ashaSupplier;

	long raviSupplier;

	@BeforeEach
	void createSuppliers() {
		ashaSupplier = insertSupplier(asha, "Asha Dairy", 10);
		raviSupplier = insertSupplier(ravi, "Ravi Biscuits", 10);
	}

	// ---- Creating a claim ----

	@Test
	void newClaimIsPendingAndItsQuantityLeavesTheShelf() throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);

		claim(asha, batch, "4").andExpect(redirectedUrl("/claims"));

		assertThat(claimRow(onlyClaim()))
				.containsEntry("shop_id", asha.getShopId())
				.containsEntry("batch_id", batch)
				.containsEntry("quantity", 4)
				.containsEntry("claim_amount", new BigDecimal("182.00"))
				.containsEntry("received_amount", null)
				.containsEntry("status", "PENDING")
				.containsEntry("settled_date", null);
		assertThat(claimRow(onlyClaim()).get("claim_date")).hasToString("2027-01-01");
		assertThat(batchRow(batch)).containsEntry("quantity", 6).containsEntry("return_due", true);
	}

	@Test
	void claimingEverythingClearsTheFlags() throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);

		claim(asha, batch, "10");

		assertThat(batchRow(batch)).containsEntry("quantity", 0)
				.containsEntry("return_due", false).containsEntry("near_expiry", false);
	}

	@Test
	void fullyClaimedStockStaysOffTheShelfWhileTheClaimIsPending() throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);
		Object versionBeforeClaim = batchRow(batch).get("version");
		claim(asha, batch, "10");

		// Saving from an edit page that was opened before the claim must not bring the 10 back.
		mvc.perform(editRequest(batch, ashaSupplier, "10", "45.50", TODAY.plusDays(12), versionBeforeClaim))
				.andExpect(content().string(containsString("This batch changed after you opened it")));
		// Neither must a change to the supplier, which refreshes all of its batches.
		mvc.perform(post("/suppliers/{id}", ashaSupplier).with(user(asha)).with(csrf())
				.param("name", "Asha Dairy").param("phone", "").param("returnWindowDays", "5"));

		assertThat(batchRow(batch)).containsEntry("quantity", 0);
		assertThat(claimRow(onlyClaim())).containsEntry("status", "PENDING");
	}

	/** Allowed on purpose, because only the shop knows what is really on its shelf. The claim does not change. */
	@Test
	void quantityCanStillBeCorrectedByHandAfterAClaim() throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);
		claim(asha, batch, "10");

		edit(batch, ashaSupplier, "10", "45.50", TODAY.plusDays(12)).andExpect(redirectedUrl("/batches"));

		assertThat(batchRow(batch)).containsEntry("quantity", 10);
		assertThat(claimRow(onlyClaim())).containsEntry("quantity", 10).containsEntry("status", "PENDING");
	}

	/** The deadline is 10 days before expiry. */
	@ParameterizedTest
	@CsvSource({
			"11, true", // deadline is tomorrow
			"10, true", // deadline is today
			"9, false" }) // deadline was yesterday
	void claimsStopAfterTheReturnDeadline(int daysUntilExpiry, boolean allowed) throws Exception {
		long batch = addBatch(asha, ashaSupplier, daysUntilExpiry);

		mvc.perform(get("/batches").with(user(asha))).andExpect(content().string(
				allowed ? containsString("Claim return") : not(containsString("Claim return"))));
		if (allowed) {
			mvc.perform(get("/batches/{id}/claims/new", batch).with(user(asha))).andExpect(status().isOk());
			claim(asha, batch, "1").andExpect(redirectedUrl("/claims"));
		}
		else {
			assertCannotBeClaimed(batch, "The return deadline for this batch has passed.");
		}
		assertThat(count(jdbc, "return_claims")).isEqualTo(allowed ? 1 : 0);
	}

	@Test
	void noClaimsWhenTheSupplierTakesNoReturns() throws Exception {
		long noReturns = insertSupplier(asha, "Local Foods", null);

		assertCannotBeClaimed(addBatch(asha, noReturns, 60), "This supplier takes no returns.");
	}

	@Test
	void noClaimsWhenDisposedOrWhenNothingIsLeft() throws Exception {
		long disposed = addBatch(asha, ashaSupplier, -1);
		dispose(disposed);
		long empty = addBatch(asha, ashaSupplier, 60);
		claim(asha, empty, "10");

		assertCannotBeClaimed(disposed, "This batch is already disposed, so it cannot be returned.");
		assertCannotBeClaimed(empty, "Nothing is left on the shelf to return.");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			11  | Only 10 left on the shelf
			0   | Return at least 1
			-1  | Return at least 1
			''  | Enter the quantity to return
			1.5 | Enter a whole number
			""")
	void rejectsQuantityThatIsNotValid(String quantity, String message) throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);

		claim(asha, batch, quantity).andExpect(status().isOk()).andExpect(content().string(containsString(message)));

		assertThat(count(jdbc, "return_claims")).isZero();
		assertThat(batchRow(batch)).containsEntry("quantity", 10);
	}

	@Test
	void claimAmountNeverChangesAfterwards() throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);
		claim(asha, batch, "4");

		// The pages don't allow this, so the test changes the cost directly in the database.
		jdbc.update("UPDATE stock_batches SET unit_cost = 99 WHERE id = ?", batch);
		pay(asha, onlyClaim(), "182.00").andExpect(redirectedUrl("/claims"));

		assertThat(claimRow(onlyClaim())).containsEntry("claim_amount", new BigDecimal("182.00"));
	}

	// ---- Paid ----

	@ParameterizedTest
	@ValueSource(strings = { "0.01", "150.00", "182.00" })
	void paidClaimSavesTheAmountAndKeepsStockOffTheShelf(String amount) throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);
		claim(asha, batch, "4");

		pay(asha, onlyClaim(), amount).andExpect(redirectedUrl("/claims"));

		assertThat(claimRow(onlyClaim())).containsEntry("status", "PAID")
				.containsEntry("received_amount", new BigDecimal(amount));
		assertThat(claimRow(onlyClaim()).get("settled_date")).hasToString("2027-01-01");
		assertThat(batchRow(batch)).containsEntry("quantity", 6);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			0      | Amount must be more than 0
			-5     | Amount must be more than 0
			182.01 | Amount cannot be more than the claim of ₹182.00
			10.555 | Enter an amount with at most 2 decimal places
			abc    | Enter an amount, such as 450.00
			''     | Enter the amount received
			""")
	void rejectsAmountThatIsNotValid(String amount, String message) throws Exception {
		claim(asha, addBatch(asha, ashaSupplier, 12), "4");

		pay(asha, onlyClaim(), amount).andExpect(status().isOk()).andExpect(content().string(containsString(message)));

		assertThat(claimRow(onlyClaim())).containsEntry("status", "PENDING").containsEntry("received_amount", null);
	}

	// ---- Rejected ----

	@Test
	void rejectedClaimPutsStockBackAndUpdatesFlags() throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);
		claim(asha, batch, "10");
		assertThat(batchRow(batch)).containsEntry("return_due", false);

		reject(asha, onlyClaim()).andExpect(redirectedUrl("/claims"));

		assertThat(claimRow(onlyClaim())).containsEntry("status", "REJECTED").containsEntry("received_amount", null);
		assertThat(batchRow(batch)).containsEntry("quantity", 10)
				.containsEntry("return_due", true).containsEntry("near_expiry", true);
	}

	@Test
	void rejectedStockCanBeClaimedAgainBeforeTheDeadline() throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);
		claim(asha, batch, "10");
		reject(asha, onlyClaim());

		claim(asha, batch, "10").andExpect(redirectedUrl("/claims"));

		assertThat(count(jdbc, "return_claims")).isEqualTo(2);
		assertThat(batchRow(batch)).containsEntry("quantity", 0);
	}

	@Test
	void rejectingAfterTheBatchWasDisposedKeepsItDisposed() throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);
		claim(asha, batch, "4");
		jdbc.update("UPDATE stock_batches SET expiry_date = ? WHERE id = ?", TODAY.minusDays(1), batch);
		dispose(batch);

		reject(asha, onlyClaim()).andExpect(redirectedUrl("/claims"));

		assertThat(batchRow(batch)).containsEntry("quantity", 10).containsEntry("near_expiry", false)
				.containsEntry("return_due", false).containsEntry("return_missed", false);
		assertThat(batchRow(batch).get("disposed_on")).hasToString("2027-01-01");
	}

	// ---- Paid and rejected are final ----

	@ParameterizedTest
	@ValueSource(strings = { "PAID", "REJECTED" })
	void settledClaimCannotChange(String result) throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);
		claim(asha, batch, "4");
		long claim = onlyClaim();
		if (result.equals("PAID")) {
			pay(asha, claim, "100");
		}
		else {
			reject(asha, claim);
		}
		Map<String, Object> settled = claimRow(claim);
		Map<String, Object> batchAfter = batchRow(batch);
		String message = "This claim is already " + result.toLowerCase() + " and cannot change.";

		pay(asha, claim, "50").andExpect(redirectedUrl("/claims")).andExpect(flash().attribute("error", message));
		reject(asha, claim).andExpect(redirectedUrl("/claims")).andExpect(flash().attribute("error", message));
		mvc.perform(get("/claims/{id}/pay", claim).with(user(asha))).andExpect(flash().attribute("error", message));

		assertThat(claimRow(claim)).isEqualTo(settled);
		assertThat(batchRow(batch)).isEqualTo(batchAfter);
		mvc.perform(get("/claims").with(user(asha)))
				.andExpect(content().string(not(containsString("Mark as paid"))));
	}

	// ---- A batch with a claim is locked ----

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void supplierExpiryAndCostAreLockedEvenAfterRejection(boolean rejected) throws Exception {
		long other = insertSupplier(asha, "Other Foods", 10);
		long batch = addBatch(asha, ashaSupplier, 12);
		claim(asha, batch, "4");
		if (rejected) {
			reject(asha, onlyClaim());
		}
		Map<String, Object> before = batchRow(batch);
		LocalDate expiry = TODAY.plusDays(12);

		edit(batch, other, "5", "45.50", expiry).andExpect(content().string(containsString(LOCKED)));
		edit(batch, ashaSupplier, "5", "46", expiry).andExpect(content().string(containsString(LOCKED)));
		edit(batch, ashaSupplier, "5", "45.50", expiry.plusDays(1)).andExpect(content().string(containsString(LOCKED)));
		assertThat(batchRow(batch)).isEqualTo(before);

		// The quantity can still change, because items keep selling.
		edit(batch, ashaSupplier, "5", "45.5", expiry).andExpect(redirectedUrl("/batches"));
		assertThat(batchRow(batch)).containsEntry("quantity", 5);
	}

	@Test
	void editPageOffersOnlyTheLockedSupplier() throws Exception {
		insertSupplier(asha, "Other Foods", 10);
		long batch = addBatch(asha, ashaSupplier, 12);
		claim(asha, batch, "4");

		mvc.perform(get("/batches/{id}/edit", batch).with(user(asha)))
				.andExpect(content().string(containsString("supplier, expiry date and cost are locked")))
				.andExpect(content().string(containsString("Asha Dairy")))
				.andExpect(content().string(not(containsString("Other Foods"))));
	}

	// ---- Two shops ----

	@Test
	void listShowsOnlyOwnClaims() throws Exception {
		claim(asha, addBatch(asha, ashaSupplier, 12), "4");
		claim(ravi, addBatch(ravi, raviSupplier, 12), "4");

		mvc.perform(get("/claims").with(user(asha)))
				.andExpect(content().string(containsString("Asha Dairy")))
				.andExpect(content().string(not(containsString("Ravi Biscuits"))));
	}

	@Test
	void anotherShopsBatchCannotBeClaimed() throws Exception {
		long raviBatch = addBatch(ravi, raviSupplier, 12);

		mvc.perform(get("/batches/{id}/claims/new", raviBatch).with(user(asha))).andExpect(status().isNotFound());
		claim(asha, raviBatch, "4").andExpect(status().isNotFound());
		claim(asha, raviBatch, "0").andExpect(status().isNotFound());

		assertThat(count(jdbc, "return_claims")).isZero();
		assertThat(batchRow(raviBatch)).containsEntry("quantity", 10);
	}

	@Test
	void anotherShopsClaimCannotBeOpenedPaidOrRejected() throws Exception {
		long raviBatch = addBatch(ravi, raviSupplier, 12);
		claim(ravi, raviBatch, "4");
		long raviClaim = onlyClaim();

		mvc.perform(get("/claims/{id}/pay", raviClaim).with(user(asha))).andExpect(status().isNotFound());
		pay(asha, raviClaim, "100").andExpect(status().isNotFound());
		pay(asha, raviClaim, "0").andExpect(status().isNotFound());
		reject(asha, raviClaim).andExpect(status().isNotFound());

		assertThat(claimRow(raviClaim)).containsEntry("status", "PENDING");
		assertThat(batchRow(raviBatch)).containsEntry("quantity", 6);
		// The owner can open it, so the 404s above are about the shop and not a broken page.
		mvc.perform(get("/claims/{id}/pay", raviClaim).with(user(ravi))).andExpect(status().isOk());
	}

	@Test
	void databaseAlsoRefusesAnotherShopsBatch() throws Exception {
		long raviBatch = addBatch(ravi, raviSupplier, 12);

		assertThatThrownBy(() -> jdbc.update("INSERT INTO return_claims "
				+ "(shop_id, batch_id, quantity, claim_amount, status, claim_date) VALUES (?, ?, 1, 1, 'PENDING', ?)",
				asha.getShopId(), raviBatch, TODAY)).isInstanceOf(DataIntegrityViolationException.class);
	}

	// ---- List, login and CSRF ----

	@Test
	void filtersByStatusAndKeepsTheChoice() throws Exception {
		long pending = claimFrom("Milk");
		long paid = claimFrom("Curd");
		long rejected = claimFrom("Bread");
		pay(asha, paid, "10");
		reject(asha, rejected);

		for (var expected : Map.of("PENDING", "Milk", "PAID", "Curd", "REJECTED", "Bread").entrySet()) {
			String page = mvc.perform(get("/claims").param("status", expected.getKey()).with(user(asha)))
					.andReturn().getResponse().getContentAsString();
			for (String product : List.of("Milk", "Curd", "Bread")) {
				assertThat(page.contains(">" + product + "</span>")).as(product + " in " + expected.getKey())
						.isEqualTo(product.equals(expected.getValue()));
			}
			assertThat(page).contains("<option value=\"" + expected.getKey() + "\" selected=\"selected\">",
					"data-auto-filter", "/js/auto-filter.js", ">Filter</button></noscript>");
		}
		assertThat(claimRow(pending)).containsEntry("status", "PENDING");
	}

	@Test
	void claimsNeedLoginAndCsrfToken() throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);
		claim(asha, batch, "4");

		mvc.perform(get("/claims")).andExpect(redirectedUrl("/login"));
		for (String url : List.of("/batches/" + batch + "/claims", "/claims/" + onlyClaim() + "/pay",
				"/claims/" + onlyClaim() + "/reject")) {
			mvc.perform(post(url).with(user(asha)).param("quantity", "1").param("receivedAmount", "1"))
					.andExpect(status().isForbidden());
		}
		assertThat(claimRow(onlyClaim())).containsEntry("status", "PENDING");
	}

	private void assertCannotBeClaimed(long batch, String message) throws Exception {
		Map<String, Object> before = batchRow(batch);

		mvc.perform(get("/batches/{id}/claims/new", batch).with(user(asha)))
				.andExpect(redirectedUrl("/batches")).andExpect(flash().attribute("error", message));
		claim(asha, batch, "1").andExpect(redirectedUrl("/batches")).andExpect(flash().attribute("error", message));

		assertThat(batchRow(batch)).isEqualTo(before);
	}

	private long claimFrom(String product) throws Exception {
		long batch = addBatch(asha, ashaSupplier, 12);
		jdbc.update("UPDATE stock_batches SET product_name = ? WHERE id = ?", product, batch);
		claim(asha, batch, "4");
		return jdbc.queryForObject("SELECT MAX(id) FROM return_claims", Long.class);
	}

	private long addBatch(LoggedInUser owner, long supplier, int daysUntilExpiry) throws Exception {
		mvc.perform(post("/batches").with(user(owner)).with(csrf())
				.param("supplierId", "" + supplier).param("productName", "Milk").param("quantity", "10")
				.param("unitCost", "45.50").param("expiryDate", TODAY.plusDays(daysUntilExpiry).toString()))
				.andExpect(redirectedUrl("/batches"));
		return jdbc.queryForObject("SELECT MAX(id) FROM stock_batches", Long.class);
	}

	private ResultActions edit(long batch, long supplier, String quantity, String cost, LocalDate expiry)
			throws Exception {
		return mvc.perform(editRequest(batch, supplier, quantity, cost, expiry, batchRow(batch).get("version")));
	}

	private MockHttpServletRequestBuilder editRequest(long batch, long supplier, String quantity, String cost,
			LocalDate expiry, Object version) {
		return post("/batches/{id}", batch).with(user(asha)).with(csrf())
				.param("supplierId", "" + supplier).param("productName", "Milk").param("quantity", quantity)
				.param("unitCost", cost).param("expiryDate", expiry.toString()).param("version", "" + version);
	}

	private void dispose(long batch) throws Exception {
		mvc.perform(post("/batches/{id}/dispose", batch).with(user(asha)).with(csrf()))
				.andExpect(flash().attribute("message", "Batch marked as disposed."));
	}

	private ResultActions claim(LoggedInUser owner, long batch, String quantity) throws Exception {
		return mvc.perform(post("/batches/{id}/claims", batch).with(user(owner)).with(csrf())
				.param("quantity", quantity).param("note", ""));
	}

	private ResultActions pay(LoggedInUser owner, long claim, String amount) throws Exception {
		return mvc.perform(post("/claims/{id}/pay", claim).with(user(owner)).with(csrf())
				.param("receivedAmount", amount));
	}

	private ResultActions reject(LoggedInUser owner, long claim) throws Exception {
		return mvc.perform(post("/claims/{id}/reject", claim).with(user(owner)).with(csrf()));
	}

	private long onlyClaim() {
		return jdbc.queryForObject("SELECT id FROM return_claims", Long.class);
	}

	private Map<String, Object> claimRow(long claim) {
		return jdbc.queryForMap("SELECT * FROM return_claims WHERE id = ?", claim);
	}

	private Map<String, Object> batchRow(long batch) {
		return jdbc.queryForMap("SELECT * FROM stock_batches WHERE id = ?", batch);
	}

}
