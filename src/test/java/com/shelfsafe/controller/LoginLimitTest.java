package com.shelfsafe.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.shelfsafe.dto.RegistrationForm;
import com.shelfsafe.repository.UserRepository;
import com.shelfsafe.service.RegistrationService;
import com.shelfsafe.support.SettableClock;
import com.shelfsafe.support.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.WebAttributes;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Tests the login limit from the web request down, with a clock that moves only when a test says so. */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE) // its failure report would print submitted passwords
@Import(LoginLimitTest.TestClock.class)
class LoginLimitTest {

	private static final String EMAIL = "asha@shop.in";

	private static final String PASSWORD = "test-pass-123";

	private static final String WRONG = "wrong-pass-789";

	private static final String IP = "10.0.0.1";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	RegistrationService registrationService;

	@Autowired
	SettableClock clock;

	@MockitoSpyBean
	UserRepository users;

	private MockHttpSession session = new MockHttpSession();

	@BeforeEach
	void registerShop() {
		TestDatabase.clear(jdbc);
		registrationService.register(new RegistrationForm("Asha Stores", "", "Asha", EMAIL, PASSWORD, PASSWORD));
		clock.moveForward(Duration.ofHours(1)); // forgets the attempts of the test before
	}

	/** The same steps and the same messages for a registered and an unknown email. */
	@ParameterizedTest
	@ValueSource(strings = { EMAIL, "nobody@shop.in" })
	void messagesAreTheSameWhetherOrNotTheEmailExists(String email) throws Exception {
		assertThat(messageAfterWrongLogin(email)).isEqualTo("Wrong email or password.");
		assertThat(messageAfterWrongLogin(email)).isEqualTo("Wrong email or password.");
		assertThat(messageAfterWrongLogin(email)).isEqualTo("Wrong email or password. 2 tries left.");
		assertThat(messageAfterWrongLogin(email)).isEqualTo("Wrong email or password. 1 try left.");
		assertThat(messageAfterWrongLogin(email)).isEqualTo("Too many wrong attempts. Try again in 0:30");

		clock.moveForward(Duration.ofSeconds(10));
		assertThat(messageAfterWrongLogin(email)).isEqualTo("Too many wrong attempts. Try again in 0:20");
		clock.moveForward(Duration.ofSeconds(20));
		assertThat(message(loginPage())).isEqualTo("You can try again now.");

		assertThat(messageAfterWrongLogin(email)).isEqualTo("Wrong email or password. 4 tries left.");
		for (int i = 0; i < 4; i++) {
			login(email, WRONG, IP);
		}
		assertThat(message(loginPage())).isEqualTo("Too many wrong attempts. Try again in 1:00");
	}

	@Test
	void passwordIsNotCheckedDuringABlock() throws Exception {
		failTimes(5, EMAIL);
		clearInvocations(users);

		clock.moveForward(Duration.ofSeconds(30).minusMillis(1));
		login(EMAIL, PASSWORD, IP).andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
		verify(users, never()).findByEmail(any());

		clock.moveForward(Duration.ofMillis(1));
		login(EMAIL, PASSWORD, IP).andExpect(authenticated()).andExpect(redirectedUrl("/dashboard"));
	}

	@Test
	void refreshingCannotShortenTheWait() throws Exception {
		failTimes(5, EMAIL);

		for (int i = 0; i < 5; i++) {
			assertThat(loginPage()).contains("data-seconds=\"30\"", ">0:30<");
		}
		clock.moveForward(Duration.ofSeconds(12));
		assertThat(loginPage()).contains("data-seconds=\"18\"", ">0:18<");
	}

	@Test
	void blockedPageWorksWithoutJavaScriptAndForScreenReaders() throws Exception {
		failTimes(5, EMAIL);
		String page = loginPage();

		// The script turns the button off. Without it, the form can still be sent.
		assertThat(page).contains("/webjars/shelfsafe/login-wait.js").doesNotContain("disabled");
		// Only the empty "ready" message is announced when it changes. The ticking time is not.
		assertThat(page).contains("<strong role=\"timer\" aria-live=\"off\">0:30</strong>",
				"id=\"login-ready\" role=\"status\"></div>", "aria-describedby=\"login-wait-in-words\"",
				"Try again in 30 seconds.").doesNotContain("role=\"alert\"");
		mvc.perform(get("/webjars/shelfsafe/login-wait.js")).andExpect(status().isOk());
	}

