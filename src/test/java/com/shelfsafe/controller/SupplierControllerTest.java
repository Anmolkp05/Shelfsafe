package com.shelfsafe.controller;

import static com.shelfsafe.support.TestDatabase.count;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import com.shelfsafe.dto.RegistrationForm;
import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.security.LoginUserService;
import com.shelfsafe.service.RegistrationService;
import com.shelfsafe.support.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Two real shops in shelfsafe_test: Asha is logged in, and Ravi owns the other shop. */
@SpringBootTest
@AutoConfigureMockMvc
class SupplierControllerTest {

	private static final long MISSING_ID = 999_999_999L;

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	RegistrationService registrationService;

	@Autowired
	LoginUserService loginUserService;

	LoggedInUser asha;

	LoggedInUser ravi;

	long ashaSupplier;

	long raviSupplier;

	@BeforeEach
	void createTwoShops() {
		TestDatabase.clear(jdbc);
		asha = registerShop("Asha Stores", "asha@shop.in");
		ravi = registerShop("Ravi Mart", "ravi@shop.in");
		ashaSupplier = insertSupplier(asha, "Asha Dairy");
		raviSupplier = insertSupplier(ravi, "Ravi Biscuits");
	}

	// ---- One shop cannot reach another shop's suppliers ----

	@Test
	void listShowsOnlyOwnSuppliers() throws Exception {
		mvc.perform(get("/suppliers").with(user(asha)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Asha Dairy")))
				.andExpect(content().string(not(containsString("Ravi Biscuits"))));
	}

	@Test
	void openingAnotherShopsSupplierGives404() throws Exception {
		mvc.perform(get("/suppliers/{id}/edit", raviSupplier).with(user(asha))).andExpect(status().isNotFound());

		// The owner can open it, so the 404 above is about the shop and not a broken page.
		mvc.perform(get("/suppliers/{id}/edit", raviSupplier).with(user(ravi)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Ravi Biscuits")));
	}

	@Test
	void editingAnotherShopsSupplierGives404AndChangesNothing() throws Exception {
		Map<String, Object> before = supplierRow(raviSupplier);

		save("/suppliers/" + raviSupplier, "Changed", "9876543210", "5").andExpect(status().isNotFound());

		assertThat(supplierRow(raviSupplier)).isEqualTo(before);
	}

	@Test
	void editingAnotherShopsSupplierGives404EvenWhenFormHasMistakes() throws Exception {
		save("/suppliers/" + raviSupplier, "", "", "-1").andExpect(status().isNotFound());
	}

	@Test
	void deactivatingAnotherShopsSupplierGives404AndChangesNothing() throws Exception {
		mvc.perform(post("/suppliers/{id}/deactivate", raviSupplier).with(user(asha)).with(csrf()))
				.andExpect(status().isNotFound());

		assertThat(supplierRow(raviSupplier)).containsEntry("active", true);
	}

	@Test
	void reactivatingAnotherShopsSupplierGives404AndChangesNothing() throws Exception {
		jdbc.update("UPDATE suppliers SET active = FALSE WHERE id = ?", raviSupplier);

		mvc.perform(post("/suppliers/{id}/reactivate", raviSupplier).with(user(asha)).with(csrf()))
				.andExpect(status().isNotFound());

		assertThat(supplierRow(raviSupplier)).containsEntry("active", false);
	}

	@Test
	void supplierThatDoesNotExistAlsoGives404() throws Exception {
		mvc.perform(get("/suppliers/{id}/edit", MISSING_ID).with(user(asha))).andExpect(status().isNotFound());
		save("/suppliers/" + MISSING_ID, "Changed", "", "").andExpect(status().isNotFound());
	}

	@Test
	void shopIdSentWithTheFormIsIgnored() throws Exception {
		String raviShopId = ravi.getShopId().toString();

		mvc.perform(post("/suppliers").with(user(asha)).with(csrf())
				.param("name", "New Supplier").param("shopId", raviShopId))
				.andExpect(redirectedUrl("/suppliers"));
		mvc.perform(post("/suppliers/{id}", ashaSupplier).with(user(asha)).with(csrf())
				.param("name", "Asha Dairy").param("shopId", raviShopId))
				.andExpect(redirectedUrl("/suppliers"));

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM suppliers WHERE shop_id = ?", Integer.class,
				asha.getShopId())).isEqualTo(2);
	}

	// ---- Managing your own suppliers ----

	@Test
	void addsSupplier() throws Exception {
		save("/suppliers", " Fresh Foods ", "9876543210", "30").andExpect(redirectedUrl("/suppliers"));

		Map<String, Object> saved = jdbc.queryForMap("SELECT * FROM suppliers WHERE name = 'Fresh Foods'");
		assertThat(saved)
				.containsEntry("shop_id", asha.getShopId())
				.containsEntry("phone", "9876543210")
				.containsEntry("return_window_days", 30)
				.containsEntry("active", true);
	}

	@Test
	void emptyReturnWindowMeansNoReturns() throws Exception {
		save("/suppliers/" + ashaSupplier, "Asha Dairy", "", "").andExpect(redirectedUrl("/suppliers"));

		assertThat(supplierRow(ashaSupplier)).containsEntry("return_window_days", null).containsEntry("phone", null);
		mvc.perform(get("/suppliers").with(user(asha)))
				.andExpect(content().string(containsString("No returns")));
	}

	@Test
	void zeroDaysIsNotTheSameAsNoReturns() throws Exception {
		save("/suppliers/" + ashaSupplier, "Asha Dairy", "", "0").andExpect(redirectedUrl("/suppliers"));

		assertThat(supplierRow(ashaSupplier)).containsEntry("return_window_days", 0);
		mvc.perform(get("/suppliers").with(user(asha)))
				.andExpect(content().string(containsString("Until the expiry date")));
	}

	@ParameterizedTest
	@ValueSource(strings = { "-1", "366", "abc", "1.5" })
	void rejectsReturnWindowThatIsNotValid(String days) throws Exception {
		save("/suppliers", "Fresh Foods", "", days)
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("is-invalid")))
				.andExpect(content().string(containsString("Fresh Foods"))) // typed values are kept
				.andExpect(content().string(not(containsString("Failed to convert"))));

		assertThat(count(jdbc, "suppliers")).isEqualTo(2);
	}

