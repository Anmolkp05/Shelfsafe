package com.shelfsafe.entity;

public enum ClaimStatus {

	PENDING("Pending", "status-pending"),
	PAID("Paid", "status-paid"),
	REJECTED("Rejected", "status-rejected");

	private final String label;

	private final String badgeClass;

	ClaimStatus(String label, String badgeClass) {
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
