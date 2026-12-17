package com.shelfsafe.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.shelfsafe.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(HomeController.class)
@Import(SecurityConfig.class)
class HomeControllerTest {

	@Autowired
	MockMvc mvc;

	/** SecurityConfig needs one, but these tests never log in. */
	@MockitoBean
	AuthenticationFailureHandler loginFailureHandler;

	@Test
	void homePageIsPublicAndUsesTheLayout() throws Exception {
		mvc.perform(get("/"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("<title>Home - ShelfSafe</title>")))
				.andExpect(content().string(containsString("/webjars/bootstrap/")));
	}

	@Test
	void visitorsCanRegisterOrLogIn() throws Exception {
		assertThat(home(mvc.perform(get("/")))).contains("Register your shop", "href=\"/login\"", "Example data")
				.doesNotContain("href=\"/dashboard\"", "Log out");
	}

	@Test
	void loggedInPeopleSeeOpenDashboardInstead() throws Exception {
		assertThat(home(mvc.perform(get("/").with(user("asha@shop.in"))))).contains("Open dashboard", "href=\"/dashboard\"")
				.doesNotContain("href=\"/register\"", "href=\"/login\"");
	}

	@ParameterizedTest
	@ValueSource(strings = { "app.css", "icon.svg", "fonts/figtree-latin-wght-normal.woff2",
			"fonts/figtree-latin-ext-wght-normal.woff2" })
	void stylesAndFontOpenWithoutLogin(String file) throws Exception {
		mvc.perform(get("/webjars/shelfsafe/" + file)).andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-cache"));
	}

	@Test
	void unlistedPagesAskForLogin() throws Exception {
		mvc.perform(get("/some-new-page")).andExpect(redirectedUrl("/login"));
	}

	private static String home(ResultActions result) throws Exception {
		return result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

}
