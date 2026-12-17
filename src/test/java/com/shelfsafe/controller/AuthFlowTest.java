package com.shelfsafe.controller;

import static com.shelfsafe.support.TestDatabase.count;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.shelfsafe.support.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** Tests register, login and logout from the web request down to shelfsafe_test, with detailed logging on. */
@SpringBootTest(properties = {
		"logging.level.org.springframework.web=debug",
		"logging.level.org.springframework.test.web.servlet=debug",
		"logging.level.org.springframework.security=debug",
		"logging.level.org.hibernate.SQL=debug" })
@AutoConfigureMockMvc(print = MockMvcPrint.NONE) // its failure report would print submitted passwords
@ExtendWith(OutputCaptureExtension.class)
class AuthFlowTest {

	private static final String EMAIL = "asha@shop.in";

	private static final String PASSWORD = "test-pass-123";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	PasswordEncoder passwordEncoder;

	@BeforeEach
	void clearTables() {
		TestDatabase.clear(jdbc);
	}

	@Test
	void registerThenLoginOpensOwnDashboard() throws Exception {
		register(EMAIL, PASSWORD, PASSWORD).andExpect(redirectedUrl("/login?registered"));

		MvcResult login = login("ASHA@shop.in", PASSWORD)
				.andExpect(authenticated().withUsername(EMAIL))
				.andExpect(redirectedUrl("/dashboard"))
				.andReturn();

		mvc.perform(get("/dashboard").session(sessionOf(login)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Asha Stores")));
	}

	@Test
	void storesOnlyBCryptHash() throws Exception {
		register(EMAIL, PASSWORD, PASSWORD);

		String stored = storedHash();
		assertThat(stored).startsWith("$2").isNotEqualTo(PASSWORD);
		assertThat(passwordEncoder.matches(PASSWORD, stored)).isTrue();
	}

	@Test
	void passwordsAndHashesAreNeverLogged(CapturedOutput output) throws Exception {
		register(EMAIL, PASSWORD, "different-456");
		register(EMAIL, PASSWORD, PASSWORD);
		register(EMAIL, PASSWORD, PASSWORD);
		login(EMAIL, "wrong-pass-789");
		login(EMAIL, PASSWORD);

		assertThat(output.getAll())
				.contains("POST \"/register\", parameters={masked}") // proves that detailed logging was on
				.doesNotContain(PASSWORD, "different-456", "wrong-pass-789", storedHash());
	}

	@Test
	void showsClearMessageWhenEmailIsAlreadyRegistered() throws Exception {
		register(EMAIL, PASSWORD, PASSWORD);

		register("ASHA@SHOP.IN", "another-pass-1", "another-pass-1")
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("This email is already registered")))
				.andExpect(content().string(not(containsString("another-pass-1"))));

		assertThat(count(jdbc, "users")).isEqualTo(1);
		assertThat(count(jdbc, "shops")).isEqualTo(1);
	}

	@Test
	void rejectsPasswordsThatDoNotMatch() throws Exception {
		register(EMAIL, PASSWORD, "different-456")
				.andExpect(content().string(containsString("Passwords do not match")));

		assertThat(count(jdbc, "users")).isZero();
	}

	@ParameterizedTest
	@ValueSource(ints = { 7, 73 })
	void rejectsPasswordsThatAreTooShortOrTooLong(int length) throws Exception {
		String password = "x".repeat(length);

		register(EMAIL, password, password)
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("invalid-feedback\">Password ")));

		assertThat(count(jdbc, "users")).isZero();
	}

	@Test
	void wrongEmailAndWrongPasswordLookTheSame() throws Exception {
		register(EMAIL, PASSWORD, PASSWORD);

		login(EMAIL, "wrong-pass-789").andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
		login("nobody@shop.in", PASSWORD).andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));

		mvc.perform(get("/login?error"))
				.andExpect(content().string(containsString("Wrong email or password.")));
	}

	@ParameterizedTest
	@ValueSource(strings = { "/register", "/login", "/logout" })
	void formsWithoutCsrfTokenAreRejected(String path) throws Exception {
		register(EMAIL, PASSWORD, PASSWORD);

		mvc.perform(post(path).param("email", EMAIL).param("password", PASSWORD))
				.andExpect(status().isForbidden())
				.andExpect(unauthenticated());
	}

	@ParameterizedTest
	@ValueSource(strings = { "/register", "/login" })
	void formsIncludeCsrfToken(String path) throws Exception {
		mvc.perform(get(path))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("name=\"_csrf\"")));
	}

	@Test
	void logoutEndsTheSession() throws Exception {
		register(EMAIL, PASSWORD, PASSWORD);
		MockHttpSession session = sessionOf(login(EMAIL, PASSWORD).andReturn());

		mvc.perform(post("/logout").session(session).with(csrf()))
				.andExpect(redirectedUrl("/login?logout"))
				.andExpect(unauthenticated());

		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void dashboardSendsVisitorsToLogin() throws Exception {
		mvc.perform(get("/dashboard")).andExpect(redirectedUrl("/login"));
	}

	private ResultActions register(String email, String password, String confirmPassword) throws Exception {
		return mvc.perform(post("/register").with(csrf())
				.param("shopName", "Asha Stores")
				.param("phone", "")
				.param("fullName", "Asha")
				.param("email", email)
				.param("password", password)
				.param("confirmPassword", confirmPassword));
	}

	private ResultActions login(String email, String password) throws Exception {
		return mvc.perform(post("/login").with(csrf()).param("email", email).param("password", password));
	}

	private String storedHash() {
		return jdbc.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, EMAIL);
	}

	private static MockHttpSession sessionOf(MvcResult result) {
		return (MockHttpSession) result.getRequest().getSession();
	}

}
