package com.practice.url_shortner.configuration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Delay applied to a username after repeated failed logins. The first
 * {@code freeAttempts} failures cost nothing; the delay then starts at
 * {@code initialDelay} and doubles with each further failure, up to
 * {@code maxDelay}. Failures are forgotten after {@code forgetAfter} without a
 * new attempt.
 */
@ConfigurationProperties(prefix = "app.login-delay")
public record LoginDelayProperties(int freeAttempts, Duration initialDelay, Duration maxDelay, Duration forgetAfter) {

	public LoginDelayProperties {
		if (freeAttempts <= 0) freeAttempts = 5;
		if (!isPositive(initialDelay)) initialDelay = Duration.ofMinutes(1);
		if (!isPositive(maxDelay)) maxDelay = Duration.ofMinutes(15);
		if (!isPositive(forgetAfter)) forgetAfter = Duration.ofHours(24);
		if (maxDelay.compareTo(initialDelay) < 0) {
			throw new IllegalArgumentException("app.login-delay.max-delay must not be shorter than initial-delay");
		}
		if (forgetAfter.compareTo(maxDelay) <= 0) {
			throw new IllegalArgumentException("app.login-delay.forget-after must be longer than max-delay");
		}
	}

	private static boolean isPositive(Duration duration) {
		return duration != null && duration.isPositive();
	}
}
