package com.practice.url_shortner.security;

import java.io.IOException;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import tools.jackson.databind.ObjectMapper;
import com.practice.url_shortner.configuration.RateLimitProperties;
import com.practice.url_shortner.constants.ErrorCode;
import com.practice.url_shortner.model.ErrorResponse;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

	/**
	 * How long an unused bucket is kept. Every limit refills completely within a minute, so a bucket idle for longer
	 * than that is indistinguishable from a new one and dropping it costs nothing.
	 */
	private static final Duration BUCKET_IDLE_TTL = Duration.ofMinutes(5);

	/** Upper bound on the buckets kept per store (IP and user), so unique callers cannot grow memory without limit. */
	private static final long MAX_BUCKETS = 100_000;

	private final RateLimitProperties rateLimitProperties;
	private final ObjectMapper objectMapper;

	/**
	 * A limit applies to one scope of endpoints. The scope is part of the bucket key, so
	 * endpoints with different limits never draw from, or size, each other's bucket.
	 */
	private record Limit(String scope, int perMinute) {
	}

	private final Cache<String, Bucket> ipBuckets;
	private final Cache<String, Bucket> userBuckets;

	@Autowired
	public RateLimitingFilter(RateLimitProperties rateLimitProperties, ObjectMapper objectMapper) {
		this(rateLimitProperties, objectMapper, Ticker.systemTicker(), MAX_BUCKETS);
	}

	/** Lets tests control the clock and the size bound. */
	RateLimitingFilter(RateLimitProperties rateLimitProperties, ObjectMapper objectMapper, Ticker ticker,
			long maxBuckets) {
		this.rateLimitProperties = rateLimitProperties;
		this.objectMapper = objectMapper;
		this.ipBuckets = newBucketCache(ticker, maxBuckets);
		this.userBuckets = newBucketCache(ticker, maxBuckets);
	}

	private static Cache<String, Bucket> newBucketCache(Ticker ticker, long maxBuckets) {
		return Caffeine.newBuilder().ticker(ticker).expireAfterAccess(BUCKET_IDLE_TTL).maximumSize(maxBuckets)
				// Run eviction on the calling thread so it happens promptly and deterministically.
				.executor(Runnable::run).build();
	}

	/** Number of buckets currently kept, for tests. */
	long trackedBuckets() {
		ipBuckets.cleanUp();
		userBuckets.cleanUp();
		return ipBuckets.estimatedSize() + userBuckets.estimatedSize();
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {

		String method = request.getMethod();
		String path = request.getServletPath();

		Limit limit = getLimitForRequest(method, path);
		if (limit == null) {
			filterChain.doFilter(request, response);
			return;
		}

		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		boolean isAuthenticated = authentication != null
				&& authentication.isAuthenticated()
				&& !(authentication instanceof AnonymousAuthenticationToken);

		String key;
		Cache<String, Bucket> store;

		if (isAuthenticated && isUserScopedEndpoint(method, path)) {
			key = limit.scope() + ":" + authentication.getName();
			store = userBuckets;
		} else {
			key = limit.scope() + ":" + resolveClientIp(request);
			store = ipBuckets;
		}

		Bucket bucket = store.get(key, k -> createBucket(limit.perMinute()));
		ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

		if (probe.isConsumed()) {
			response.setHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
			filterChain.doFilter(request, response);
		} else {
			log.debug("Rate limit exceeded for key={} path={}", key, path);
			sendRateLimitResponse(response, retryAfterSeconds(probe.getNanosToWaitForRefill()));
		}
	}

	/**
	 * The {@code Retry-After} value for a wait: whole seconds, rounded up and at least 1. {@code Retry-After} cannot
	 * carry a fraction, and rounding down would tell the caller to retry before a token exists (a 0.6 s wait would
	 * become 0, a 12 s wait 11), so it would be rejected again.
	 */
	static long retryAfterSeconds(long nanosToWait) {
		Duration wait = Duration.ofNanos(Math.max(0, nanosToWait));
		long seconds = wait.getSeconds() + (wait.getNano() > 0 ? 1 : 0);
		return Math.max(1, seconds);
	}

	private Limit getLimitForRequest(String method, String path) {
		if ("POST".equals(method) && (path.matches("/api/[^/]+/login") || path.matches("/api/[^/]+/token/refresh")
				|| path.matches("/api/[^/]+/password-reset"))) {
			return new Limit("auth", rateLimitProperties.loginRequestsPerMinute());
		}
		// Accept the current password, so they get the login limit, but a bucket of their own.
		if (isAccountChange(method, path)
				|| ("POST".equals(method) && path.matches("/api/[^/]+/user/recovery-code"))) {
			return new Limit("account", rateLimitProperties.loginRequestsPerMinute());
		}
		if ("POST".equals(method) && path.matches("/api/[^/]+/user")) {
			return new Limit("registration", rateLimitProperties.registrationRequestsPerMinute());
		}
		if ("POST".equals(method) && path.matches("/api/[^/]+/short-url")) {
			return new Limit("url-creation", rateLimitProperties.urlCreationRequestsPerMinute());
		}
		if ("GET".equals(method) && path.matches(ShortCodeRoute.PATH_REGEX)) {
			return new Limit("redirect", rateLimitProperties.redirectRequestsPerMinute());
		}
		return null;
	}

	/** Authenticated endpoints, limited per user rather than per IP. */
	private boolean isUserScopedEndpoint(String method, String path) {
		return ("POST".equals(method) && (path.matches("/api/[^/]+/short-url")
				|| path.matches("/api/[^/]+/user/recovery-code"))) || isAccountChange(method, path);
	}

	private boolean isAccountChange(String method, String path) {
		return ("PUT".equals(method) && path.matches("/api/[^/]+/user/password"))
				|| ("DELETE".equals(method) && path.matches("/api/[^/]+/user"));
	}

	/**
	 * The address of the connection. {@code X-Forwarded-For} is deliberately ignored: any client can send it, so
	 * honouring it would let one caller get a fresh bucket per request. There is no reverse proxy today; when there is
	 * one, trusting its forwarded headers is tracked in URLS-71.
	 */
	private String resolveClientIp(HttpServletRequest request) {
		return request.getRemoteAddr();
	}

	private Bucket createBucket(int requestsPerMinute) {
		return Bucket.builder()
				.addLimit(limit -> limit.capacity(requestsPerMinute)
						.refillGreedy(requestsPerMinute, Duration.ofMinutes(1)))
				.build();
	}

	private void sendRateLimitResponse(HttpServletResponse response, long retryAfterSeconds) throws IOException {
		response.setStatus(ErrorCode.TOO_MANY_REQUESTS.getDefaultHttpStatus().value());
		response.setContentType("application/json");
		response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
		ErrorResponse body = ErrorResponse.builder()
				.errorCode(ErrorCode.TOO_MANY_REQUESTS.getErrorCode())
				.message(ErrorCode.TOO_MANY_REQUESTS.getMessage())
				.build();
		response.getWriter().write(objectMapper.writeValueAsString(body));
	}
}
