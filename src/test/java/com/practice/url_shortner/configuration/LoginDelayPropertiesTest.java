package com.practice.url_shortner.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class LoginDelayPropertiesTest {

	@Test
	void missingValuesGetTheDefaults() {
		LoginDelayProperties properties = new LoginDelayProperties(0, null, Duration.ZERO, null);

		assertThat(properties).isEqualTo(new LoginDelayProperties(5, Duration.ofMinutes(1),
				Duration.ofMinutes(15), Duration.ofHours(24)));
	}

	@Test
	void rejectsACapShorterThanTheFirstDelay() {
		assertThatThrownBy(() -> new LoginDelayProperties(5, Duration.ofMinutes(2), Duration.ofMinutes(1), null))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void rejectsForgettingFailuresBeforeTheLongestDelayEnds() {
		assertThatThrownBy(() -> new LoginDelayProperties(5, null, null, Duration.ofMinutes(15)))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
