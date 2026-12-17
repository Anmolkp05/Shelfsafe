package com.shelfsafe.support;

import org.springframework.jdbc.core.JdbcTemplate;

/** Helpers for tests that save real rows in shelfsafe_test. */
public final class TestDatabase {

	private TestDatabase() {
	}

	public static void clear(JdbcTemplate jdbc) {
		jdbc.update("DELETE FROM return_claims");
		jdbc.update("DELETE FROM stock_batches");
		jdbc.update("DELETE FROM suppliers");
		jdbc.update("DELETE FROM users");
		jdbc.update("DELETE FROM shops");
	}

	public static int count(JdbcTemplate jdbc, String table) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
	}

}
