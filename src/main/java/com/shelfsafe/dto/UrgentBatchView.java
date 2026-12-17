package com.shelfsafe.dto;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import com.shelfsafe.entity.StockBatch;

/** One line in the dashboard's urgent list. */
public record UrgentBatchView(BatchView batch, LocalDate deadline, long daysLeft) {

	public static UrgentBatchView of(StockBatch batch, LocalDate today) {
		LocalDate deadline = batch.nextDeadline(today);
		return new UrgentBatchView(BatchView.of(batch, today), deadline, ChronoUnit.DAYS.between(today, deadline));
	}

	public String deadlineText() {
		String action = batch.claimable() ? "Return" : "Sell";
		if (daysLeft == 0) {
			return action + " today";
		}
		return action + (daysLeft == 1 ? " by tomorrow" : " within " + daysLeft + " days");
	}

}
