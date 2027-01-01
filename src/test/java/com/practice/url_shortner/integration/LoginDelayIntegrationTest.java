package com.practice.url_shortner.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import com.practice.url_shortner.entity.UserEntity;
import com.practice.url_shortner.repository.IUserRepository;

import tools.jackson.databind.ObjectMapper;

/** The per-username delay and the uniformity of failed logins, end to end. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "app.rate-limit.login-requests-per-minute=1000",
		"app.rate-limit.registration-requests-per-minute=1000", "app.login-delay.free-attempts=3" })
class LoginDelayIntegrationTest {

	private static final String PASSWORD = "password123";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private IUserRepository userRepository;

	@MockitoSpyBean
	private PasswordEncoder passwordEncoder;

	private MockHttpServletResponse send(String path, String body) throws Exception {
		return mockMvc.perform(post(path).contentType("application/json").content(body)).andReturn().getResponse();
	}

	private MockHttpServletResponse login(String userName, String password) throws Exception {
		return send("/api/1/login", "{\"userName\":\"" + userName + "\",\"password\":\"" + password + "\"}");
	}

	private MockHttpServletResponse register(String userName) throws Exception {
		MockHttpServletResponse response = send("/api/1/user",
				"{\"userName\":\"" + userName + "\",\"password\":\"" + PASSWORD + "\"}");
		assertThat(response.getStatus()).isEqualTo(201);
		return response;
	}

	private String field(MockHttpServletResponse response, String name) throws Exception {
		return objectMapper.readTree(response.getContentAsString()).get(name).asString();
	}

	private String newUserName() {
		return "user-" + System.nanoTime();
	}

	@Test
	void knownAndUnknownUsernamesGetTheSameResponses() throws Exception {
		String known = newUserName();
		register(known);
		String unknown = newUserName();

		for (int attempt = 1; attempt <= 4; attempt++) {
			MockHttpServletResponse forKnown = login(known, "wrong-password");
			MockHttpServletResponse forUnknown = login(unknown, "wrong-password");

			assertThat(forKnown.getStatus()).isEqualTo(attempt <= 3 ? 401 : 429);
			assertThat(forUnknown.getStatus()).isEqualTo(forKnown.getStatus());
			assertThat(forUnknown.getContentAsString()).isEqualTo(forKnown.getContentAsString());
			assertThat(forUnknown.getHeader(HttpHeaders.RETRY_AFTER) != null)
					.isEqualTo(forKnown.getHeader(HttpHeaders.RETRY_AFTER) != null);
		}
	}

	/** A skipped comparison would make one kind of failure measurably faster. */
	@Test
	void everyKindOfFailedLoginCostsOnePasswordComparison() throws Exception {
		String known = newUserName();
		register(known);
		String deactivated = newUserName();
		register(deactivated);
		deactivate(deactivated);
		// The first unknown-user login also prepares the dummy password hash.
		login(newUserName(), "wrong-password");

		assertThat(comparisonsDuringLogin(known, "wrong-password")).isOne();
		assertThat(comparisonsDuringLogin(newUserName(), "wrong-password")).isOne();
		assertThat(comparisonsDuringLogin(deactivated, "wrong-password")).isOne();
		assertThat(comparisonsDuringLogin(deactivated, PASSWORD)).isOne();
	}

	@Test
	void aDeactivatedAccountGetsTheSameResponsesAsAnUnknownUsername() throws Exception {
		String deactivated = newUserName();
		register(deactivated);
		deactivate(deactivated);

		MockHttpServletResponse forUnknown = login(newUserName(), "wrong-password");
		for (String password : new String[] { "wrong-password", PASSWORD }) {
			MockHttpServletResponse forDeactivated = login(deactivated, password);

			assertThat(forDeactivated.getStatus()).isEqualTo(401);
			assertThat(forDeactivated.getContentAsString()).isEqualTo(forUnknown.getContentAsString());
		}
	}

	private void deactivate(String userName) {
		UserEntity user = userRepository.findByUsername(userName).orElseThrow();
		user.setEnabled(false);
		userRepository.save(user);
	}

	private long comparisonsDuringLogin(String userName, String password) throws Exception {
		clearInvocations(passwordEncoder);
		login(userName, password);
		return mockingDetails(passwordEncoder).getInvocations().stream()
				.filter(invocation -> invocation.getMethod().getName().equals("matches"))
				.count();
	}

	@Test
	void delayedUserCanStillRefreshAndGetBackInWithTheRecoveryCode() throws Exception {
		String userName = newUserName();
		String recoveryCode = field(register(userName), "recoveryCode");
		MockHttpServletResponse loggedIn = login(userName, PASSWORD);
		assertThat(loggedIn.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
		String refreshToken = field(loggedIn, "refreshToken");

		for (int i = 0; i < 3; i++) {
			login(userName, "wrong-password");
		}
		MockHttpServletResponse delayed = login(userName, PASSWORD);
		assertThat(delayed.getStatus()).isEqualTo(429);
		assertThat(Long.parseLong(delayed.getHeader(HttpHeaders.RETRY_AFTER))).isBetween(1L, 60L);

		assertThat(send("/api/1/token/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}").getStatus())
				.isEqualTo(200);

		assertThat(send("/api/1/password-reset", "{\"userName\":\"" + userName + "\",\"recoveryCode\":\""
				+ recoveryCode + "\",\"newPassword\":\"brand-new-password\"}").getStatus()).isEqualTo(200);
		assertThat(login(userName, "brand-new-password").getStatus()).isEqualTo(200);
	}
}
