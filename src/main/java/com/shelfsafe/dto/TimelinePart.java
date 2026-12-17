package com.shelfsafe.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/** One part of the 30-day timeline, with the batches whose next deadline falls in it. */
public record TimelinePart(DeadlineWindow window, LocalDate from, LocalDate to, List<ActionItemView> items,
		BigDecimal value, int percentOfTotal) {

	/** Always four parts, even when some are empty. The batches must already be in date order. */
	public static List<TimelinePart> split(List<ActionItemView> items, LocalDate today) {
		BigDecimal total = value(items.stream()
				.filter(item -> Arrays.stream(DeadlineWindow.values()).anyMatch(w -> w.includes(item.daysLeft())))
				.toList());
		return Arrays.stream(DeadlineWindow.values()).map(window -> {
			List<ActionItemView> inWindow = items.stream().filter(item -> window.includes(item.daysLeft())).toList();
			BigDecimal value = value(inWindow);
			int percent = total.signum() == 0 ? 0
					: value.multiply(BigDecimal.valueOf(100)).divide(total, 0, RoundingMode.HALF_UP).intValue();
			return new TimelinePart(window, today.plusDays(window.getFirstDay()), today.plusDays(window.getLastDay()),
					inWindow, value, percent);
		}).toList();
	}

	private static BigDecimal value(List<ActionItemView> items) {
		return items.stream().map(item -> item.batch().totalCost()).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	public String footText() {
		return items.isEmpty() ? "Nothing due" : DashboardView.batches(items.size());
	}

}
