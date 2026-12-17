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
import java.util.Map;

import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.support.TwoShopTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.ResultActions;

class StockBatchControllerTest extends TwoShopTest {

	private static final String SUPPLIER_ERROR = "Choose an active supplier from the list";

	long ashaSupplier;

	long raviSupplier;

	@BeforeEach
	void createSuppliers() {
		ashaSupplier = insertSupplier(asha, "Asha Dairy", 10);
		raviSupplier = insertSupplier(ravi, "Ravi Biscuits", 10);
	}

	// ---- One shop cannot reach another shop's stock or suppliers ----

	@Test
	void listShowsOnlyOwnStockAndSuppliers() throws Exception {
		addBatch(asha, ashaSupplier, "Milk", 60);
		addBatch(ravi, raviSupplier, "Rusk", 60);

		mvc.perform(get("/batches").with(user(asha)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Milk")))
				.andExpect(content().string(not(containsString("Rusk"))))
				.andExpect(content().string(not(containsString("Ravi Biscuits"))));
		mvc.perform(get("/batches").param("supplierId", "" + raviSupplier).with(user(asha)))
				.andExpect(content().string(containsString("No stock found")));
	}

	@Test
	void anotherShopsBatchGives404AndDoesNotChange() throws Exception {
		long raviBatch = addBatch(ravi, raviSupplier, "Rusk", -1);
		Map<String, Object> before = row(raviBatch);

		mvc.perform(get("/batches/{id}/edit", raviBatch).with(user(asha))).andExpect(status().isNotFound());
		save(asha, "/batches/" + raviBatch, ashaSupplier, "Changed", "1", TODAY, "0").andExpect(status().isNotFound());
		save(asha, "/batches/" + raviBatch, ashaSupplier, "", "-1", TODAY, "0").andExpect(status().isNotFound());
		dispose(asha, raviBatch).andExpect(status().isNotFound());

		assertThat(row(raviBatch)).isEqualTo(before);
		// The owner can open it, so the 404s above are about the shop and not a broken page.
		mvc.perform(get("/batches/{id}/edit", raviBatch).with(user(ravi))).andExpect(status().isOk());
	}

	@Test
	void newBatchCannotUseAnotherShopsSupplier() throws Exception {
		save(asha, "/batches", raviSupplier, "Milk", "5", TODAY, "")
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(SUPPLIER_ERROR)))
				.andExpect(content().string(not(containsString("Ravi Biscuits"))));

		assertThat(count(jdbc, "stock_batches")).isZero();
	}

	@Test
	void editedBatchCannotMoveToAnotherShopsSupplier() throws Exception {
		long batch = addBatch(asha, ashaSupplier, "Milk", 60);

		save(asha, "/batches/" + batch, raviSupplier, "Milk", "5", TODAY, "0")
				.andExpect(content().string(containsString(SUPPLIER_ERROR)));

		assertThat(row(batch)).containsEntry("supplier_id", ashaSupplier);
	}

