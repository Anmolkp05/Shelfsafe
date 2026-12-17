package com.shelfsafe.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.support.SimpleTriggerContext;

/** Checks when the job would run, without waiting and without a database. */
class DailyFlagScheduleTest {

	private final DailyFlagJob job = mock(DailyFlagJob.class);

	private final ApplicationContextRunner app = new ApplicationContextRunner()
			.withBean(DailyFlagJob.class, () -> job)
			.withUserConfiguration(DailyFlagSchedule.class);

	@Test
	void runsAtSixInTheMorningIndiaTime() throws IOException {
		app.withPropertyValues(realSettings()).run(context -> {
			var tasks = context.getBean(ScheduledAnnotationBeanPostProcessor.class).getScheduledTasks();
			assertThat(tasks).hasSize(1);
			var trigger = ((CronTask) tasks.iterator().next().getTask()).getTrigger();

			// India is 5 hours 30 minutes ahead of UTC, so 6:00 AM in India is 00:30 UTC.
			assertThat(nextRun(trigger, "2027-01-01T00:29:59Z")).isEqualTo("2027-01-01T00:30:00Z");
			assertThat(nextRun(trigger, "2027-01-01T00:30:00Z")).isEqualTo("2027-01-02T00:30:00Z");
		});
	}

	@Test
	void runsOnceWhenTheAppStarts() throws IOException {
		app.withPropertyValues(realSettings()).run(context -> {
			verifyNoInteractions(job);

			context.publishEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0],
					context.getSourceApplicationContext(), Duration.ZERO));

			verify(job).run();
		});
	}

	@Test
	void canBeTurnedOff() {
		app.withPropertyValues("shelfsafe.daily-job.enabled=false")
				.run(context -> assertThat(context).doesNotHaveBean(DailyFlagSchedule.class));
	}

	private static Instant nextRun(Trigger trigger, String lastRun) {
		Instant last = Instant.parse(lastRun);
		return trigger.nextExecution(new SimpleTriggerContext(last, last, last));
	}

	/** The settings the real app uses, not the ones for tests. */
	private static String[] realSettings() throws IOException {
		Properties settings = PropertiesLoaderUtils.loadProperties(
				new FileSystemResource("src/main/resources/application.properties"));
		return new String[] {
				"shelfsafe.daily-job.enabled=" + settings.getProperty("shelfsafe.daily-job.enabled"),
				"shelfsafe.daily-job.cron=" + settings.getProperty("shelfsafe.daily-job.cron") };
	}

}
