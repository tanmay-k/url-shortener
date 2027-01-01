package com.practice.url_shortner.exception_handler;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.AccountStatusException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.practice.url_shortner.constants.ErrorCode;
import com.practice.url_shortner.exception.CustomException;
import com.practice.url_shortner.exception.LoginDelayedException;
import com.practice.url_shortner.model.ErrorResponse;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(exception = CustomException.class)
	ResponseEntity<ErrorResponse> handleApplicationException(CustomException exception) {
		log.error("Request failed with exception.", exception);
		return buildResponse(exception.getErrorCode());
	}

	@ExceptionHandler(exception = LoginDelayedException.class)
	ResponseEntity<ErrorResponse> handleLoginDelayed(LoginDelayedException exception) {
		log.info("Login refused while the username is delayed.");
		HttpHeaders headers = new HttpHeaders();
		// Rounded up, so a client that waits this long is not refused again.
		headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(exception.getRetryAfter().plusNanos(999_999_999).toSeconds()));
		return buildResponse(exception.getErrorCode(), headers);
	}

	@ExceptionHandler(exception = Exception.class)
	ResponseEntity<ErrorResponse> handleException(Exception exception){
		log.error("Something went wrong.", exception);
		return buildResponse(ErrorCode.INTERNAL_SERVER_ERROR);
	}

	@ExceptionHandler(exception = MethodArgumentNotValidException.class)
	ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException exception) {
		log.info("Request validation failed: {}", exception.getMessage());
		return buildResponse(ErrorCode.INVALID_REQUEST);
	}

	@ExceptionHandler(exception = HttpMessageNotReadableException.class)
	ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException exception) {
		// The exception message can quote the request body, which may hold a password, so it is not logged.
		log.info("Request body could not be read.");
		return buildResponse(ErrorCode.INVALID_REQUEST);
	}

	@ExceptionHandler(exception = HttpRequestMethodNotSupportedException.class)
	ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException exception) {
		log.info("Request method not supported: {}", exception.getMethod());
		return buildResponse(ErrorCode.METHOD_NOT_ALLOWED, exception.getHeaders());
	}

	@ExceptionHandler(exception = HttpMediaTypeNotSupportedException.class)
	ResponseEntity<ErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException exception) {
		log.info("Request content type not supported: {}", exception.getContentType());
		return buildResponse(ErrorCode.UNSUPPORTED_MEDIA_TYPE, exception.getHeaders());
	}

	@ExceptionHandler(exception = BadCredentialsException.class)
	ResponseEntity<ErrorResponse> handlerBadCredentialsException(BadCredentialsException badCredsException){
		log.info("User authentication failed");
		return buildResponse(ErrorCode.INVALID_CREDENTIALS);
	}

	/**
	 * A disabled, locked or expired account must look exactly like a wrong
	 * password, so the response does not reveal that the account exists.
	 */
	@ExceptionHandler(exception = AccountStatusException.class)
	ResponseEntity<ErrorResponse> handleAccountStatusException(AccountStatusException accountStatusException) {
		log.info("Login rejected by account status: {}", accountStatusException.getClass().getSimpleName());
		return buildResponse(ErrorCode.INVALID_CREDENTIALS);
	}

	private static ResponseEntity<ErrorResponse> buildResponse(ErrorCode errorCode) {
		return buildResponse(errorCode, HttpHeaders.EMPTY);
	}

	/** Keeps the headers Spring suggests for the error, such as {@code Allow} on a 405. */
	private static ResponseEntity<ErrorResponse> buildResponse(ErrorCode errorCode, HttpHeaders headers) {
		return ResponseEntity.status(errorCode.getDefaultHttpStatus()).headers(headers).body(
				ErrorResponse.builder().errorCode(errorCode.getErrorCode()).message(errorCode.getMessage()).build());
	}
}
