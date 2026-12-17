package com.shelfsafe.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.shelfsafe.support.SettableClock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LoginAttemptsTest {

	private static final String EMAIL = "asha@shop.in";

	private static final String IP = "10.0.0.1";

	private final SettableClock clock = new SettableClock();

	private final LoginAttempts attempts = new LoginAttempts(clock, 3);

	@Test
	void everyFiveWrongAttemptsDoubleTheWaitUpTo15Minutes() {
		for (int seconds : new int[] { 30, 60, 120, 240, 480, 900, 900, 900 }) {
			tryTimes(5, EMAIL, IP);

			assertThat(status().timeLeft()).isEqualTo(Duration.ofSeconds(seconds));
			clock.moveForward(Duration.ofSeconds(seconds).minusMillis(1));
			assertBlocked(EMAIL, IP);
			clock.moveForward(Duration.ofMillis(1));
			assertThat(status().blocked()).isFalse();
		}
	}

	@Test
	void waitStaysAt15MinutesHoweverManyAttemptsFollow() {
		for (int round = 0; round < 100; round++) {
			tryTimes(5, EMAIL, IP);
			clock.moveForward(Duration.ofMinutes(15));
		}
		tryTimes(5, EMAIL, IP);

		assertThat(status().timeLeft()).isEqualTo(Duration.ofMinutes(15));
	}

	@Test
	void tryingDuringABlockChangesNothing() {
		tryTimes(5, EMAIL, IP);
		clock.moveForward(Duration.ofSeconds(10));
		for (int i = 0; i < 20; i++) {
			assertBlocked(EMAIL, IP);
		}
		assertThat(status()).isEqualTo(new LoginStatus(5, Duration.ofSeconds(20)));

		clock.moveForward(Duration.ofSeconds(20));
		tryTimes(5, EMAIL, IP);
		assertThat(status().timeLeft()).isEqualTo(Duration.ofMinutes(1));
	}

	@Test
	void everythingIsForgottenExactlyOneHourAfterTheLastWrongAttempt() {
		tryTimes(5, EMAIL, IP);
		clock.moveForward(Duration.ofSeconds(30));
		tryTimes(4, EMAIL, IP);

		clock.moveForward(Duration.ofHours(1).minusMillis(1));
		assertThat(status().wrongAttempts()).isEqualTo(9);
		clock.moveForward(Duration.ofMillis(1));
		assertThat(status()).isEqualTo(LoginStatus.NONE);

		tryTimes(5, EMAIL, IP);
		assertThat(status().timeLeft()).isEqualTo(Duration.ofSeconds(30));
	}

	@Test
	void slowGuessingStillCounts() {
		for (int i = 0; i < 4; i++) {
			tryTimes(1, EMAIL, IP);
			clock.moveForward(Duration.ofMinutes(59));
		}
		tryTimes(1, EMAIL, IP);

		assertBlocked(EMAIL, IP);
	}

	@Test
	void onlyTheSameEmailAndAddressTogetherAreBlocked() {
		tryTimes(5, EMAIL, IP);

		assertBlocked(" ASHA@Shop.in ", IP);
		tryTimes(1, "ravi@shop.in", IP);
		tryTimes(1, EMAIL, "10.0.0.2");
	}

	@Test
	void resetClearsTheWaitsOfOnlyItsOwnPair() {
		tryTimes(5, EMAIL, IP);
		tryTimes(5, "ravi@shop.in", IP);
		clock.moveForward(Duration.ofSeconds(29));

		attempts.reset("ravi@shop.in", IP);

		tryTimes(5, "ravi@shop.in", IP);
		assertThat(attempts.status("ravi@shop.in", IP).timeLeft()).isEqualTo(Duration.ofSeconds(30));
		assertBlocked(EMAIL, IP);
	}

	@Test
	void attemptTakenBackDoesNotCount() {
		tryTimes(5, EMAIL, IP);
		attempts.takeBack(EMAIL, IP);

		tryTimes(1, EMAIL, IP);
		assertBlocked(EMAIL, IP);
	}

	@Test
	void takingBackTheFirstAttemptAfterAWaitDoesNotStartTheWaitAgain() {
		tryTimes(5, EMAIL, IP);
		clock.moveForward(Duration.ofMinutes(2));
		tryTimes(1, EMAIL, IP);

		attempts.takeBack(EMAIL, IP);

		assertThat(status()).isEqualTo(new LoginStatus(5, Duration.ZERO));
		tryTimes(1, EMAIL, IP);
	}

	@Test
	void remembersOnlyTheNewestPairsWhenFull() {
		tryTimes(4, "oldest@shop.in", IP);
		tryTimes(5, EMAIL, IP);
		tryTimes(1, "b@shop.in", IP);
		tryTimes(1, "oldest@shop.in", IP); // now the newest, with 5 attempts
		tryTimes(1, "c@shop.in", IP);

		assertThat(attempts.size()).isEqualTo(3);
		assertBlocked("oldest@shop.in", IP);
		tryTimes(1, EMAIL, IP); // was the oldest, so it was forgotten
		assertThat(attempts.size()).isEqualTo(3);
	}

	@Test
	void oldPairsLeaveTheMemory() {
		tryTimes(1, "a@shop.in", IP);
		tryTimes(1, "b@shop.in", IP);
		clock.moveForward(Duration.ofHours(1));
		tryTimes(1, "c@shop.in", IP);

		assertThat(attempts.size()).isEqualTo(1);
	}

	@Test
	void veryLongEmailsAreCutBeforeTheyAreRemembered() {
		tryTimes(3, "x".repeat(100_000) + "1", IP);
		tryTimes(2, "x".repeat(100_000) + "2", IP);

		assertThat(attempts.size()).isEqualTo(1);
		assertBlocked("x".repeat(254), IP);
	}

	@Test
	void guessesAtTheSameMomentCannotPassTheLimit() throws Exception {
		CountDownLatch go = new CountDownLatch(1);
		Callable<Boolean> guess = () -> {
			go.await();
			return attempts.start(EMAIL, IP);
		};
		int allowed = 0;
		try (var threads = Executors.newFixedThreadPool(30)) {
			List<Future<Boolean>> results = new ArrayList<>();
			for (int i = 0; i < 30; i++) {
				results.add(threads.submit(guess));
			}
			go.countDown();
			for (Future<Boolean> result : results) {
				allowed += result.get() ? 1 : 0;
			}
		}

		assertThat(allowed).isEqualTo(5);
	}

	@ParameterizedTest
	@CsvSource({ "30000, 0:30, 30 seconds", "29001, 0:30, 30 seconds", "29000, 0:29, 29 seconds", "1, 0:01, 1 second",
			"60000, 1:00, 1 minute", "65000, 1:05, 1 minute 5 seconds", "900000, 15:00, 15 minutes" })
	void waitIsRoundedUpToWholeSeconds(long millis, String text, String words) {
		LoginStatus status = new LoginStatus(5, Duration.ofMillis(millis));

		assertThat(status.waitText()).isEqualTo(text);
		assertThat(status.waitInWords()).isEqualTo(words);
	}

	private LoginStatus status() {
		return attempts.status(EMAIL, IP);
	}

	private void assertBlocked(String email, String ipAddress) {
		assertThat(attempts.status(email, ipAddress).blocked()).isTrue();
		assertThat(attempts.start(email, ipAddress)).isFalse();
	}

	private void tryTimes(int times, String email, String ipAddress) {
		for (int i = 1; i <= times; i++) {
			assertThat(attempts.start(email, ipAddress)).as("attempt %d", i).isTrue();
		}
	}

}
