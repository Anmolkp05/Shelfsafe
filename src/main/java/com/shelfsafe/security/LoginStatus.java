package com.shelfsafe.security;

import java.time.Duration;

/** What the login page may say about the wrong attempts for one email and IP address. */
public record LoginStatus(int wrongAttempts, Duration timeLeft) {

	public static final LoginStatus NONE = new LoginStatus(0, Duration.ZERO);

	private static final int SHOW_TRIES_FROM = 3;

	public boolean blocked() {
		return timeLeft.isPositive();
	}

	/** A wait has just ended, and nobody has tried again yet. */
	public boolean waitIsOver() {
		return !blocked() && wrongAttempts > 0 && wrongAttempts % LoginAttempts.TRIES == 0;
	}

	/** Null for the first two wrong attempts. */
	public String triesLeftText() {
		if (wrongAttempts < SHOW_TRIES_FROM) {
			return null;
		}
		int left = LoginAttempts.TRIES - wrongAttempts % LoginAttempts.TRIES;
		return left == 1 ? "1 try left." : left + " tries left.";
	}

	/** Rounded up, so the page never says the wait is over before it is. */
	public long secondsLeft() {
		return timeLeft.plusMillis(999).toSeconds();
	}

	/** Such as 0:30 or 15:00. */
	public String waitText() {
		return "%d:%02d".formatted(secondsLeft() / 60, secondsLeft() % 60);
	}

	/** For screen readers, such as "1 minute 5 seconds". */
	public String waitInWords() {
		String minutes = inWords(secondsLeft() / 60, "minute");
		String seconds = inWords(secondsLeft() % 60, "second");
		return (minutes + " " + seconds).strip();
	}

	private static String inWords(long number, String unit) {
		return number == 0 ? "" : number + " " + unit + (number == 1 ? "" : "s");
	}

}
