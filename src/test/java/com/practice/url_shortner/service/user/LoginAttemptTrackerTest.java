package com.practice.url_shortner.service.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import com.practice.url_shortner.configuration.LoginDelayProperties;
import com.practice.url_shortner.exception.LoginDelayedException;

class LoginAttemptTrackerTest {

	private static final String USER = "jane";

	/** Starts negative, as a real ticker may. */
	private final AtomicLong nanos = new AtomicLong(-1_000);

	private final LoginAttemptTracker tracker = new LoginAttemptTracker(
			new LoginDelayProperties(0, null, null, null), nanos::get);

	private void advance(Duration duration) {
		nanos.addAndGet(duration.toNanos());
	}

	private void fail(String userName, int times) {
		for (int i = 0; i < times; i++) {
			tracker.begin(userName);
			tracker.failed(userName);
		}
	}

	/** How long the user is refused for, or zero if an attempt is allowed. */
	private Duration refusedFor(String userName) {
		LoginDelayedException refusal = catchThrowableOfType(LoginDelayedException.class,
				() -> tracker.begin(userName));
		if (refusal != null) {
			return refusal.getRetryAfter();
		}
		tracker.abandoned(userName);
		return Duration.ZERO;
	}

	@Test
	void fiveFailuresAreFreeThenTheDelayDoublesUpToTheCap() {
		fail(USER, 4);
		assertThat(refusedFor(USER)).isZero();
		fail(USER, 1);

		for (int minutes : new int[] { 1, 2, 4, 8, 15, 15 }) {
			assertThat(refusedFor(USER)).isEqualTo(Duration.ofMinutes(minutes));
			advance(Duration.ofMinutes(minutes));
			fail(USER, 1);
		}
	}

	@Test
	void refusedAttemptsDoNotExtendTheDelay() {
		fail(USER, 5);
		advance(Duration.ofSeconds(40));

		assertThat(refusedFor(USER)).isEqualTo(Duration.ofSeconds(20));
		assertThat(refusedFor(USER)).isEqualTo(Duration.ofSeconds(20));
		advance(Duration.ofSeconds(20));
		assertThat(refusedFor(USER)).isZero();
	}

	@Test
	void successClearsTheFailures() {
		fail(USER, 4);
		tracker.begin(USER);
		tracker.succeeded(USER);

		fail(USER, 4);
		assertThat(refusedFor(USER)).isZero();
	}

	@Test
	void attemptsStillBeingCheckedCountAgainstTheLimit() {
		for (int i = 0; i < 5; i++) {
			tracker.begin(USER);
		}
		assertThat(refusedFor(USER)).isEqualTo(Duration.ofSeconds(1));
	}

	@Test
	void afterADelayOnlyOneAttemptRunsAtATime() {
		fail(USER, 5);
		advance(Duration.ofMinutes(1));

		tracker.begin(USER);
		assertThat(refusedFor(USER)).isEqualTo(Duration.ofSeconds(1));
	}

	@Test
	void abandonedAttemptsAreNotCounted() {
		for (int i = 0; i < 20; i++) {
			tracker.begin(USER);
			tracker.abandoned(USER);
		}
		assertThat(refusedFor(USER)).isZero();
	}

	@Test
	void spellingsThatDifferInCaseAccentsOrTrailingSpacesShareACount() {
		fail("Jane", 2);
		fail("JANE ", 2);
		fail("jàne", 1);

		assertThat(refusedFor(USER)).isPositive();
		assertThat(refusedFor("john")).isZero();
	}

	@Test
	void failuresAreForgottenAfterADayWithoutAttempts() {
		fail(USER, 5);
		advance(Duration.ofHours(25));

		fail(USER, 4);
		assertThat(refusedFor(USER)).isZero();
	}
}
