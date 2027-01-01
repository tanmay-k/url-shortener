package com.practice.url_shortner.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.practice.url_shortner.configuration.ShortUrlProperties;

/** Changing server.port alone must move every default address with it. */
@SpringBootTest(properties = "server.port=9191")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ServerPortDefaultsIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ShortUrlProperties shortUrlProperties;

	@Test
	void shortUrlBaseAndOpenApiServer_followTheServerPort() throws Exception {
		assertThat(shortUrlProperties.baseUrl()).isEqualTo("http://localhost:9191");
		mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andExpect(jsonPath("$.servers[0].url").value("http://localhost:9191"));
	}
}
