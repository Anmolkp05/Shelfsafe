package com.shelfsafe.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

	public static final String INDIA_ZONE = "Asia/Kolkata";

	public static final ZoneId INDIA = ZoneId.of(INDIA_ZONE);

	/** "Today" always means today in India, wherever the server runs. Tests replace this with a fixed clock. */
	@Bean
	Clock clock() {
		return Clock.system(INDIA);
	}

}
