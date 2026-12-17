package com.shelfsafe.service;

import static com.shelfsafe.support.TestDatabase.count;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;

import com.shelfsafe.dto.RegistrationForm;
import com.shelfsafe.repository.UserRepository;
import com.shelfsafe.support.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Uses real MySQL, because only a real database can prove that a transaction was undone. */
@SpringBootTest
class RegistrationTransactionTest {

	@Autowired
	RegistrationService service;

	@MockitoSpyBean
	UserRepository users;

	@Autowired
	JdbcTemplate jdbc;

	@BeforeEach
	void clearTables() {
		TestDatabase.clear(jdbc);
	}

	@Test
	void savesShopAndUserTogether() {
		service.register(form("Asha", "asha@shop.in"));

		assertThat(jdbc.queryForObject(
				"SELECT s.name FROM users u JOIN shops s ON s.id = u.shop_id WHERE u.email = 'asha@shop.in'",
				String.class)).isEqualTo("Asha Stores");
	}

	@Test
	void shopIsNotSavedWhenUserCannotBeSaved() {
		String nameTooLongForTheColumn = "x".repeat(101);

		assertThatThrownBy(() -> service.register(form(nameTooLongForTheColumn, "asha@shop.in")))
				.isInstanceOf(DataIntegrityViolationException.class);

		assertThat(count(jdbc, "users")).isZero();
		assertThat(count(jdbc, "shops")).isZero();
	}

	/** Pretends the first check saw no duplicate, as happens when two requests arrive together. */
	@Test
	void databaseStopsDuplicateEmailWhenTwoRequestsArriveTogether() {
		service.register(form("Asha", "asha@shop.in"));
		doReturn(false).when(users).existsByEmail(anyString());

		assertThatThrownBy(() -> service.register(form("Second person", "asha@shop.in")))
				.isInstanceOf(EmailAlreadyRegisteredException.class);

		assertThat(count(jdbc, "users")).isEqualTo(1);
		assertThat(count(jdbc, "shops")).isEqualTo(1);
	}

	private static RegistrationForm form(String fullName, String email) {
		return new RegistrationForm("Asha Stores", "", fullName, email, "test-pass-123", "test-pass-123");
	}

}
