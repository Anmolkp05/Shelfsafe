package com.shelfsafe.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lets the hosting service check that the app is running. It is public, so it says nothing else. It does not ask the
 * database, because a short database problem should not make the host restart the app.
 */
@RestController
class HealthController {

	@GetMapping(path = "/health", produces = MediaType.TEXT_PLAIN_VALUE)
	String health() {
		return "OK";
	}

}
