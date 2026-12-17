package com.shelfsafe.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

class TestDatabaseGuardTest {

	@ParameterizedTest
	@ValueSource(strings = {
			"jdbc:mysql://localhost:3306/shelfsafe_test",
			"jdbc:mysql://localhost:3306/shelfsafe_test?useUnicode=true" })
	void allowsTestDatabase(String url) {
		assertThat(TestDatabaseGuard.isTestDatabase(url)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"jdbc:mysql://localhost:3306/shelfsafe",
			"jdbc:mysql://localhost:3306/shelfsafe?name=shelfsafe_test",
			"jdbc:mysql://localhost:3306/shelfsafe_test2",
			"jdbc:mysql://example.com:3306/shelfsafe_test" })
	void rejectsAnyOtherDatabase(String url) {
		assertThat(TestDatabaseGuard.isTestDatabase(url)).isFalse();
	}

	/** Uses an app with no database beans, so nothing can connect even if the guard breaks. */
	@ParameterizedTest
	@ValueSource(strings = { "spring.datasource.url", "spring.datasource.hikari.jdbc-url", "spring.flyway.url" })
	void stopsStartupWhenPointedAtRealDatabase(String property) {
		var app = new SpringApplicationBuilder(EmptyApp.class).web(WebApplicationType.NONE);

		assertThatThrownBy(() -> app.run("--" + property + "=jdbc:mysql://localhost:3306/shelfsafe"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("shelfsafe_test")
				.hasMessageContaining(property);
	}

	@Test
	void letsStartupContinueWithTestSettings() {
		var app = new SpringApplicationBuilder(EmptyApp.class).web(WebApplicationType.NONE);

		try (var context = app.run()) {
			assertThat(context.isRunning()).isTrue();
		}
	}

	static class EmptyApp {
	}

}
