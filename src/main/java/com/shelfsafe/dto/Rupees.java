package com.shelfsafe.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Shows money the Indian way, such as ₹1,23,456.00. Java's own formatter would give ₹123,456.00. */
public final class Rupees {

	private Rupees() {
	}

	public static String format(BigDecimal amount) {
		String[] parts = amount.setScale(2, RoundingMode.HALF_UP).toPlainString().split("\\.");
		return "₹" + parts[0].replaceAll("(?<=\\d)(?=(\\d\\d)+\\d$)", ",") + "." + parts[1];
	}

}
