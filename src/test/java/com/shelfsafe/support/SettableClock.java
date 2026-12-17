package com.shelfsafe.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import com.shelfsafe.config.ClockConfig;

/** A fixed clock that moves only when a test tells it to, so tests never have to wait. */
public class SettableClock extends Clock {

	private Instant now = Instant.parse("2026-12-31T20:00:00Z");

	public void moveForward(Duration time) {
		now = now.plus(time);
	}

	@Override
	public Instant instant() {
		return now;
	}

	@Override
	public ZoneId getZone() {
		return ClockConfig.INDIA;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		throw new UnsupportedOperationException();
	}

}
