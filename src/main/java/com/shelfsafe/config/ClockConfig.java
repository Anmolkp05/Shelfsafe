package com.shelfsafe.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

	public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

	/** "Today" always means today in India, wherever the server runs. Tests replace this with a fixed clock. */
	@Bean
	Clock clock() {
		return Clock.system(INDIA);
	}

}
