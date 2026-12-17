package com.shelfsafe.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Every batch here expires on 31 March 2027. With a 45-day return window, the return deadline is 14 February.
 * Each deadline is checked on the day before, the day itself and the day after.
 */
class BatchDateRulesTest {

	private static final LocalDate EXPIRY = LocalDate.of(2027, 3, 31);

	private static final int WINDOW = 45;

	@ParameterizedTest
	@CsvSource({
			"2027-03-30, false", // day before
			"2027-03-31, false", // expiry date: can still be sold
			"2027-04-01, true" }) // day after
	void expired(LocalDate today, boolean expected) {
		assertThat(BatchDateRules.isExpired(EXPIRY, today)).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({
			"2027-02-28, false", // 31 days left
			"2027-03-01, true", // 30 days left
			"2027-03-02, true", // 29 days left
			"2027-03-30, true", // day before expiry
			"2027-03-31, true", // expiry date
			"2027-04-01, false" }) // day after: expired instead
	void nearExpiry(LocalDate today, boolean expected) {
		assertThat(BatchDateRules.isNearExpiry(EXPIRY, today)).isEqualTo(expected);
	}

	@Test
	void returnDeadlineIsExpiryMinusWindow() {
		assertThat(BatchDateRules.returnDeadline(EXPIRY, WINDOW)).isEqualTo("2027-02-14");
	}

	@ParameterizedTest
	@CsvSource({
			"2027-02-06, false", // 8 days before the deadline
			"2027-02-07, true", // 7 days before
			"2027-02-08, true", // 6 days before
			"2027-02-13, true", // day before
			"2027-02-14, true", // deadline
			"2027-02-15, false" }) // day after: missed instead
	void returnDue(LocalDate today, boolean expected) {
		assertThat(BatchDateRules.isReturnDue(EXPIRY, WINDOW, today)).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({
			"2027-02-13, false", // day before the deadline
			"2027-02-14, false", // deadline: can still be returned
			"2027-02-15, true", // day after
			"2027-03-30, true", // day before expiry
			"2027-03-31, true", // expiry date
			"2027-04-01, false" }) // day after: expired instead
	void returnMissed(LocalDate today, boolean expected) {
		assertThat(BatchDateRules.isReturnMissed(EXPIRY, WINDOW, today)).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({ "2027-03-30, true", "2027-03-31, true", "2027-04-01, false" })
	void zeroWindowMeansReturnsUntilTheExpiryDate(LocalDate today, boolean due) {
		assertThat(BatchDateRules.isReturnDue(EXPIRY, 0, today)).isEqualTo(due);
		assertThat(BatchDateRules.isReturnMissed(EXPIRY, 0, today)).isFalse();
	}

	@ParameterizedTest
	@CsvSource({ "2027-01-01", "2027-03-31", "2027-04-01" })
	void noReturnsMeansNeverDueAndNeverMissed(LocalDate today) {
		assertThat(BatchDateRules.returnDeadline(EXPIRY, null)).isNull();
		assertThat(BatchDateRules.isReturnDue(EXPIRY, null, today)).isFalse();
		assertThat(BatchDateRules.isReturnMissed(EXPIRY, null, today)).isFalse();
	}

}
