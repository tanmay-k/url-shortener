package com.practice.url_shortner.security;

/**
 * The public short-code redirect route ({@code GET /{shortCode}}), defined once so the security rules and the rate
 * limiter cannot drift apart.
 */
public final class ShortCodeRoute {

	/** What a short code looks like: 6 to 10 letters or digits. */
	public static final String CODE_REGEX = "[a-zA-Z0-9]{6,10}";

	/** The route as a Spring path pattern, for {@code SecurityConfig}. */
	public static final String SPRING_PATTERN = "/{shortCode:" + CODE_REGEX + "}";

	/** The route as a regular expression over the servlet path, for {@code RateLimitingFilter}. */
	public static final String PATH_REGEX = "/" + CODE_REGEX;

	private ShortCodeRoute() {
	}
}
