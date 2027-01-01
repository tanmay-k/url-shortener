package com.practice.url_shortner.configuration;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param baseUrl public address that short codes are appended to; stored without
 *                a trailing slash
 */
@ConfigurationProperties(prefix = "app.short-url")
public record ShortUrlProperties(String baseUrl) {

	public ShortUrlProperties {
		baseUrl = baseUrl == null ? "" : baseUrl.strip().replaceAll("/+$", "");
		if (!isHttpBaseUrl(baseUrl)) {
			throw new IllegalArgumentException(
					"app.short-url.base-url must be an absolute http or https URL without a query or fragment");
		}
	}

	private static boolean isHttpBaseUrl(String value) {
		try {
			URI uri = URI.create(value);
			return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
					&& uri.getHost() != null && uri.getQuery() == null && uri.getFragment() == null;
		} catch (IllegalArgumentException e) {
			return false;
		}
	}
}
