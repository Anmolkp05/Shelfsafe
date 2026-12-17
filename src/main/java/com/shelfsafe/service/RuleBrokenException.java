package com.shelfsafe.service;

/** A stock or claim rule was broken. The message is written for the user. */
public class RuleBrokenException extends RuntimeException {

	/** The form field to mark, or null when the problem isn't about one field. */
	private final String field;

	public RuleBrokenException(String field, String message) {
		super(message);
		this.field = field;
	}

	public String getField() {
		return field;
	}

}
