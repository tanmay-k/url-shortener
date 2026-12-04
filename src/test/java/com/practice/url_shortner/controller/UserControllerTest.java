package com.practice.url_shortner.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.practice.url_shortner.constants.ErrorCode;
import com.practice.url_shortner.exception.CustomException;
import com.practice.url_shortner.model.AuthenticationResponseRecord;
import com.practice.url_shortner.model.ChangePasswordRequestRecord;
import com.practice.url_shortner.model.CreateUserRequest;
import com.practice.url_shortner.model.PasswordResetRequestRecord;
import com.practice.url_shortner.model.RecoveryCodeResponseRecord;
import com.practice.url_shortner.configuration.AppConfiguration;
import com.practice.url_shortner.security.JwtAuthenticationFilter;
import com.practice.url_shortner.security.RateLimitingFilter;
import com.practice.url_shortner.security.SecurityConfig;
import com.practice.url_shortner.service.token.ITokenRevocationService;
import com.practice.url_shortner.service.user.IUserService;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.practice.url_shortner.utility.JwtUtils;

@WebMvcTest(UserController.class)
@Import({ SecurityConfig.class, JwtAuthenticationFilter.class, RateLimitingFilter.class, AppConfiguration.class })
class UserControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private IUserService userService;

	@MockitoBean
	private UserDetailsService userDetailsService;

	@MockitoBean
	private PasswordEncoder passwordEncoder;

	@MockitoBean
	private JwtUtils jwtUtils;

	@MockitoBean
	private ITokenRevocationService tokenRevocationService;

	@Test
	void login_returns200WithTokenBody_onSuccessfulAuthentication() throws Exception {
		when(userService.login(any())).thenReturn(new AuthenticationResponseRecord("a-token", "a-refresh-token", 900));

		mockMvc.perform(post("/api/1/login").contentType("application/json")
				.content("{\"userName\":\"test-user\",\"password\":\"test-password\"}")).andExpect(status().isOk())
				.andExpect(content().json(
						"{\"token\":\"a-token\",\"refreshToken\":\"a-refresh-token\",\"expiresIn\":900}"));
	}

	@Test
	void login_returns401_whenAuthenticationManagerThrowsBadCredentials() throws Exception {
		when(userService.login(any())).thenThrow(new BadCredentialsException("bad creds"));

		mockMvc.perform(post("/api/1/login").contentType("application/json")
				.content("{\"userName\":\"test-user\",\"password\":\"wrong-password\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(content().json("{\"errorCode\":\"" + ErrorCode.INVALID_CREDENTIALS.getErrorCode() + "\"}"));
	}

	@Test
	void login_returns400_whenCredentialsBlank() throws Exception {
		mockMvc.perform(post("/api/1/login").contentType("application/json")
				.content("{\"userName\":\"\",\"password\":\"test-password\"}")).andExpect(status().isBadRequest())
				.andExpect(content().json("{\"errorCode\":\"" + ErrorCode.INVALID_REQUEST.getErrorCode() + "\"}"));
	}

	@Test
	void logout_returns204AndRevokesToken_whenTokenValid() throws Exception {
		DecodedJWT decodedJWT = org.mockito.Mockito.mock(DecodedJWT.class);
		when(decodedJWT.getSubject()).thenReturn("test-user");
		when(jwtUtils.verifyJwt("a-token")).thenReturn(decodedJWT);

		mockMvc.perform(post("/api/1/logout").header("Authorization", "Bearer a-token"))
				.andExpect(status().isNoContent());

		verify(userService).logout("a-token");
	}

	@Test
	void logout_returns401_whenNoAuthorizationHeader() throws Exception {
		mockMvc.perform(post("/api/1/logout")).andExpect(status().isUnauthorized()).andExpect(content()
				.json("{\"errorCode\":\"" + ErrorCode.AUTHENTICATION_REQUIRED.getErrorCode() + "\"}"));

		org.mockito.Mockito.verifyNoInteractions(userService);
	}

	@Test
	void createUser_returns400_whenPasswordMissing() throws Exception {
		mockMvc.perform(post("/api/1/user").contentType("application/json").content("{\"userName\":\"test-user\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(content().json("{\"errorCode\":\"" + ErrorCode.INVALID_REQUEST.getErrorCode() + "\"}"));
	}

	@Test
	void createUser_returns201WithTheRecoveryCode_onSuccess() throws Exception {
		when(userService.register(any())).thenReturn(new RecoveryCodeResponseRecord("ABCD-EFGH-IJKL-MNOP-QRST-UVWX"));

		mockMvc.perform(post("/api/1/user").contentType("application/json")
				.content("{\"userName\":\"test-user\",\"password\":\"test-password\"}"))
				.andExpect(status().isCreated())
				.andExpect(content().json("{\"recoveryCode\":\"ABCD-EFGH-IJKL-MNOP-QRST-UVWX\"}"));

		verify(userService).register(new CreateUserRequest("test-user", "test-password"));
	}

	@Test
	void createUser_returns400_whenUsernameAlreadyTaken() throws Exception {
		when(userService.register(any()))
				.thenThrow(CustomException.builder().errorCode(ErrorCode.USER_NAME_NOT_AVAILABLE).build());

		mockMvc.perform(post("/api/1/user").contentType("application/json")
				.content("{\"userName\":\"test-user\",\"password\":\"test-password\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(content()
						.json("{\"errorCode\":\"" + ErrorCode.USER_NAME_NOT_AVAILABLE.getErrorCode() + "\"}"));
	}

	@Test
	void createUser_returns400WeakPassword_whenThePasswordBreaksThePolicy() throws Exception {
		when(userService.register(any()))
				.thenThrow(CustomException.builder().errorCode(ErrorCode.WEAK_PASSWORD).build());

		mockMvc.perform(post("/api/1/user").contentType("application/json")
				.content("{\"userName\":\"test-user\",\"password\":\"weak\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(content().json("{\"errorCode\":\"" + ErrorCode.WEAK_PASSWORD.getErrorCode() + "\"}"));
	}

	private void authenticateAsTestUser() {
		DecodedJWT decodedJWT = org.mockito.Mockito.mock(DecodedJWT.class);
		when(decodedJWT.getSubject()).thenReturn("test-user");
		when(jwtUtils.verifyJwt("a-token")).thenReturn(decodedJWT);
	}

	@Test
	void changePassword_returns204_andPassesTheAuthenticatedUserToTheService() throws Exception {
		authenticateAsTestUser();

		mockMvc.perform(put("/api/1/user/password").header("Authorization", "Bearer a-token")
				.contentType("application/json")
				.content("{\"currentPassword\":\"old-password\",\"newPassword\":\"new-password\"}"))
				.andExpect(status().isNoContent());

		verify(userService).changePassword("test-user",
				new ChangePasswordRequestRecord("old-password", "new-password"));
	}

	@Test
	void changePassword_returns401_whenNotAuthenticated() throws Exception {
		mockMvc.perform(put("/api/1/user/password").contentType("application/json")
				.content("{\"currentPassword\":\"old-password\",\"newPassword\":\"new-password\"}"))
				.andExpect(status().isUnauthorized()).andExpect(content()
						.json("{\"errorCode\":\"" + ErrorCode.AUTHENTICATION_REQUIRED.getErrorCode() + "\"}"));

		org.mockito.Mockito.verifyNoInteractions(userService);
	}

	@Test
	void changePassword_returns400_whenAFieldIsBlank() throws Exception {
		authenticateAsTestUser();

		mockMvc.perform(put("/api/1/user/password").header("Authorization", "Bearer a-token")
				.contentType("application/json")
				.content("{\"currentPassword\":\"\",\"newPassword\":\"new-password\"}"))
				.andExpect(status().isBadRequest());

		org.mockito.Mockito.verifyNoInteractions(userService);
	}

	@Test
	void changePassword_returns401InvalidCredentials_whenTheCurrentPasswordIsWrong() throws Exception {
		authenticateAsTestUser();
		org.mockito.Mockito.doThrow(CustomException.builder().errorCode(ErrorCode.INVALID_CREDENTIALS).build())
				.when(userService).changePassword(any(), any());

		mockMvc.perform(put("/api/1/user/password").header("Authorization", "Bearer a-token")
				.contentType("application/json")
				.content("{\"currentPassword\":\"wrong\",\"newPassword\":\"new-password\"}"))
				.andExpect(status().isUnauthorized()).andExpect(content()
						.json("{\"errorCode\":\"" + ErrorCode.INVALID_CREDENTIALS.getErrorCode() + "\"}"));
	}

	@Test
	void deactivate_returns204_andPassesTheAuthenticatedUserAndPasswordToTheService() throws Exception {
		authenticateAsTestUser();

		mockMvc.perform(delete("/api/1/user").header("Authorization", "Bearer a-token")
				.contentType("application/json").content("{\"password\":\"current-password\"}"))
				.andExpect(status().isNoContent());

		verify(userService).deactivate("test-user", "current-password");
	}

	@Test
	void deactivate_returns401_whenNotAuthenticated() throws Exception {
		mockMvc.perform(delete("/api/1/user").contentType("application/json")
				.content("{\"password\":\"current-password\"}")).andExpect(status().isUnauthorized());

		org.mockito.Mockito.verifyNoInteractions(userService);
	}

	@Test
	void deactivate_returns400_whenThePasswordIsMissing() throws Exception {
		authenticateAsTestUser();

		mockMvc.perform(delete("/api/1/user").header("Authorization", "Bearer a-token")
				.contentType("application/json").content("{}")).andExpect(status().isBadRequest());
	}

	@Test
	void regenerateRecoveryCode_returns200WithTheNewCode() throws Exception {
		authenticateAsTestUser();
		when(userService.regenerateRecoveryCode("test-user", "current-password"))
				.thenReturn(new RecoveryCodeResponseRecord("NEW0-CODE"));

		mockMvc.perform(post("/api/1/user/recovery-code").header("Authorization", "Bearer a-token")
				.contentType("application/json").content("{\"password\":\"current-password\"}"))
				.andExpect(status().isOk()).andExpect(content().json("{\"recoveryCode\":\"NEW0-CODE\"}"));
	}

	@Test
	void regenerateRecoveryCode_returns401_whenNotAuthenticated() throws Exception {
		mockMvc.perform(post("/api/1/user/recovery-code").contentType("application/json")
				.content("{\"password\":\"current-password\"}")).andExpect(status().isUnauthorized());

		org.mockito.Mockito.verifyNoInteractions(userService);
	}

	@Test
	void resetPassword_returns200WithTheReplacementCode_withoutAuthentication() throws Exception {
		when(userService.resetPassword(any())).thenReturn(new RecoveryCodeResponseRecord("NEW0-CODE"));

		mockMvc.perform(post("/api/1/password-reset").contentType("application/json").content(
				"{\"userName\":\"test-user\",\"recoveryCode\":\"ABCD-EFGH\",\"newPassword\":\"new-password\"}"))
				.andExpect(status().isOk()).andExpect(content().json("{\"recoveryCode\":\"NEW0-CODE\"}"));

		verify(userService)
				.resetPassword(new PasswordResetRequestRecord("test-user", "ABCD-EFGH", "new-password"));
	}

	@Test
	void resetPassword_ignoresAStaleAuthorizationHeader() throws Exception {
		when(userService.resetPassword(any())).thenReturn(new RecoveryCodeResponseRecord("NEW0-CODE"));

		mockMvc.perform(post("/api/1/password-reset").header("Authorization", "Bearer expired-or-garbage")
				.contentType("application/json").content(
						"{\"userName\":\"test-user\",\"recoveryCode\":\"ABCD-EFGH\",\"newPassword\":\"new-password\"}"))
				.andExpect(status().isOk());
	}

	@Test
	void resetPassword_returns401InvalidCredentials_whenTheCodeIsWrong() throws Exception {
		when(userService.resetPassword(any()))
				.thenThrow(CustomException.builder().errorCode(ErrorCode.INVALID_CREDENTIALS).build());

		mockMvc.perform(post("/api/1/password-reset").contentType("application/json").content(
				"{\"userName\":\"test-user\",\"recoveryCode\":\"WRONG\",\"newPassword\":\"new-password\"}"))
				.andExpect(status().isUnauthorized()).andExpect(content()
						.json("{\"errorCode\":\"" + ErrorCode.INVALID_CREDENTIALS.getErrorCode() + "\"}"));
	}

	@Test
	void resetPassword_returns400_whenAFieldIsBlank() throws Exception {
		mockMvc.perform(post("/api/1/password-reset").contentType("application/json")
				.content("{\"userName\":\"test-user\",\"recoveryCode\":\"\",\"newPassword\":\"new-password\"}"))
				.andExpect(status().isBadRequest());

		org.mockito.Mockito.verifyNoInteractions(userService);
	}
}