	@Test
	void rejectsEmptyName() throws Exception {
		save("/suppliers", " ", "", "").andExpect(content().string(containsString("Enter the supplier name")));
	}

	@Test
	void editsSupplier() throws Exception {
		save("/suppliers/" + ashaSupplier, "Asha Milk", "9876543210", "7").andExpect(redirectedUrl("/suppliers"));

		assertThat(supplierRow(ashaSupplier))
				.containsEntry("name", "Asha Milk")
				.containsEntry("phone", "9876543210")
				.containsEntry("return_window_days", 7);
	}

	@Test
	void deactivatedSupplierStaysInTheListAsInactive() throws Exception {
		mvc.perform(post("/suppliers/{id}/deactivate", ashaSupplier).with(user(asha)).with(csrf()))
				.andExpect(redirectedUrl("/suppliers"));

		assertThat(supplierRow(ashaSupplier)).containsEntry("active", false);
		mvc.perform(get("/suppliers").with(user(asha)))
				.andExpect(content().string(containsString("Asha Dairy")))
				.andExpect(content().string(containsString("Inactive")));
	}

	@Test
	void reactivatesSupplier() throws Exception {
		jdbc.update("UPDATE suppliers SET active = FALSE WHERE id = ?", ashaSupplier);
		mvc.perform(get("/suppliers").with(user(asha)))
				.andExpect(content().string(containsString("/suppliers/" + ashaSupplier + "/reactivate")));

		mvc.perform(post("/suppliers/{id}/reactivate", ashaSupplier).with(user(asha)).with(csrf()))
				.andExpect(redirectedUrl("/suppliers"));

		assertThat(supplierRow(ashaSupplier)).containsEntry("active", true);
	}

	@Test
	void suppliersNeedLoginAndCsrfToken() throws Exception {
		mvc.perform(get("/suppliers")).andExpect(redirectedUrl("/login"));
		mvc.perform(post("/suppliers/{id}/deactivate", ashaSupplier).with(user(asha)))
				.andExpect(status().isForbidden());

		assertThat(supplierRow(ashaSupplier)).containsEntry("active", true);
	}

	private LoggedInUser registerShop(String shopName, String email) {
		registrationService.register(
				new RegistrationForm(shopName, "", "Owner", email, "test-pass-123", "test-pass-123"));
		return (LoggedInUser) loginUserService.loadUserByUsername(email);
	}

	private long insertSupplier(LoggedInUser owner, String name) {
		jdbc.update("INSERT INTO suppliers (shop_id, name, return_window_days) VALUES (?, ?, 30)",
				owner.getShopId(), name);
		return jdbc.queryForObject("SELECT id FROM suppliers WHERE name = ?", Long.class, name);
	}

	private Map<String, Object> supplierRow(long id) {
		return jdbc.queryForMap("SELECT * FROM suppliers WHERE id = ?", id);
	}

	/** Sends the supplier form as Asha. */
	private ResultActions save(String url, String name, String phone, String returnWindowDays) throws Exception {
		return mvc.perform(post(url).with(user(asha)).with(csrf())
				.param("name", name).param("phone", phone).param("returnWindowDays", returnWindowDays));
	}

}
