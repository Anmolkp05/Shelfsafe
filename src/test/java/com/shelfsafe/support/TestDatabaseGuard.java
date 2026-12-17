package com.shelfsafe.support;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Stops any Spring test that is not pointed at shelfsafe_test.
 * It runs before beans are created, so before any connection or Flyway migration.
 * Registered for all tests in META-INF/spring.factories.
 */
public class TestDatabaseGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {

	private static final Pattern TEST_DATABASE_URL =
			Pattern.compile("jdbc:mysql://localhost:3306/shelfsafe_test(\\?.*)?");

	/** Every setting that could choose the database. */
	private static final List<String> URL_PROPERTIES = List.of(
			"spring.datasource.url", "spring.datasource.hikari.jdbc-url", "spring.flyway.url");

	@Override
	public void initialize(ConfigurableApplicationContext context) {
		for (String property : URL_PROPERTIES) {
			String url = context.getEnvironment().getProperty(property);
			if (url != null && !isTestDatabase(url)) {
				throw new IllegalStateException(
						"Tests may only use the shelfsafe_test database. Check the setting " + property);
			}
		}
	}

	static boolean isTestDatabase(String url) {
		return TEST_DATABASE_URL.matcher(url).matches();
	}

}
