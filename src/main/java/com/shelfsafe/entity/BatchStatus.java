package com.shelfsafe.entity;

public enum BatchStatus {

	EXPIRED("Expired", "text-bg-danger"),
	RETURN_DUE("Return due", "text-bg-primary"),
	RETURN_MISSED("Return missed", "text-bg-dark"),
	NEAR_EXPIRY("Near expiry", "text-bg-warning"),
	OK("OK", "text-bg-success"),
	DISPOSED("Disposed", "text-bg-secondary");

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
