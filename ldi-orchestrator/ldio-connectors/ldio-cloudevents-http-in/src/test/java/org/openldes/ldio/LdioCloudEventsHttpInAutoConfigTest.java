package org.openldes.ldio;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openldes.ldi.cloudevents.DataNotJsonLiteralException;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldio.config.LdioCloudEventsHttpInAutoConfig;
import org.openldes.ldio.config.LdioCloudEventsHttpInProperties;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.ConfigPropertyMissingException;
import org.springframework.context.ApplicationEventPublisher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class LdioCloudEventsHttpInAutoConfigTest {
	private static final String URL = "http://localhost:1/feed";
	private final ComponentExecutor executor = mock(ComponentExecutor.class);
	private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
	private final LdioInputConfigurator configurator = new LdioCloudEventsHttpInAutoConfig().cloudEventsHttpInConfigurator(null);
	private LdioCloudEventsHttpIn input;

	@AfterEach
	void tearDown() {
		if (input != null) {
			input.shutdown();
		}
	}

	@Test
	void adapterIsNotRequired() {
		assertThat(configurator.isAdapterRequired()).isFalse();
	}

	@Test
	void when_ValidConfig_then_InputCreated() {
		final var created = configurator.configure(null, executor, publisher, properties(Map.of(
				"envelope-context", CloudEventsTestContext.envelopeContext().toString())));

		assertThat(created).isInstanceOf(LdioCloudEventsHttpIn.class);
		input = (LdioCloudEventsHttpIn) created;
	}

	@Test
	void when_UrlMissing_then_Throw() {
		final var properties = new ComponentProperties("pipeline", LdioCloudEventsHttpIn.NAME, Map.of());

		assertThatThrownBy(() -> configurator.configure(null, executor, publisher, properties))
				.isInstanceOf(ConfigPropertyMissingException.class);
	}

	@Test
	void when_InvalidInterval_then_Throw() {
		final var properties = properties(Map.of("interval", "every minute"));

		assertThatThrownBy(() -> configurator.configure(null, executor, publisher, properties))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void when_EnvelopeContextDoesNotMapDataAsJson_then_PipelineCreationFails() {
		final var properties = properties(Map.of(
				"envelope-context", "{\"@context\": {\"@vocab\": \"https://example.org/vocab#\"}}"));

		assertThatThrownBy(() -> configurator.configure(null, executor, publisher, properties))
				.isInstanceOf(DataNotJsonLiteralException.class);
	}

	@Test
	void defaults() {
		final var properties = LdioCloudEventsHttpInProperties.fromComponentProperties(properties(Map.of()));

		assertThat(properties.getUrl()).isEqualTo(URL);
		assertThat(properties.getPageParameter()).isEqualTo("pagina");
		assertThat(properties.getStartPage()).isEqualTo(1);
		assertThat(properties.getPageCompleteHeader()).isEqualTo("X-Page-Complete");
		assertThat(properties.getInterval()).isEqualTo(Duration.ofMinutes(1));
		assertThat(properties.getEnvelopeContext()).isEmpty();
		assertThat(properties.getExtraContexts()).isEmpty();
		assertThat(properties.getMaxJsonLdCacheCapacity()).isEqualTo(100);
		assertThat(properties.getPipelineName()).isEqualTo("pipeline");
	}

	@Test
	void contextValues(@TempDir Path tempDir) throws Exception {
		final Path pathContext = tempDir.resolve("path.jsonld");
		Files.writeString(pathContext, "{\"@context\": {\"b\": \"https://example.org/b\"}}");
		final Path fileUriContext = tempDir.resolve("uri.jsonld");
		Files.writeString(fileUriContext, "{\"@context\": {\"c\": \"https://example.org/c\"}}");
		final Map<String, String> config = new HashMap<>();
		config.put("envelope-context", "{\"@context\": {\"a\": \"https://example.org/a\"}}");
		config.put("envelope-extra-contexts.0", "https://example.org/extra.jsonld");
		config.put("envelope-extra-contexts.1", pathContext.toString());
		config.put("envelope-extra-contexts.2", fileUriContext.toUri().toString());
		final var properties = LdioCloudEventsHttpInProperties.fromComponentProperties(properties(config));

		assertThat(properties.getEnvelopeContext()).containsInstanceOf(JsonObject.class);
		// file contexts are read now, so no file: IRI reaches the JSON-LD parser
		assertThat(properties.getExtraContexts()).containsExactly(
				"https://example.org/extra.jsonld",
				Json.createObjectBuilder().add("@context", Json.createObjectBuilder().add("b", "https://example.org/b")).build(),
				Json.createObjectBuilder().add("@context", Json.createObjectBuilder().add("c", "https://example.org/c")).build());
	}

	@Test
	void when_ContextFileMissing_then_Throw(@TempDir Path tempDir) {
		final var properties = properties(Map.of("envelope-context", tempDir.resolve("missing.jsonld").toString()));

		assertThatThrownBy(() -> LdioCloudEventsHttpInProperties.fromComponentProperties(properties))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void pageUrlKeepsExistingQueryParameters() {
		final var plain = LdioCloudEventsHttpInProperties.fromComponentProperties(properties(Map.of()));
		final var withQuery = LdioCloudEventsHttpInProperties.fromComponentProperties(
				new ComponentProperties("pipeline", LdioCloudEventsHttpIn.NAME, Map.of("url", URL + "?type=a", "page-parameter", "page")));

		assertThat(plain.pageUrl(3)).isEqualTo(URL + "?pagina=3");
		assertThat(withQuery.pageUrl(3)).isEqualTo(URL + "?type=a&page=3");
	}

	private static ComponentProperties properties(Map<String, String> extra) {
		final Map<String, String> config = new HashMap<>(extra);
		config.put("url", URL);
		config.put("retries.enabled", "false");
		return new ComponentProperties("pipeline", LdioCloudEventsHttpIn.NAME, config);
	}
}
