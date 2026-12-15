package org.openldes.ldio;

import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openldes.ldi.types.LdiOutput;
import org.openldes.ldio.config.LdioLdesClientUrlSyncAutoConfig;
import org.openldes.ldio.exceptions.LdesClientUrlSyncException;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import java.time.Duration;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openldes.ldio.LdioLdesClientUrlSync.*;
import static org.openldes.ldio.config.LdioLdesClientUrlSyncAutoConfig.*;

@WireMockTest(httpPort = LdioLdesClientUrlSyncTest.PORT)
class LdioLdesClientUrlSyncTest {
	static final int PORT = 12141;
	private static final String URLS_PATH = "/admin/api/v1/pipeline/buckets/ldes-client/urls";
	private static final String BUCKET = "https://ldes.example.org/data?bucket=climate";
	private static final String BUCKET_JSON = "{\"url\": \"%s\"}".formatted(BUCKET);

	private final LdioLdesClientUrlSync output =
			new LdioLdesClientUrlSync("http://localhost:%d/".formatted(PORT), "buckets", Duration.ofSeconds(5));

	@ParameterizedTest
	@ValueSource(ints = {200, 202})
	void when_EventStreamAdded_then_ReferenceIsPosted(int status) {
		stubFor(post(URLS_PATH).willReturn(aResponse().withStatus(status)));

		output.accept(event(DEFAULT_ADDED_TYPE));

		verify(postRequestedFor(urlEqualTo(URLS_PATH)).withRequestBody(equalToJson(BUCKET_JSON)));
	}

	@ParameterizedTest
	@ValueSource(ints = {200, 202})
	void when_EventStreamRemoved_then_ReferenceIsDeleted(int status) {
		stubFor(delete(urlPathEqualTo(URLS_PATH)).willReturn(aResponse().withStatus(status)));

		output.accept(event(DEFAULT_REMOVED_TYPE));

		verify(deleteRequestedFor(urlPathEqualTo(URLS_PATH)).withQueryParam("url", equalTo(BUCKET)));
	}

	@Test
	void when_OtherType_then_OutputFailsWithoutCall() {
		final Model model = event("https://example.org/Other");

		assertThatThrownBy(() -> output.accept(model)).isInstanceOf(LdesClientUrlSyncException.class);
		verify(0, anyRequestedFor(anyUrl()));
	}

	@ParameterizedTest
	@ValueSource(ints = {404, 422, 500})
	void when_TargetAnswersNon2xx_then_OutputFails(int status) {
		stubFor(delete(urlPathEqualTo(URLS_PATH)).willReturn(aResponse().withStatus(status)));
		final Model model = event(DEFAULT_REMOVED_TYPE);

		assertThatThrownBy(() -> output.accept(model))
				.isInstanceOf(LdesClientUrlSyncException.class)
				.hasMessageContaining("answered " + status);
	}

	@Test
	void when_TargetIsUnreachable_then_OutputFails() {
		final LdioLdesClientUrlSync unreachable = new LdioLdesClientUrlSync("http://localhost:1", "buckets", Duration.ofSeconds(1));
		final Model model = event(DEFAULT_ADDED_TYPE);

		assertThatThrownBy(() -> unreachable.accept(model)).isInstanceOf(LdesClientUrlSyncException.class);
	}

	@Test
	void when_VocabularyIsConfigured_then_ItIsUsedInsteadOfTheDefault() {
		stubFor(post(URLS_PATH).willReturn(ok()));
		final LdiOutput configured = (LdiOutput) new LdioLdesClientUrlSyncAutoConfig.LdioLdesClientUrlSyncConfigurator()
				.configure(new ComponentProperties("access-sync", NAME, Map.of(
						TARGET_BASE_URL, "http://localhost:%d".formatted(PORT),
						TARGET_PIPELINE, "buckets",
						ADDED_TYPE, "https://example.org/Grant",
						REMOVED_TYPE, "https://example.org/Revoke",
						REFERENCE_PREDICATE, "https://example.org/bucket")));
		final Model defaultEvent = event(DEFAULT_ADDED_TYPE);

		configured.accept(event("https://example.org/Grant", "https://example.org/bucket"));

		verify(1, postRequestedFor(urlEqualTo(URLS_PATH)).withRequestBody(equalToJson(BUCKET_JSON)));
		assertThatThrownBy(() -> configured.accept(defaultEvent)).isInstanceOf(LdesClientUrlSyncException.class);
	}

	private static Model event(String type) {
		return event(type, DEFAULT_REFERENCE_PREDICATE);
	}

	private static Model event(String type, String referencePredicate) {
		final Model model = ModelFactory.createDefaultModel();
		final Resource event = model.createResource("https://example.org/event/1");
		event.addProperty(RDF.type, model.createResource(type));
		event.addProperty(model.createProperty(referencePredicate), model.createResource(BUCKET));
		return model;
	}
}
