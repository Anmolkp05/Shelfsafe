package com.shelfsafe.entity;

public enum BatchStatus {

	EXPIRED("Expired", "status-expired"),
	RETURN_DUE("Return due", "status-due"),
	RETURN_MISSED("Return missed", "status-missed"),
	NEAR_EXPIRY("Near expiry", "status-near"),
	OK("OK", "status-ok"),
	NONE_LEFT("None left", "status-none"),
	DISPOSED("Disposed", "status-disposed");

	private final String label;

	private final String badgeClass;

	BatchStatus(String label, String badgeClass) {
		this.label = label;
		this.badgeClass = badgeClass;
	}

	public String getLabel() {
		return label;
	}

	public String getBadgeClass() {
		return badgeClass;
	}

}
