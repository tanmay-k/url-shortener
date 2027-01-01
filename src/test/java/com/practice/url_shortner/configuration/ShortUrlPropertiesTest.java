package com.practice.url_shortner.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ShortUrlPropertiesTest {

	@ParameterizedTest
	@CsvSource({ "https://sho.rt, https://sho.rt", "https://sho.rt/, https://sho.rt",
			"http://localhost:8080//, http://localhost:8080", "https://example.com/s/, https://example.com/s" })
	void baseUrl_isStoredWithoutTrailingSlash(String configured, String expected) {
		assertThat(new ShortUrlProperties(configured).baseUrl()).isEqualTo(expected);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "sho.rt", "localhost:8080", "ftp://sho.rt", "https://", "https://sho.rt?a=b",
			"https://sho.rt#top", "https://sho rt" })
	void baseUrl_mustBeAnAbsoluteHttpUrl(String configured) {
		assertThatThrownBy(() -> new ShortUrlProperties(configured)).isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("app.short-url.base-url");
	}
}
