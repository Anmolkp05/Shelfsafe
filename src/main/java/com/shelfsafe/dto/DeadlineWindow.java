package com.shelfsafe.dto;

/** The four parts of the dashboard's 30-day timeline. The nearer the deadline, the stronger the colour. */
public enum DeadlineWindow {

	URGENT("Days 0 – 7", "Urgent", 0, 7, "tone-red"),
	SOON("Days 8 – 14", "Soon", 8, 14, "tone-amber"),
	WATCH("Days 15 – 21", "Watch", 15, 21, "tone-neutral"),
	EARLY("Days 22 – 30", "Early", 22, 30, "tone-green");

	private final String title;

	private final String label;

	private final int firstDay;

	private final int lastDay;

	private final String badgeClass;

	DeadlineWindow(String title, String label, int firstDay, int lastDay, String badgeClass) {
		this.title = title;
		this.label = label;
		this.firstDay = firstDay;
		this.lastDay = lastDay;
		this.badgeClass = badgeClass;
	}

	/** Today is day 0 and belongs to the first part. Expired stock and later deadlines belong to none. */
	public boolean includes(long daysLeft) {
		return daysLeft >= firstDay && daysLeft <= lastDay;
	}

	public String getTitle() {
		return title;
	}

	public String getLabel() {
		return label;
	}

	public int getFirstDay() {
		return firstDay;
	}

	public int getLastDay() {
		return lastDay;
	}

	public String getBadgeClass() {
		return badgeClass;
	}

}
