package com.practice.url_shortner.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.practice.url_shortner.constants.ErrorCode;
import com.practice.url_shortner.utility.JwtUtils;

/** Client mistakes must get a 4xx with the standard error body, not a 500. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClientErrorIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtUtils jwtUtils;

	private void assertError(ResultActions result, ErrorCode expected) throws Exception {
		result.andExpect(status().is(expected.getDefaultHttpStatus().value()))
				.andExpect(jsonPath("$.errorCode").value(expected.getErrorCode()))
				.andExpect(jsonPath("$.message").value(expected.getMessage()));
	}

	@Test
	void malformedJson_returns400() throws Exception {
		assertError(mockMvc.perform(post("/api/1/login").contentType(MediaType.APPLICATION_JSON).content("{\"userName\":")),
				ErrorCode.INVALID_REQUEST);
	}

	@Test
	void wrongMethod_returns405WithAllowHeader() throws Exception {
		ResultActions result = mockMvc.perform(put("/api/1/logout").header(HttpHeaders.AUTHORIZATION,
				"Bearer " + jwtUtils.createToken("someone")));

		assertError(result, ErrorCode.METHOD_NOT_ALLOWED);
		result.andExpect(header().string(HttpHeaders.ALLOW, "POST"));
	}

	@Test
	void unsupportedContentType_returns415() throws Exception {
		assertError(mockMvc.perform(post("/api/1/login").contentType(MediaType.TEXT_PLAIN).content("hello")),
				ErrorCode.UNSUPPORTED_MEDIA_TYPE);
	}

	/** A URL of exactly {@code length} characters that passes the other checks. */
	private static String longUrlOfLength(int length) {
		String base = "https://93.184.216.34/";
		return base + "a".repeat(length - base.length());
	}

	private ResultActions createShortUrl(String userName, String longUrl) throws Exception {
		return mockMvc.perform(post("/api/1/short-url")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtUtils.createToken(userName))
				.contentType(MediaType.APPLICATION_JSON).content("{\"longUrl\":\"" + longUrl + "\"}"));
	}

	@Test
	void longUrlOf2048Characters_isAccepted() throws Exception {
		// The limit must not exceed what the column can store.
		String userName = "user-" + System.nanoTime();
		mockMvc.perform(post("/api/1/user").contentType(MediaType.APPLICATION_JSON)
				.content("{\"userName\":\"" + userName + "\",\"password\":\"password123\"}"))
				.andExpect(status().isCreated());

		createShortUrl(userName, longUrlOfLength(2048)).andExpect(status().isOk())
				.andExpect(jsonPath("$.shortCode").isNotEmpty());
	}

	@Test
	void longUrlOf2049Characters_returns400() throws Exception {
		assertError(createShortUrl("someone", longUrlOfLength(2049)), ErrorCode.INVALID_REQUEST);
	}
}
