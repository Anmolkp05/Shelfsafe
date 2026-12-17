package com.shelfsafe.entity;

import java.time.LocalDate;

/** All the date rules in one place. "today" is always passed in, so every day can be tested. */
public final class BatchDateRules {

	static final int NEAR_EXPIRY_DAYS = 30;

	static final int RETURN_NOTICE_DAYS = 7;

	private BatchDateRules() {
	}

	/** Stock can still be sold on its expiry date. It is expired from the next day. */
	public static boolean isExpired(LocalDate expiryDate, LocalDate today) {
		return today.isAfter(expiryDate);
	}

	/** True from 30 days before expiry up to and including the expiry date. */
	public static boolean isNearExpiry(LocalDate expiryDate, LocalDate today) {
		return !isExpired(expiryDate, today) && !today.isBefore(expiryDate.minusDays(NEAR_EXPIRY_DAYS));
	}

	/** The last day to return stock, or null when the supplier takes no returns. */
	public static LocalDate returnDeadline(LocalDate expiryDate, Integer returnWindowDays) {
		return returnWindowDays == null ? null : expiryDate.minusDays(returnWindowDays);
	}

	/** True from 7 days before the return deadline up to and including the deadline. */
	public static boolean isReturnDue(LocalDate expiryDate, Integer returnWindowDays, LocalDate today) {
		LocalDate deadline = returnDeadline(expiryDate, returnWindowDays);
		return deadline != null && !today.isAfter(deadline)
				&& !today.isBefore(deadline.minusDays(RETURN_NOTICE_DAYS));
	}

	/** True from the day after the return deadline up to and including the expiry date. */
	public static boolean isReturnMissed(LocalDate expiryDate, Integer returnWindowDays, LocalDate today) {
		LocalDate deadline = returnDeadline(expiryDate, returnWindowDays);
		return deadline != null && today.isAfter(deadline) && !isExpired(expiryDate, today);
	}

}
