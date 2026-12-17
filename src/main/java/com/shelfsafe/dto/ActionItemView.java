package com.shelfsafe.dto;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Locale;

import com.shelfsafe.entity.StockBatch;

/** One batch and its next deadline, for the dashboard's timeline and its "Needs action" list. */
public record ActionItemView(BatchView batch, LocalDate deadline, long daysLeft) {

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

	/** The filter groups of the "Needs action" list. */
	public enum Kind {

		CAN_RETURN("Can return"), CANNOT_RETURN("Cannot return"), EXPIRED("Expired");

		private final String label;

		Kind(String label) {
			this.label = label;
		}

		public String getLabel() {
			return label;
		}

	}

	public static ActionItemView of(StockBatch batch, LocalDate today) {
		LocalDate deadline = batch.nextDeadline(today);
		return new ActionItemView(BatchView.of(batch, today), deadline, ChronoUnit.DAYS.between(today, deadline));
	}

	public Kind kind() {
		if (batch.expired()) {
			return Kind.EXPIRED;
		}
		return batch.claimable() ? Kind.CAN_RETURN : Kind.CANNOT_RETURN;
	}

	public String timeLeftText() {
		if (daysLeft < 0) {
			return daysLeft == -1 ? "Expired yesterday" : "Expired " + -daysLeft + " days ago";
		}
		if (daysLeft == 0) {
			return "Last day";
		}
		return daysLeft == 1 ? "1 day left" : daysLeft + " days left";
	}

	/** The same colours as the timeline: expired stock is red, and later than 30 days is grey. */
	public String timeLeftClass() {
		if (daysLeft < 0) {
			return DeadlineWindow.URGENT.getBadgeClass();
		}
		return Arrays.stream(DeadlineWindow.values()).filter(window -> window.includes(daysLeft)).findFirst()
				.orElse(DeadlineWindow.WATCH).getBadgeClass();
	}

	public String deadlineText() {
		return switch (kind()) {
			case EXPIRED -> "Expired " + dayText();
			case CANNOT_RETURN -> "Expires " + dayText();
			case CAN_RETURN -> "Return by " + dayText();
		};
	}

	public String dayText() {
		return deadline.format(DAY);
	}

}
