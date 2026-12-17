package com.shelfsafe.job;

import com.shelfsafe.config.ClockConfig;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Decides when the daily job runs. Tests turn this whole class off, so the job never starts by itself there. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty("shelfsafe.daily-job.enabled")
class DailyFlagSchedule {

	private final DailyFlagJob job;

	DailyFlagSchedule(DailyFlagJob job) {
		this.job = job;
	}

	@Scheduled(cron = "${shelfsafe.daily-job.cron}", zone = ClockConfig.INDIA_ZONE)
	void runEveryDay() {
		job.run();
	}

	/** Catches up if the computer was off at the scheduled time. */
	@EventListener(ApplicationReadyEvent.class)
	void runWhenAppStarts() {
		job.run();
	}

}
