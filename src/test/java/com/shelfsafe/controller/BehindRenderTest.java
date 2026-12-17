package com.shelfsafe.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.shelfsafe.dto.RegistrationForm;
import com.shelfsafe.service.RegistrationService;
import com.shelfsafe.support.ProdProfile;
import com.shelfsafe.support.SettableClock;
import com.shelfsafe.support.TestDatabase;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Sends real requests to a real server with the prod settings, because the proxy headers are read before Spring starts.
 * Each request has the headers that Render adds. This test plays the part of Render's proxy.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ProdProfile
@Import(LoginLimitTest.TestClock.class)
class BehindRenderTest {

	private static final String EMAIL = "asha@shop.in";

	private static final String PASSWORD = "test-pass-123";

	private static final String WRONG = "wrong-pass-789";

	private static final String VISITOR = "203.0.113.7";

	@LocalServerPort
	int port;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	HikariDataSource dataSource;

	@Autowired
	RegistrationService registrationService;

	@Autowired
	SettableClock clock;

	private final HttpClient browser = HttpClient.newHttpClient();

	@BeforeEach
	void registerShop() {
		TestDatabase.clear(jdbc);
		registrationService.register(new RegistrationForm("Asha Stores", "", "Asha", EMAIL, PASSWORD, PASSWORD));
		clock.moveForward(Duration.ofHours(1)); // forgets the attempts of the test before
	}

	/** Cloudflare adds the real address after whatever the visitor sent, so only the first one can be faked. */
	@Test
	void fakedAddressesDoNotGiveMoreAttempts() throws Exception {
		for (int i = 1; i <= 5; i++) {
			assertThat(login(WRONG, VISITOR, "198.51.100." + i)).endsWith("/login?error");
		}

		assertThat(login(PASSWORD, VISITOR, "198.51.100.6")).as("still blocked").endsWith("/login?error");
		assertThat(login(PASSWORD, VISITOR, "10.0.0.1")).as("a private address").endsWith("/login?error");
	}

	@Test
	void visitorsWithDifferentRealAddressesAreCountedSeparately() throws Exception {
		for (int i = 0; i < 5; i++) {
			login(WRONG, VISITOR, "198.51.100.1");
		}

		assertThat(login(PASSWORD, "203.0.113.8", "198.51.100.1")).endsWith("/dashboard");
	}

	@Test
	void sessionCookieAndRedirectsUseHttps() throws Exception {
		HttpResponse<String> page = send(request("/login", VISITOR, "198.51.100.1"));
		assertThat(page.headers().firstValue("Set-Cookie")).hasValueSatisfying(
				cookie -> assertThat(cookie).contains("JSESSIONID=", "; Secure", "; HttpOnly", "; SameSite=Lax"));
		assertThat(page.headers().firstValue("Strict-Transport-Security")).isPresent();

		assertThat(login(PASSWORD, VISITOR, "198.51.100.1")).startsWith("https://").endsWith("/dashboard");
	}

	@Test
	void healthPageSaysOnlyOkAndStartsNoSession() throws Exception {
		HttpResponse<String> health = send(HttpRequest.newBuilder(uri("/health")));

		assertThat(health.statusCode()).isEqualTo(200);
		assertThat(health.body()).isEqualTo("OK");
		assertThat(health.headers().map()).doesNotContainKeys("set-cookie", "server", "x-powered-by");
	}

	/** Asks for every detail that Spring Boot could show, as a page and as JSON. */
	@Test
	void errorsShowNoDetails() throws Exception {
		String badRequest = "/webjars/%2e%2e/missing?trace=true&message=true&errors=true&exception=true";
		String missing = "/webjars/missing.css?trace=true&message=true&errors=true&exception=true";
		for (String path : new String[] { badRequest, missing }) {
			for (String type : new String[] { "text/html", "application/json" }) {
				HttpResponse<String> error = send(request(path, VISITOR, "198.51.100.1").header("Accept", type));
				assertThat(error.statusCode()).isBetween(400, 499);
				assertThat(error.body()).doesNotContainIgnoringCase("exception", "org.springframework", "java.",
						"\"trace\"", "\"message\"", "apache");
			}
		}
	}

	@Test
	void poolIsSmallAndReplacesConnectionsBeforeTidbDropsThem() throws Exception {
		assertThat(dataSource.getMaximumPoolSize()).isEqualTo(5);
		assertThat(Duration.ofMillis(dataSource.getMaxLifetime())).isLessThan(Duration.ofSeconds(340));
		try (Connection connection = dataSource.getConnection()) {
			assertThat(connection.getTransactionIsolation()).isEqualTo(Connection.TRANSACTION_READ_COMMITTED);
		}
	}

	/** TiDB Cloud can close a connection while it waits in the pool. The next visitor must not notice. */
	@Test
	void closedIdleConnectionsAreReplacedWithoutAnError() throws Exception {
		try (Connection other = dataSource.getConnection()) {
			long closed;
			try (Connection connection = dataSource.getConnection()) {
				closed = connectionId(connection);
			}
			try (Statement statement = other.createStatement()) {
				statement.execute("KILL " + closed);
			}
			Thread.sleep(600); // the pool trusts a connection that was used less than half a second ago

			List<Connection> all = new ArrayList<>();
			try {
				while (all.size() < dataSource.getMaximumPoolSize() - 1) {
					all.add(dataSource.getConnection());
				}
				for (Connection connection : all) {
					assertThat(connectionId(connection)).isNotEqualTo(closed);
				}
			}
			finally {
				for (Connection connection : all) {
					connection.close();
				}
			}
		}
	}

	private static long connectionId(Connection connection) throws SQLException {
		try (Statement statement = connection.createStatement();
				ResultSet result = statement.executeQuery("SELECT CONNECTION_ID()")) {
			result.next();
			return result.getLong(1);
		}
	}

	/** Logs in as a new visitor and returns the address of the next page. */
	private String login(String password, String realAddress, String fakeAddress) throws Exception {
		HttpResponse<String> page = send(request("/login", realAddress, fakeAddress));
		Matcher token = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(page.body());
		assertThat(token.find()).isTrue();
		String cookie = page.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
		String form = "email=" + encode(EMAIL) + "&password=" + encode(password) + "&_csrf=" + encode(token.group(1));
		HttpResponse<String> result = send(request("/login", realAddress, fakeAddress).header("Cookie", cookie)
				.header("Content-Type", "application/x-www-form-urlencoded").POST(BodyPublishers.ofString(form)));
		assertThat(result.statusCode()).isEqualTo(302);
		return result.headers().firstValue("Location").orElseThrow();
	}

	/** The headers as the app receives them on Render when a visitor sends every address header they can. */
	private HttpRequest.Builder request(String path, String realAddress, String fakeAddress) {
		return HttpRequest.newBuilder(uri(path))
				.header("X-Forwarded-For", fakeAddress + ", " + realAddress + ", 172.71.0.1, 10.1.2.3")
				.header("X-Real-IP", fakeAddress)
				.header("Forwarded", "for=" + fakeAddress)
				.header("CF-Connecting-IP", realAddress)
				.header("X-Forwarded-Proto", "https");
	}

	private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
		return browser.send(request.build(), BodyHandlers.ofString());
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

}
