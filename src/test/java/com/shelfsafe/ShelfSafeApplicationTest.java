package com.shelfsafe;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Starts the whole app against shelfsafe_test. */
@SpringBootTest
class ShelfSafeApplicationTest {

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	Flyway flyway;

	@Test
	void connectsToTestDatabase() {
		assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("shelfsafe_test");
	}

	@Test
	void flywayUsesTestDatabaseAndHasNothingPending() throws Exception {
		try (var connection = flyway.getConfiguration().getDataSource().getConnection()) {
			assertThat(connection.getCatalog()).isEqualTo("shelfsafe_test");
		}
		assertThat(flyway.info().pending()).isEmpty();
	}

}
