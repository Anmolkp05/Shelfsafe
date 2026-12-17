package com.shelfsafe.support;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import com.shelfsafe.config.ClockConfig;
import com.shelfsafe.dto.RegistrationForm;
import com.shelfsafe.security.LoggedInUser;
import com.shelfsafe.security.LoginUserService;
import com.shelfsafe.service.RegistrationService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Starts each test with two real shops in shelfsafe_test: Asha is logged in, and Ravi owns the other shop. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TwoShopTest.FixedClock.class)
public abstract class TwoShopTest {

	/** In these tests it is always 1 January 2027, 1:30 AM in India. In London it is still 31 December. */
	protected static final LocalDate TODAY = LocalDate.of(2027, 1, 1);

	private static final Instant NOW = Instant.parse("2026-12-31T20:00:00Z");

	@Autowired
	protected MockMvc mvc;

	@Autowired
	protected JdbcTemplate jdbc;

	@Autowired
	private RegistrationService registrationService;

	@Autowired
	private LoginUserService loginUserService;

	protected LoggedInUser asha;

	protected LoggedInUser ravi;

	@BeforeEach
	void createTwoShops() {
		TestDatabase.clear(jdbc);
		asha = registerShop("Asha Stores", "asha@shop.in");
		ravi = registerShop("Ravi Mart", "ravi@shop.in");
	}

	private LoggedInUser registerShop(String shopName, String email) {
		registrationService.register(
				new RegistrationForm(shopName, "", "Owner", email, "test-pass-123", "test-pass-123"));
		return (LoggedInUser) loginUserService.loadUserByUsername(email);
	}

	protected long insertSupplier(LoggedInUser owner, String name, Integer returnWindowDays) {
		jdbc.update("INSERT INTO suppliers (shop_id, name, return_window_days) VALUES (?, ?, ?)",
				owner.getShopId(), name, returnWindowDays);
		return jdbc.queryForObject("SELECT id FROM suppliers WHERE name = ?", Long.class, name);
	}

	@TestConfiguration
	static class FixedClock {

		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(NOW, ClockConfig.INDIA);
		}

	}

}
