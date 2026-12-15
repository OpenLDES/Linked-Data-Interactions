package org.openldes.ldio.management.urls;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LdesClientUrlControllerTest {
	private static final String BASE = "/admin/api/v1/pipeline/{pipeline}/ldes-client/urls";
	private static final String PIPELINE = "buckets";
	private static final String URL = "https://example.org/ldes?bucket=2026-12";

	private final LdesClientUrls ldesClientUrls = mock(LdesClientUrls.class);
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		final LdesClientUrlRegistry registry = new LdesClientUrlRegistry();
		registry.register(PIPELINE, ldesClientUrls);
		mockMvc = MockMvcBuilders.standaloneSetup(new LdesClientUrlController(registry)).build();
	}

	@Test
	void when_GetUrls_then_UrlsWithStatusAreReturned() throws Exception {
		when(ldesClientUrls.getUrls()).thenReturn(List.of(new LdesClientUrlTo(URL, "REMOVED")));

		mockMvc.perform(get(BASE, PIPELINE))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].url").value(URL))
				.andExpect(jsonPath("$[0].status").value("REMOVED"));
	}

	@Test
	void when_PipelineIsUnknown_then_Return404() throws Exception {
		mockMvc.perform(get(BASE, "unknown")).andExpect(status().isNotFound());
		mockMvc.perform(post(BASE, "unknown").contentType(MediaType.APPLICATION_JSON).content(body(URL)))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete(BASE, "unknown").param("url", URL)).andExpect(status().isNotFound());
	}

	@Test
	void when_UrlResolves_then_Return202WithResolvedUrl() throws Exception {
		when(ldesClientUrls.addUrl(URL)).thenReturn(new LdesClientUrls.AddUrlResult(new LdesClientUrlTo(URL + "&page=1", "PENDING"), false));

		mockMvc.perform(post(BASE, PIPELINE).contentType(MediaType.APPLICATION_JSON).content(body(URL)))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.url").value(URL + "&page=1"))
				.andExpect(jsonPath("$.status").value("PENDING"));
	}

	@Test
	void when_UrlIsAlreadyPresent_then_Return200() throws Exception {
		when(ldesClientUrls.addUrl(URL)).thenReturn(new LdesClientUrls.AddUrlResult(new LdesClientUrlTo(URL, "MUTABLE_AND_ACTIVE"), true));

		mockMvc.perform(post(BASE, PIPELINE).contentType(MediaType.APPLICATION_JSON).content(body(URL)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("MUTABLE_AND_ACTIVE"));
	}

	@Test
	void when_UrlDoesNotResolve_then_Return422() throws Exception {
		when(ldesClientUrls.addUrl(URL)).thenThrow(new UnresolvableUrlException(URL, "no answer within PT5S"));

		mockMvc.perform(post(BASE, PIPELINE).contentType(MediaType.APPLICATION_JSON).content(body(URL)))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.detail").value("Url %s could not be resolved to a TreeNode: no answer within PT5S".formatted(URL)));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "not a url", "/relative", "ftp://example.org/ldes"})
	void when_UrlIsInvalid_then_Return400(String url) throws Exception {
		mockMvc.perform(post(BASE, PIPELINE).contentType(MediaType.APPLICATION_JSON).content(body(url)))
				.andExpect(status().isBadRequest());
		verify(ldesClientUrls, never()).addUrl(any());
	}

	@Test
	void when_RemoveUrl_then_StatusMatchesTheResult() throws Exception {
		when(ldesClientUrls.removeUrl(URL))
				.thenReturn(LdesClientUrls.RemoveUrlResult.QUEUED)
				.thenReturn(LdesClientUrls.RemoveUrlResult.ALREADY_REMOVED)
				.thenReturn(LdesClientUrls.RemoveUrlResult.NOT_FOUND);

		mockMvc.perform(delete(BASE, PIPELINE).param("url", URL)).andExpect(status().isAccepted());
		mockMvc.perform(delete(BASE, PIPELINE).param("url", URL)).andExpect(status().isOk());
		mockMvc.perform(delete(BASE, PIPELINE).param("url", URL)).andExpect(status().isNotFound());
	}

	private static String body(String url) {
		return "{\"url\": \"%s\"}".formatted(url);
	}
}
