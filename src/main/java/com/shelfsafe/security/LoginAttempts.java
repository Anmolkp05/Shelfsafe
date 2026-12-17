package com.shelfsafe.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import com.shelfsafe.entity.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Counts wrong logins for each email and IP address together. Every 5 wrong attempts block that pair: first for
 * 30 seconds, then twice as long each time, up to 15 minutes. It is kept in memory only, so restarting the app
 * clears it. It never looks in the database, so it cannot show whether an email is registered.
 */
@Component
public class LoginAttempts {

	static final int TRIES = 5;

	private static final Duration FIRST_WAIT = Duration.ofSeconds(30);

	private static final Duration LONGEST_WAIT = Duration.ofMinutes(15);

	/** With no wrong attempts for this long, a pair starts again from zero. */
	private static final Duration FORGET_AFTER = Duration.ofHours(1);

	private static final int MAX_PAIRS = 10_000;

	/** The longest email a user can have. Cutting longer text keeps the memory limit real. */
	private static final int MAX_EMAIL_LENGTH = 254;

	private final Clock clock;

	private final int maxPairs;

	/** The oldest attempt is always first, because every counted attempt moves its pair to the end. */
	private final Map<Pair, Attempts> pairs = new LinkedHashMap<>();

	@Autowired
	LoginAttempts(Clock clock) {
		this(clock, MAX_PAIRS);
	}

	LoginAttempts(Clock clock, int maxPairs) {
		this.clock = clock;
		this.maxPairs = maxPairs;
	}

	/**
	 * Call before checking the password. False means the pair is blocked, and then nothing is counted. Otherwise the
	 * attempt is counted now, not after the check, so many guesses sent at the same moment cannot pass the limit.
	 */
	synchronized boolean start(String email, String ipAddress) {
		Instant now = clock.instant();
		removeOld(now);
		Pair pair = Pair.of(email, ipAddress);
		Attempts earlier = current(pair, now);
		if (earlier.isBlocked(now)) {
			return false;
		}
		pairs.remove(pair);
		if (pairs.size() >= maxPairs) {
			removeFirst();
		}
		pairs.put(pair, new Attempts(earlier.count() + 1, now, earlier.lastAt()));
		return true;
	}

	/** After a successful login. */
	synchronized void reset(String email, String ipAddress) {
		pairs.remove(Pair.of(email, ipAddress));
	}

	/** Takes back one attempt when the password could not be checked, for example because the database was down. */
	synchronized void takeBack(String email, String ipAddress) {
		pairs.computeIfPresent(Pair.of(email, ipAddress), (pair, attempts) -> attempts.count() == 1 ? null
				: new Attempts(attempts.count() - 1, attempts.previousAt(), attempts.previousAt()));
	}

	/** What the login page shows. Looking never changes anything. */
	public synchronized LoginStatus status(String email, String ipAddress) {
		Instant now = clock.instant();
		Attempts attempts = current(Pair.of(email, ipAddress), now);
		return new LoginStatus(attempts.count(), attempts.isBlocked(now)
				? Duration.between(now, attempts.blockedUntil()) : Duration.ZERO);
	}

	synchronized int size() {
		return pairs.size();
	}

	static String shorten(String email) {
		String normalized = User.normalizeEmail(email);
		return normalized.substring(0, Math.min(normalized.length(), MAX_EMAIL_LENGTH));
	}

	private Attempts current(Pair pair, Instant now) {
		Attempts attempts = pairs.get(pair);
		return attempts == null || attempts.isOld(now) ? Attempts.NONE : attempts;
	}

	private void removeOld(Instant now) {
		Iterator<Attempts> oldestFirst = pairs.values().iterator();
		while (oldestFirst.hasNext() && oldestFirst.next().isOld(now)) {
			oldestFirst.remove();
		}
	}

	private void removeFirst() {
		Iterator<Pair> oldestFirst = pairs.keySet().iterator();
		oldestFirst.next();
		oldestFirst.remove();
	}

	private record Pair(String email, String ipAddress) {

		static Pair of(String email, String ipAddress) {
			return new Pair(shorten(email), ipAddress);
		}

	}

	/** The time of the attempt before the last one is kept so that the last one can be taken back. */
	private record Attempts(int count, Instant lastAt, Instant previousAt) {

		static final Attempts NONE = new Attempts(0, Instant.EPOCH, Instant.EPOCH);

		boolean isOld(Instant now) {
			return !now.isBefore(lastAt.plus(FORGET_AFTER));
		}

		/** Only a 5th, 10th, 15th... wrong attempt starts a wait. */
		boolean isBlocked(Instant now) {
			return count > 0 && count % TRIES == 0 && now.isBefore(blockedUntil());
		}

		Instant blockedUntil() {
			int doublings = Math.min(count / TRIES - 1, 5); // 5 doublings are already more than the longest wait
			Duration wait = FIRST_WAIT.multipliedBy(1L << doublings);
			return lastAt.plus(wait.compareTo(LONGEST_WAIT) < 0 ? wait : LONGEST_WAIT);
		}

	}

}
