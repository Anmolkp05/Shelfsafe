package com.shelfsafe.controller;

import com.shelfsafe.service.RuleBrokenException;
import org.springframework.validation.BindingResult;

/** Shows a broken rule next to its form field, or at the top of the form when it has no field. */
final class FormErrors {

	private FormErrors() {
	}

	static void add(BindingResult errors, RuleBrokenException ex) {
		if (ex.getField() == null) {
			errors.reject("rule", ex.getMessage());
		}
		else {
			errors.rejectValue(ex.getField(), "rule", ex.getMessage());
		}
	}

}
