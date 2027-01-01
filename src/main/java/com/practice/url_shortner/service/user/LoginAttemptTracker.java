package com.practice.url_shortner.service.user;

import java.text.Normalizer;
import java.time.Duration;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import com.practice.url_shortner.configuration.LoginDelayProperties;
import com.practice.url_shortner.exception.LoginDelayedException;

import lombok.extern.slf4j.Slf4j;

/**
 * Counts failed logins per username and delays further attempts. Held in memory,
 * so a restart clears it and each instance of the application counts on its own.
 * <p>
 * Call {@link #begin} before checking a password, then exactly one of
 * {@link #failed}, {@link #succeeded} or {@link #abandoned}. Attempts still being
 * checked count against the limit, so parallel guesses cannot get around it.
 */
@Slf4j
@Component
public class LoginAttemptTracker {

	private static final int MAX_USERNAMES = 100_000;

	private static final Duration BUSY_RETRY = Duration.ofSeconds(1);

	private record Attempts(int failures, int inProgress, long blockedUntil) {
	}

	private final LoginDelayProperties properties;

	private final Ticker ticker;

	private final Cache<String, Attempts> attempts;

	@Autowired
	public LoginAttemptTracker(LoginDelayProperties properties) {
		this(properties, Ticker.systemTicker());
	}

	LoginAttemptTracker(LoginDelayProperties properties, Ticker ticker) {
		this.properties = properties;
		this.ticker = ticker;
		this.attempts = Caffeine.newBuilder()
				.maximumSize(MAX_USERNAMES)
				.expireAfterWrite(properties.forgetAfter())
				.ticker(ticker)
				.build();
	}

	/** @throws LoginDelayedException if this username may not be tried right now */
	public void begin(String userName) {
		long now = ticker.read();
		Duration[] refusedFor = new Duration[1];
		attempts.asMap().compute(key(userName), (k, current) -> {
			Attempts state = current == null ? new Attempts(0, 0, now) : current;
			// A difference, not a comparison: ticker values may be negative or wrap.
			long remaining = state.blockedUntil() - now;
			if (state.failures() >= properties.freeAttempts() && remaining > 0) {
				refusedFor[0] = Duration.ofNanos(remaining);
				return state;
			}
			// Once the free attempts are used up, one guess at a time.
			int allowed = Math.max(1, properties.freeAttempts() - state.failures());
			if (state.inProgress() >= allowed) {
				refusedFor[0] = BUSY_RETRY;
				return state;
			}
			return new Attempts(state.failures(), state.inProgress() + 1, state.blockedUntil());
		});
		if (refusedFor[0] != null) {
			throw new LoginDelayedException(refusedFor[0]);
		}
	}

	/** The password was wrong, or the account may not log in. */
	public void failed(String userName) {
		long now = ticker.read();
		attempts.asMap().compute(key(userName), (k, current) -> {
			Attempts state = current == null ? new Attempts(0, 0, now) : current;
			int failures = state.failures() + 1;
			long blockedUntil = state.blockedUntil();
			if (failures >= properties.freeAttempts()) {
				Duration delay = delayAfter(failures);
				blockedUntil = now + delay.toNanos();
				log.warn("{} failed logins for user {}. Delaying further attempts by {}.", failures, userName, delay);
			}
			return new Attempts(failures, Math.max(0, state.inProgress() - 1), blockedUntil);
		});
	}

	/** Forgets the failures, after a successful login or password reset. */
	public void succeeded(String userName) {
		attempts.invalidate(key(userName));
	}

	/** The attempt ended without showing whether the password was right, for example on a database error. */
	public void abandoned(String userName) {
		attempts.asMap().computeIfPresent(key(userName),
				(k, state) -> new Attempts(state.failures(), Math.max(0, state.inProgress() - 1), state.blockedUntil()));
	}

	private Duration delayAfter(int failures) {
		Duration delay = properties.initialDelay();
		for (int i = properties.freeAttempts(); i < failures && delay.compareTo(properties.maxDelay()) < 0; i++) {
			delay = delay.multipliedBy(2);
		}
		return delay.compareTo(properties.maxDelay()) > 0 ? properties.maxDelay() : delay;
	}

	/** Spellings that differ only in case, accents or trailing spaces share one count. */
	private static String key(String userName) {
		return Normalizer.normalize(userName, Normalizer.Form.NFKD)
				.replaceAll("\\p{M}", "")
				.toLowerCase(Locale.ROOT)
				.stripTrailing();
	}
}