	@Test
	void anotherVisitorSeesNothingAboutTheseAttempts() throws Exception {
		failTimes(5, EMAIL);
		session = new MockHttpSession();

		assertThat(message(loginPage())).isEqualTo("Wrong email or password.");
	}

	@Test
	void sessionKeepsAShortEmailAndNoPassword() throws Exception {
		login("x".repeat(5_000), WRONG, IP);

		assertThat((String) session.getAttribute("loginEmail")).hasSize(254);
		assertThat(session.getAttribute(WebAttributes.AUTHENTICATION_EXCEPTION)).isNull();
	}

	@Test
	void ownerCanStillLogInFromAnotherAddress() throws Exception {
		failTimes(5, EMAIL);

		login(EMAIL, PASSWORD, "10.0.0.2").andExpect(authenticated());
		session = new MockHttpSession();
		login(EMAIL, PASSWORD, IP).andExpect(unauthenticated()); // and that did not unblock this one
	}

	@Test
	void successfulLoginResetsTheCountAndTheWait() throws Exception {
		failTimes(5, EMAIL);
		clock.moveForward(Duration.ofSeconds(30));
		failTimes(4, EMAIL);
		login(EMAIL, PASSWORD, IP).andExpect(authenticated());
		session = new MockHttpSession();

		failTimes(5, EMAIL);
		assertThat(message(loginPage())).isEqualTo("Too many wrong attempts. Try again in 0:30");
	}

	@Test
	void fakeForwardedHeaderDoesNotGiveMoreAttempts() throws Exception {
		failTimes(5, EMAIL);

		mvc.perform(post("/login").with(csrf()).header("X-Forwarded-For", "10.9.9.9").remoteAddress(IP)
				.param("email", EMAIL).param("password", PASSWORD)).andExpect(unauthenticated());
	}

	/** MySQL treats these as equal to asha@shop.in, so each one would otherwise get 5 more attempts. */
	@ParameterizedTest
	@ValueSource(strings = { "\u00e4sha@shop.in", "\uff41sha@shop.in", "asha\u200b@shop.in" })
	void anotherSpellingOfTheEmailIsNotTheSameAccount(String spelling) throws Exception {
		assertThat(users.findByEmail(spelling)).as("MySQL finds Asha").isPresent();

		login(spelling, PASSWORD, IP).andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
	}

	@Test
	void databaseProblemIsNotCountedAsAWrongAttempt() throws Exception {
		doThrow(new DataAccessResourceFailureException("down")).when(users).findByEmail(any());
		for (int i = 0; i < 6; i++) {
			login(EMAIL, PASSWORD, IP).andExpect(unauthenticated());
		}
		reset(users);

		login(EMAIL, PASSWORD, IP).andExpect(authenticated());
	}

	private void failTimes(int times, String email) throws Exception {
		for (int i = 0; i < times; i++) {
			login(email, WRONG, IP).andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
		}
	}

	private ResultActions login(String email, String password, String ipAddress) throws Exception {
		return mvc.perform(post("/login").with(csrf()).session(session).remoteAddress(ipAddress)
				.param("email", email).param("password", password));
	}

	private String messageAfterWrongLogin(String email) throws Exception {
		login(email, WRONG, IP).andExpect(unauthenticated()).andExpect(redirectedUrl("/login?error"));
		return message(loginPage());
	}

	/** Opens the page again, as a refresh does. */
	private String loginPage() throws Exception {
		return mvc.perform(get("/login?error").session(session).remoteAddress(IP))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	/** The words a person sees in the message boxes. */
	private static String message(String page) {
		return Pattern.compile("<div class=\"alert.*?</div>", Pattern.DOTALL).matcher(page).results()
				.map(box -> box.group().replaceAll("<[^>]*>", "")).collect(Collectors.joining(" "))
				.replaceAll("\\s+", " ").strip();
	}

	@TestConfiguration
	static class TestClock {

		@Bean
		@Primary
		SettableClock settableClock() {
			return new SettableClock();
		}

	}

}