	@Test
	void databaseAlsoRefusesAnotherShopsSupplier() {
		assertThatThrownBy(() -> jdbc.update("INSERT INTO stock_batches "
				+ "(shop_id, supplier_id, product_name, quantity, unit_cost, expiry_date) VALUES (?, ?, 'Milk', 1, 1, ?)",
				asha.getShopId(), raviSupplier, TODAY)).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void shopIdSentWithTheFormIsIgnored() throws Exception {
		mvc.perform(post("/batches").with(user(asha)).with(csrf())
				.param("shopId", "" + ravi.getShopId()).param("supplierId", "" + ashaSupplier)
				.param("productName", "Milk").param("quantity", "5").param("unitCost", "10").param("expiryDate", "2027-03-01"))
				.andExpect(redirectedUrl("/batches"));

		assertThat(jdbc.queryForObject("SELECT shop_id FROM stock_batches", Long.class)).isEqualTo(asha.getShopId());
	}

	// ---- Inactive suppliers ----

	@Test
	void newBatchCannotUseInactiveSupplier() throws Exception {
		deactivate(ashaSupplier);

		mvc.perform(get("/batches/new").with(user(asha)))
				.andExpect(content().string(not(containsString("Asha Dairy"))));
		save(asha, "/batches", ashaSupplier, "Milk", "5", TODAY, "")
				.andExpect(content().string(containsString(SUPPLIER_ERROR)));

		assertThat(count(jdbc, "stock_batches")).isZero();
	}

	@Test
	void oldBatchKeepsItsInactiveSupplier() throws Exception {
		long batch = addBatch(asha, ashaSupplier, "Milk", 60);
		deactivate(ashaSupplier);

		mvc.perform(get("/batches/{id}/edit", batch).with(user(asha)))
				.andExpect(content().string(containsString("Asha Dairy (inactive)")));
		save(asha, "/batches/" + batch, ashaSupplier, "Milk 1L", "4", TODAY.plusDays(60), "0")
				.andExpect(redirectedUrl("/batches"));

		assertThat(row(batch)).containsEntry("product_name", "Milk 1L").containsEntry("supplier_id", ashaSupplier);
	}

	@Test
	void oldBatchCannotSwitchToADifferentInactiveSupplier() throws Exception {
		long batch = addBatch(asha, ashaSupplier, "Milk", 60);
		long inactive = insertSupplier(asha, "Old Foods", null);
		deactivate(inactive);

		save(asha, "/batches/" + batch, inactive, "Milk", "5", TODAY, "0")
				.andExpect(content().string(containsString(SUPPLIER_ERROR)));
	}

	// ---- Flags ----

	/** The fixed clock is 1:30 AM on 1 January in India, when it is still 31 December in UTC. */
	@ParameterizedTest
	@CsvSource({
			"2026-12-31, false, false, false, Expired", // expired yesterday
			"2027-01-01, true,  false, true,  Near expiry", // expires today
			"2027-01-10, true,  false, true,  Return missed", // deadline was yesterday
			"2027-01-11, true,  true,  false, Return due", // deadline is today
			"2027-01-12, true,  true,  false, Return due", // deadline is tomorrow
			"2027-01-31, true,  false, false, Near expiry", // 30 days left
			"2027-02-01, false, false, false, OK" }) // 31 days left
	void savingABatchSetsItsFlags(LocalDate expiry, boolean near, boolean due, boolean missed, String label)
			throws Exception {
		save(asha, "/batches", ashaSupplier, "Milk", "5", expiry, "").andExpect(redirectedUrl("/batches"));

		assertFlags(onlyBatch(), near, due, missed);
		mvc.perform(get("/batches").with(user(asha)))
				.andExpect(content().string(containsString("\">" + label + "</span>")));
	}

	@Test
	void editingABatchUpdatesItsFlags() throws Exception {
		long batch = addBatch(asha, ashaSupplier, "Milk", 60);
		assertFlags(batch, false, false, false);

		save(asha, "/batches/" + batch, ashaSupplier, "Milk", "5", TODAY.plusDays(9), "0");
		assertFlags(batch, true, false, true);

		save(asha, "/batches/" + batch, ashaSupplier, "Milk", "0", TODAY.plusDays(9), "1");
		assertFlags(batch, false, false, false);
	}

	@Test
	void changingTheReturnWindowUpdatesOnlyThatSuppliersBatches() throws Exception {
		long otherSupplier = insertSupplier(asha, "Other Foods", 10);
		long batch = addBatch(asha, ashaSupplier, "Milk", 50);
		long otherBatch = addBatch(asha, otherSupplier, "Bread", 50);

		saveSupplier("45"); // deadline in 5 days
		assertFlags(batch, false, true, false);

		saveSupplier("51"); // deadline was yesterday
		assertFlags(batch, false, false, true);

		saveSupplier(""); // no returns
		assertFlags(batch, false, false, false);
		assertFlags(otherBatch, false, false, false);
	}

	// ---- Disposing ----

	@Test
	void expiredBatchCanBeDisposedAndKeepsItsCost() throws Exception {
		long batch = addBatch(asha, ashaSupplier, "Milk", -1);

		dispose(asha, batch).andExpect(flash().attribute("message", "Batch marked as disposed."));

		assertThat(row(batch)).containsEntry("quantity", 5).containsEntry("unit_cost", new BigDecimal("10.50"));
		assertThat(row(batch).get("disposed_on")).hasToString("2027-01-01");
		mvc.perform(get("/batches").with(user(asha))).andExpect(content().string(not(containsString("Milk"))));
		mvc.perform(get("/batches").param("status", "DISPOSED").with(user(asha)))
				.andExpect(content().string(containsString("Milk")));
		mvc.perform(get("/batches/{id}/edit", batch).with(user(asha))).andExpect(status().isNotFound());
	}

	@ParameterizedTest
	@CsvSource({ "0", "1", "60" })
	void batchThatHasNotExpiredCannotBeDisposed(int daysUntilExpiry) throws Exception {
		long batch = addBatch(asha, ashaSupplier, "Milk", daysUntilExpiry);

		mvc.perform(get("/batches").with(user(asha)))
				.andExpect(content().string(not(containsString("Mark as disposed"))));
		dispose(asha, batch).andExpect(flash().attribute("error", "Only expired stock can be marked as disposed."));

		assertThat(row(batch)).containsEntry("disposed_on", null);
	}

	// ---- Saving and filtering ----

	@Test
	void quantityIsLockedAfterExpiry() throws Exception {
		long batch = addBatch(asha, ashaSupplier, "Milk", -1);

		save(asha, "/batches/" + batch, ashaSupplier, "Milk", "0", TODAY.minusDays(1), "0")
				.andExpect(content().string(containsString("Quantity is locked after the expiry date")));

		assertThat(row(batch)).containsEntry("quantity", 5);
	}

	@Test
	void oldBrowserTabCannotOverwriteNewerChange() throws Exception {
		long batch = addBatch(asha, ashaSupplier, "Milk", 60);
		save(asha, "/batches/" + batch, ashaSupplier, "Milk", "3", TODAY.plusDays(60), "0");

		save(asha, "/batches/" + batch, ashaSupplier, "Milk", "9", TODAY.plusDays(60), "0")
				.andExpect(content().string(containsString("This batch changed after you opened it")));

		assertThat(row(batch)).containsEntry("quantity", 3);
	}

	@Test
	void editPageFillsInTheSavedValues() throws Exception {
		long batch = addBatch(asha, ashaSupplier, "Milk", 60);

		mvc.perform(get("/batches/{id}/edit", batch).with(user(asha)))
				.andExpect(content().string(containsString("value=\"2027-03-02\""))) // the format a date box needs
				.andExpect(content().string(containsString("value=\"10.50\"")));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			productName | ''        | Enter the product name
			supplierId  | ''        | Choose a supplier
			quantity    | 0         | A new batch needs a quantity of at least 1
			quantity    | 1.5       | Enter a whole number
			unitCost    | 0         | Cost must be more than 0
			unitCost    | 10.555    | Enter a cost with at most 2 decimal places
			unitCost    | abc       | Enter an amount, such as 45.50
			expiryDate  | ''        | Enter the expiry date
			expiryDate  | 31/01/2027 | Enter a valid date
			expiryDate  | 0202-01-01 | Check the year of the expiry date
			""")
	void rejectsValuesThatAreNotValid(String field, String value, String message) throws Exception {
		var request = post("/batches").with(user(asha)).with(csrf());
		Map.of("productName", "Milk", "supplierId", "" + ashaSupplier, "quantity", "5", "unitCost", "10.50",
				"expiryDate", "2027-03-01").forEach((name, good) -> request.param(name, name.equals(field) ? value : good));

		mvc.perform(request).andExpect(status().isOk()).andExpect(content().string(containsString(message)));

		assertThat(count(jdbc, "stock_batches")).isZero();
	}

	@Test
	void filtersByStatusSupplierAndProduct() throws Exception {
		long otherSupplier = insertSupplier(asha, "Other Foods", null);
		addBatch(asha, ashaSupplier, "Milk", 60);
		addBatch(asha, ashaSupplier, "Curd", 12);
		addBatch(asha, otherSupplier, "Bread", -1);

		assertFilter("status", "OK", "Milk");
		assertFilter("status", "RETURN_DUE", "Curd");
		assertFilter("status", "NEAR_EXPIRY", "Curd");
		assertFilter("status", "EXPIRED", "Bread");
		assertFilter("supplierId", "" + otherSupplier, "Bread");
		assertFilter("product", "mil", "Milk");
	}

	@Test
	void stockOnTheShelfComesFirstByNextDeadlineAndEmptyBatchesLast() throws Exception {
		long noReturns = insertSupplier(asha, "Other Foods", null);
		empty(addBatch(asha, ashaSupplier, "Empty, expires soon", 2));
		addBatch(asha, noReturns, "Expires on day 25", 25);
		addBatch(asha, ashaSupplier, "Return by day 20", 30); // expires later, but its deadline is earlier
		addBatch(asha, ashaSupplier, "Return missed, expires on day 9", 9);
		addBatch(asha, ashaSupplier, "Expired", -1);
		empty(addBatch(asha, ashaSupplier, "Empty, expires later", 90));

		assertThat(stockPage("", "")).containsSubsequence(">Expired</span>", ">Return missed, expires on day 9</span>",
				">Return by day 20</span>", ">Expires on day 25</span>", ">Empty, expires soon</span>",
				">Empty, expires later</span>");
	}

	@Test
	void emptyBatchSaysNoneLeftAndHasItsOwnFilter() throws Exception {
		addBatch(asha, ashaSupplier, "Milk", 60);
		addBatch(asha, ashaSupplier, "Curd", -1);
		empty(addBatch(asha, ashaSupplier, "Bread", 60));

		assertThat(stockPage("status", "IN_STOCK")).contains(">Milk</span>", ">Curd</span>")
				.doesNotContain(">Bread</span>", "\">None left</span>");
		assertThat(stockPage("status", "NONE_LEFT")).contains(">Bread</span>", "\">None left</span>",
				"<option value=\"NONE_LEFT\" selected=\"selected\">").doesNotContain("\">OK</span>");
		assertFilter("status", "NONE_LEFT", "Bread");
		assertFilter("status", "OK", "Milk");
	}

	@Test
	void claimReturnStandsOutOnlyWhenAReturnIsDue() throws Exception {
		long due = addBatch(asha, ashaSupplier, "Due", 12);
		long later = addBatch(asha, ashaSupplier, "Later", 60);

		assertThat(stockPage("", "")).contains(
				"<a class=\"btn btn-sm btn-success\" href=\"/batches/" + due + "/claims/new\">",
				"<a class=\"btn btn-sm btn-outline-success\" href=\"/batches/" + later + "/claims/new\">");
	}

	// ---- Restock ----

	@Test
	void restockFillsInTheOldDetailsAndCreatesANewBatch() throws Exception {
		long old = addBatch(asha, ashaSupplier, "Milk", 60);
		long inStock = addBatch(asha, ashaSupplier, "Curd", 60);
		empty(old);
		Map<String, Object> before = row(old);
		assertThat(stockPage("", "")).contains("/batches/new?restock=" + old + "\"")
				.doesNotContain("restock=" + inStock + "\"");

		String page = restockPage(asha, old).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		assertThat(page).contains("<h1 class=\"rise\">Add batch</h1>", "name=\"productName\" value=\"Milk\"",
				"<option value=\"" + ashaSupplier + "\" selected=\"selected\">", "name=\"unitCost\" value=\"10.50\"",
				"action=\"/batches\"");
		assertThat(page).containsPattern("name=\"quantity\" value=\"\"").containsPattern("name=\"expiryDate\" value=\"\"");

		save(asha, "/batches", ashaSupplier, "Milk", "8", TODAY.plusDays(90), "").andExpect(redirectedUrl("/batches"));

		assertThat(count(jdbc, "stock_batches")).isEqualTo(3);
		assertThat(row(old)).isEqualTo(before);
	}

	@Test
	void restockLeavesAnInactiveSupplierEmpty() throws Exception {
		long old = addBatch(asha, ashaSupplier, "Milk", 60);
		empty(old);
		deactivate(ashaSupplier);
		long other = insertSupplier(asha, "Other Foods", null);

		String page = restockPage(asha, old).andReturn().getResponse().getContentAsString();

		assertThat(page).contains("value=\"Milk\"", "Its supplier is inactive", "<option value=\"" + other + "\">")
				.doesNotContain("Asha Dairy", "selected=\"selected\"");
	}

	@Test
	void anotherShopsBatchCannotBeRestocked() throws Exception {
		long raviBatch = addBatch(ravi, raviSupplier, "Rusk", 60);
		empty(raviBatch);

		restockPage(asha, raviBatch).andExpect(status().isNotFound());
		restockPage(asha, 999_999_999).andExpect(status().isNotFound());

		// The owner can open it, so the 404 above is about the shop and not a broken page.
		restockPage(ravi, raviBatch).andExpect(status().isOk()).andExpect(content().string(containsString("Rusk")));
	}

	@Test
	void chosenFiltersStaySelectedAfterLoading() throws Exception {
		mvc.perform(get("/batches").param("status", "RETURN_DUE").param("supplierId", "" + ashaSupplier)
				.param("product", "mil").with(user(asha)))
				.andExpect(content().string(containsString("<option value=\"RETURN_DUE\" selected=\"selected\">")))
				.andExpect(content().string(containsString(
						"<option value=\"" + ashaSupplier + "\" selected=\"selected\">")))
				.andExpect(content().string(containsString("name=\"product\" value=\"mil\"")));
	}

	@Test
	void filterFormUpdatesItselfAndShowsButtonOnlyWithoutJavaScript() throws Exception {
		String page = mvc.perform(get("/batches").with(user(asha))).andReturn().getResponse().getContentAsString();

		assertThat(page).contains("data-auto-filter", "src=\"/js/auto-filter.js\"");
		assertThat(page).containsOnlyOnce(">Filter</button>").contains(">Filter</button></noscript>");
		mvc.perform(get("/js/auto-filter.js").with(user(asha))).andExpect(status().isOk());
	}

	@Test
	void stockNeedsLoginAndCsrfToken() throws Exception {
		long batch = addBatch(asha, ashaSupplier, "Milk", -1);

		mvc.perform(get("/batches")).andExpect(redirectedUrl("/login"));
		mvc.perform(post("/batches/{id}/dispose", batch).with(user(asha))).andExpect(status().isForbidden());

		assertThat(row(batch)).containsEntry("disposed_on", null);
	}

	private void assertFilter(String name, String value, String onlyProduct) throws Exception {
		String page = mvc.perform(get("/batches").param(name, value).with(user(asha)))
				.andReturn().getResponse().getContentAsString();
		for (String product : new String[] { "Milk", "Curd", "Bread" }) {
			assertThat(page.contains(">" + product + "</span>")).as(product).isEqualTo(product.equals(onlyProduct));
		}
	}

	private String stockPage(String filter, String value) throws Exception {
		var request = get("/batches").with(user(asha));
		return mvc.perform(filter.isEmpty() ? request : request.param(filter, value))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	private ResultActions restockPage(LoggedInUser owner, long batch) throws Exception {
		return mvc.perform(get("/batches/new").param("restock", "" + batch).with(user(owner)));
	}

	private void empty(long batch) {
		jdbc.update("UPDATE stock_batches SET quantity = 0, near_expiry = FALSE, return_due = FALSE, "
				+ "return_missed = FALSE WHERE id = ?", batch);
	}

	private void assertFlags(long batch, boolean near, boolean due, boolean missed) {
		assertThat(row(batch)).containsEntry("near_expiry", near).containsEntry("return_due", due)
				.containsEntry("return_missed", missed);
	}

	/** Adds a batch of 5 through the real form. */
	private long addBatch(LoggedInUser owner, long supplier, String product, int daysUntilExpiry) throws Exception {
		save(owner, "/batches", supplier, product, "5", TODAY.plusDays(daysUntilExpiry), "")
				.andExpect(redirectedUrl("/batches"));
		return jdbc.queryForObject("SELECT MAX(id) FROM stock_batches", Long.class);
	}

	private ResultActions save(LoggedInUser owner, String url, long supplier, String product, String quantity,
			LocalDate expiry, String version) throws Exception {
		return mvc.perform(post(url).with(user(owner)).with(csrf())
				.param("supplierId", "" + supplier).param("productName", product).param("quantity", quantity)
				.param("unitCost", "10.50").param("expiryDate", expiry.toString()).param("version", version));
	}

	private ResultActions dispose(LoggedInUser owner, long batch) throws Exception {
		return mvc.perform(post("/batches/{id}/dispose", batch).with(user(owner)).with(csrf()));
	}

	private void saveSupplier(String returnWindowDays) throws Exception {
		mvc.perform(post("/suppliers/{id}", ashaSupplier).with(user(asha)).with(csrf())
				.param("name", "Asha Dairy").param("phone", "").param("returnWindowDays", returnWindowDays))
				.andExpect(redirectedUrl("/suppliers"));
	}

	private void deactivate(long supplier) {
		jdbc.update("UPDATE suppliers SET active = FALSE WHERE id = ?", supplier);
	}

	private long onlyBatch() {
		return jdbc.queryForObject("SELECT id FROM stock_batches", Long.class);
	}

	private Map<String, Object> row(long batch) {
		return jdbc.queryForMap("SELECT * FROM stock_batches WHERE id = ?", batch);
	}

}
