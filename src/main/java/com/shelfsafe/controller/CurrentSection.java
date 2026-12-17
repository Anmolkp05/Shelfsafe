package com.shelfsafe.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Tells every page which part of the app is open, so the top bar can show the right links and highlight one. */
@ControllerAdvice
class CurrentSection {

	/** The first part of the address: "batches" for /batches/5/edit, and empty for the home page. */
	@ModelAttribute("section")
	String section(HttpServletRequest request) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		String[] parts = path.split("/", 3);
		return parts.length > 1 ? parts[1] : "";
	}

}
