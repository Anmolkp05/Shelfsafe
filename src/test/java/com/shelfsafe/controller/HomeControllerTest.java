package com.shelfsafe.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.shelfsafe.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HomeController.class)
@Import(SecurityConfig.class)
class HomeControllerTest {

	@Autowired
	MockMvc mvc;

	@Test
	void homePageIsPublicAndUsesTheLayout() throws Exception {
		mvc.perform(get("/"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("<title>Home - ShelfSafe</title>")))
				.andExpect(content().string(containsString("Stop losing money on expired stock")))
				.andExpect(content().string(containsString("/webjars/bootstrap/")));
	}

	@Test
	void unlistedPagesAskForLogin() throws Exception {
		mvc.perform(get("/some-new-page")).andExpect(redirectedUrl("/login"));
	}

}
