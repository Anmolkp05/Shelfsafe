package com.shelfsafe.entity;

public enum ClaimStatus {

	PENDING("Pending", "text-bg-warning"),
	PAID("Paid", "text-bg-success"),
	REJECTED("Rejected", "text-bg-danger");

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
