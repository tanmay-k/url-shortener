package com.practice.url_shortner.exception;

import java.time.Duration;

import com.practice.url_shortner.constants.ErrorCode;

import lombok.Getter;

/** A login refused because the username has failed too often recently. */
@Getter
public class LoginDelayedException extends CustomException {

	private static final long serialVersionUID = 1L;

	private final Duration retryAfter;

	public LoginDelayedException(Duration retryAfter) {
		super(ErrorCode.TOO_MANY_REQUESTS);
		this.retryAfter = retryAfter;
	}
}
