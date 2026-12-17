package com.shelfsafe.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RupeesTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			0          | ₹0.00
			45.5       | ₹45.50
			999        | ₹999.00
			1234       | ₹1,234.00
			123456.78  | ₹1,23,456.78
			12345678   | ₹1,23,45,678.00
			""")
	void usesIndianCommas(BigDecimal amount, String expected) {
		assertThat(Rupees.format(amount)).isEqualTo(expected);
	}

}
