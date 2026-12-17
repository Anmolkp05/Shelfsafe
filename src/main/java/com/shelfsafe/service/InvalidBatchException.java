package com.shelfsafe.service;

/** A batch rule was broken. The message is written for the user. */
public class InvalidBatchException extends RuntimeException {

	/** The form field to mark, or null when the problem isn't about one field. */
	private final String field;

	public InvalidBatchException(String field, String message) {
		super(message);
		this.field = field;
	}

	public String getField() {
		return field;
	}

}
