package com.practice.url_shortner.constants;

import org.springframework.http.HttpStatus;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ErrorCode {

	INVALID_CREDENTIALS("INVALID_CREDENTIALS", "Invalid credentials provided.", HttpStatus.UNAUTHORIZED),
	AUTHENTICATION_REQUIRED("AUTHENTICATION_REQUIRED", "Authentication is required to access this resource.", HttpStatus.UNAUTHORIZED),
	INVALID_TOKEN("INVALID_TOKEN", "Invalid or malformed authentication token.", HttpStatus.UNAUTHORIZED),
	SESSION_EXPIRED("SESSION_EXPIRED", "Your session is expired. Log in again to continue.", HttpStatus.UNAUTHORIZED),
	INVALID_REFRESH_TOKEN("INVALID_REFRESH_TOKEN", "The refresh token is invalid or has already been used. Log in again.", HttpStatus.UNAUTHORIZED),
	USER_NAME_NOT_AVAILABLE("USER_NAME_NOT_AVAILABLE", "The username is already taken.", HttpStatus.BAD_REQUEST),
	WEAK_PASSWORD("WEAK_PASSWORD", "The password does not meet the password policy.", HttpStatus.BAD_REQUEST),
	PASSWORD_UNCHANGED("PASSWORD_UNCHANGED", "The new password must be different from the current password.", HttpStatus.BAD_REQUEST),
	INTERNAL_SERVER_ERROR("INTERNAL_SERVER_ERROR", "Something went wrong.", HttpStatus.INTERNAL_SERVER_ERROR),
	SHORT_CODE_GENERATION_FAILED("SHORT_CODE_GENERATION_FAILED", "Could not generate a unique short code. Please try again.", HttpStatus.INTERNAL_SERVER_ERROR),
	INVALID_MAPPED_URL("INVALID_MAPPED_URL", "Invalid URL provided for mapping", HttpStatus.BAD_REQUEST),
	USER_NOT_FOUND("USER_NOT_FOUND", "User not found.", HttpStatus.NOT_FOUND),
	NOT_FOUND("NOT_FOUND", "Not found.", HttpStatus.NOT_FOUND),
	TOO_MANY_REQUESTS("TOO_MANY_REQUESTS", "Rate limit exceeded. Please try again later.", HttpStatus.TOO_MANY_REQUESTS),
	INVALID_REQUEST("INVALID_REQUEST", "The request is invalid.", HttpStatus.BAD_REQUEST),
	METHOD_NOT_ALLOWED("METHOD_NOT_ALLOWED", "The HTTP method is not supported for this resource.", HttpStatus.METHOD_NOT_ALLOWED),
	UNSUPPORTED_MEDIA_TYPE("UNSUPPORTED_MEDIA_TYPE", "The content type is not supported.", HttpStatus.UNSUPPORTED_MEDIA_TYPE);

	private String errorCode;
	private String message;
	private HttpStatus defaultHttpStatus;
}
