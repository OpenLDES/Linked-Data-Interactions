package org.openldes.ldio;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.vocabulary.RDF;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.openldes.ldi.cloudevents.CloudEventsVocabulary;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldio.config.CloudEventsCursorRepositoryFactory;
import org.openldes.ldio.config.LdioCloudEventsHttpInProperties;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.requestexecutor.LdioRequestExecutorSupplier;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class LdioCloudEventsHttpInTest {
	// gzip off: Jetty's gzip handler would append "--gzip" to the ETags
	@RegisterExtension
	static final WireMockExtension wireMock = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort().gzipDisabled(true))
			.configureStaticDsl(true)
			.build();

	private static final String PIPELINE = "things-pipeline";
	private static final String FEED = "/feed";
	private static final String API_KEY_VALUE = "very-secret-test-key";
	private static final String CONTEXT_LINK = "</ctx.jsonld>; rel=\"http://www.w3.org/ns/json-ld#context\"";

	private final ComponentExecutor executor = mock(ComponentExecutor.class);
	private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
	private final List<LdioCloudEventsHttpIn> inputs = new ArrayList<>();
	private ListAppender<ILoggingEvent> logs;
	private String baseUrl;

	@BeforeEach
	void setUp() {
		baseUrl = wireMock.baseUrl();
		logs = new ListAppender<>();
		logs.start();
		((Logger) LoggerFactory.getLogger(LdioCloudEventsHttpIn.class)).addAppender(logs);
	}

	@AfterEach
	void tearDown() {
		((Logger) LoggerFactory.getLogger(LdioCloudEventsHttpIn.class)).detachAppender(logs);
		inputs.forEach(LdioCloudEventsHttpIn::shutdown);
	}

	@Test
	void when_FirstPageCompleteAndSecondIncomplete_then_AllEventsEmittedInOrderAndCursorOnSecondPage() {
		stubPage(1, "True", "\"etag1\"", events("e1", "e2"));
		stubPage(2, "False", "\"etag2\"", events("e3"));
		final var repository = new RecordingRepository();

		create(withOverride(), repository).run();

		assertThat(emittedIds()).containsExactly("e1", "e2", "e3");
		assertThat(repository.get(PIPELINE)).contains(new CloudEventsCursor(2, 1, "\"etag2\""));
		// a complete page is left with one save; the cursor never rests on it with its ETag
		assertThat(repository.saved).containsExactly(new CloudEventsCursor(2, 0, null), new CloudEventsCursor(2, 1, "\"etag2\""));
		verify(getRequestedFor(urlPathEqualTo(FEED)).withQueryParam("type", equalTo("things"))
				.withQueryParam("pagina", equalTo("1")));
		verify(1, getRequestedFor(urlPathEqualTo(FEED)).withQueryParam("pagina", equalTo("2")));
		verify(1, getRequestedFor(urlPathEqualTo(FEED)).withQueryParam("pagina", equalTo("2")).withoutHeader("If-None-Match"));
	}

	@Test
	void when_NotModifiedButComplete_then_MovesToNextPage() {
		final var repository = new InMemoryCloudEventsCursorRepository();
		repository.save(PIPELINE, new CloudEventsCursor(1, 2, "\"etag1\""));
		stubPage(1, "True", "\"etag1\"", events("e1", "e2"));
		stubFor(pageRequest(1).withHeader("If-None-Match", equalTo("\"etag1\""))
				.willReturn(aResponse().withStatus(304).withHeader("X-Page-Complete", "True")));
		stubPage(2, "False", "\"etag2\"", events("e3"));

		create(withOverride(), repository).run();

		assertThat(emittedIds()).containsExactly("e3");
		assertThat(repository.get(PIPELINE)).contains(new CloudEventsCursor(2, 1, "\"etag2\""));
		verify(1, getRequestedFor(urlPathEqualTo(FEED)).withQueryParam("pagina", equalTo("2")).withoutHeader("If-None-Match"));
	}

	@Test
	void when_LinkedContextReferencesLocalFile_then_FileNotLoadedAndPageRefused(@TempDir Path tempDir) throws Exception {
		// a valid context: if the file were loaded, the page would parse
		final Path localContext = tempDir.resolve("ctx.jsonld");
		Files.writeString(localContext, CloudEventsTestContext.envelopeContext().toString());
		assertLinkedContextRefused("{\"@context\": [\"%s\"]}".formatted(localContext.toUri()));
	}

	@Test
	void when_LinkedContextReferencesSystemFile_then_PageRefused() {
		assertLinkedContextRefused("{\"@context\": [\"file:///etc/hostname\", {\"data\": {\"@id\": \"https://w3id.org/cloudevents#data\", \"@type\": \"@json\"}}]}");
	}

	private void assertLinkedContextRefused(String contextBody) {
		stubFor(get(urlEqualTo("/ctx.jsonld")).willReturn(aResponse().withHeader("Content-Type", "application/ld+json")
				.withBody(contextBody)));
		stubFor(pageRequest(1).willReturn(okJson(events("e1")).withHeader("X-Page-Complete", "True")
				.withHeader("Link", CONTEXT_LINK)));
		final var repository = new InMemoryCloudEventsCursorRepository();

		create(new HashMap<>(), repository).run();

		verifyNoInteractions(executor);
		assertThat(repository.get(PIPELINE)).isEmpty();
		assertThat(logs.list).anyMatch(event -> event.getLevel() == Level.ERROR);
	}

	private static class RecordingRepository extends InMemoryCloudEventsCursorRepository {
		private final List<CloudEventsCursor> saved = new ArrayList<>();

		@Override
		public void save(String pipeline, CloudEventsCursor cursor) {
			saved.add(cursor);
			super.save(pipeline, cursor);
		}
	}

	@Test
	void when_LastPageGrows_then_OnlyNewEventsEmitted() {
		stubPage(1, "True", "\"etag1\"", events("e1", "e2"));
		stubPage(2, "False", "\"etag2\"", events("e3"));
		final var repository = new InMemoryCloudEventsCursorRepository();
		final var input = create(withOverride(), repository);
		input.run();
		clearInvocations(executor);

		stubPage(2, "False", "\"etag3\"", events("e3", "e4"));
		input.run();

		assertThat(emittedIds()).containsExactly("e4");
		assertThat(repository.get(PIPELINE)).contains(new CloudEventsCursor(2, 2, "\"etag3\""));
		verify(getRequestedFor(urlPathEqualTo(FEED)).withQueryParam("pagina", equalTo("2"))
				.withHeader("If-None-Match", equalTo("\"etag2\"")));
	}

	@Test
	void when_PageNotModified_then_NothingEmitted() {
		final var repository = new InMemoryCloudEventsCursorRepository();
		repository.save(PIPELINE, new CloudEventsCursor(2, 2, "\"etag3\""));
		stubPage(2, "False", "\"etag3\"", events("e3", "e4"));
		stubFor(get(urlPathEqualTo(FEED)).withQueryParam("pagina", equalTo("2"))
				.withHeader("If-None-Match", equalTo("\"etag3\""))
				.willReturn(aResponse().withStatus(304)));

		create(withOverride(), repository).run();

		verifyNoInteractions(executor);
		verify(1, getRequestedFor(urlPathEqualTo(FEED)).withHeader("If-None-Match", equalTo("\"etag3\"")));
		assertThat(repository.get(PIPELINE)).contains(new CloudEventsCursor(2, 2, "\"etag3\""));
	}

	@Test
	void when_Restarted_then_ResumesFromStoredCursor(@TempDir Path tempDir) {
		stubPage(1, "True", "\"etag1\"", events("e1", "e2"));
		stubPage(2, "False", "\"etag2\"", events("e3"));
		final Map<String, String> config = withOverride();
		config.put("state", "sqlite");
		config.put("keep-state", "true");
		// SqliteProperties prefixes the directory with "./"
		config.put("sqlite.directory", Path.of("").toAbsolutePath().relativize(tempDir).toString());
		final var first = create(config, CloudEventsCursorRepositoryFactory.getRepository(properties(config)));
		first.run();
		first.shutdown();
		inputs.remove(first);
		resetAllRequests();
		clearInvocations(executor);

		create(config, CloudEventsCursorRepositoryFactory.getRepository(properties(config))).run();

		final List<LoggedRequest> requests = findAll(getRequestedFor(urlPathEqualTo(FEED)));
		assertThat(requests).isNotEmpty();
		assertThat(requests.getFirst().queryParameter("pagina").firstValue()).isEqualTo("2");
		verify(0, getRequestedFor(urlPathEqualTo(FEED)).withQueryParam("pagina", equalTo("1")));
		verifyNoInteractions(executor);
	}

	@Test
	void when_PageBeyondTheEnd_then_NothingEmittedAndCursorStaysOnPage() {
		final var repository = new InMemoryCloudEventsCursorRepository();
		repository.save(PIPELINE, new CloudEventsCursor(3, 0, null));
		stubPage(3, "False", "\"etag-empty\"", "[]");

		create(withOverride(), repository).run();

		verifyNoInteractions(executor);
		assertThat(repository.get(PIPELINE)).hasValueSatisfying(cursor -> {
			assertThat(cursor.page()).isEqualTo(3);
			assertThat(cursor.eventsDone()).isZero();
		});
	}

	@Test
	void when_EmptyPageMarkedComplete_then_EndOfFeedAndCursorNotAdvanced() {
		final var repository = new InMemoryCloudEventsCursorRepository();
		repository.save(PIPELINE, new CloudEventsCursor(3, 0, null));
		stubPage(3, "True", "\"etag-empty\"", "[]");
		stubPage(4, "True", "\"etag-empty\"", "[]");

		create(withOverride(), repository).run();

		verifyNoInteractions(executor);
		assertThat(repository.get(PIPELINE)).contains(new CloudEventsCursor(3, 0, null));
		verify(0, getRequestedFor(urlPathEqualTo(FEED)).withQueryParam("pagina", equalTo("4")));
		assertThat(logs.list).anyMatch(event -> event.getLevel() == Level.WARN);
	}

	@Test
	void when_EmptyIncompletePageBecomesCompleteUnchanged_then_CursorNotAdvanced() {
		final var repository = new InMemoryCloudEventsCursorRepository();
		repository.save(PIPELINE, new CloudEventsCursor(3, 0, "\"etag-empty\""));
		stubFor(pageRequest(3).withHeader("If-None-Match", equalTo("\"etag-empty\""))
				.willReturn(aResponse().withStatus(304).withHeader("X-Page-Complete", "True")));

		create(withOverride(), repository).run();

		verifyNoInteractions(executor);
		assertThat(repository.get(PIPELINE)).contains(new CloudEventsCursor(3, 0, "\"etag-empty\""));
		verify(0, getRequestedFor(urlPathEqualTo(FEED)).withQueryParam("pagina", equalTo("4")));
	}

	@Test
	void when_PipelineFailsMidPage_then_CursorNotSavedAndPageReadAgainAtNextPoll() {
		stubPage(1, "False", "\"etag1\"", events("e1", "e2", "e3"));
		final var repository = new RecordingRepository();
		doNothing().doThrow(new IllegalStateException("downstream failure"))
				.when(executor).transformLinkedData(any());
		final var input = create(withOverride(), repository);

		input.run();

		assertThat(repository.saved).isEmpty();
		assertThat(logs.list).anyMatch(event -> event.getLevel() == Level.ERROR && event.getThrowableProxy() != null);

		reset(executor);
		input.run();

		assertThat(emittedIds()).containsExactly("e1", "e2", "e3");
		assertThat(repository.get(PIPELINE)).contains(new CloudEventsCursor(1, 3, "\"etag1\""));
		verify(2, getRequestedFor(urlPathEqualTo(FEED)).withQueryParam("pagina", equalTo("1")).withoutHeader("If-None-Match"));
	}

	@Test
	void when_LinkHeaderPresent_then_EventsParsedWithLinkedContext() {
		stubContext();
		stubFor(pageRequest(1).willReturn(okJson(events("e1")).withHeader("X-Page-Complete", "False")
				.withHeader("Link", CONTEXT_LINK)));

		create(new HashMap<>(), new InMemoryCloudEventsCursorRepository()).run();

		assertThat(emittedIds()).containsExactly("e1");
		assertThat(emittedModels().getFirst().listObjectsOfProperty(ResourceFactory.createProperty(CloudEventsVocabulary.DATA))
				.next().asLiteral().getDatatypeURI()).isEqualTo(RDF.dtRDFJSON.getURI());
		verify(getRequestedFor(urlEqualTo("/ctx.jsonld")));
	}

	@Test
	void when_OverrideConfigured_then_LinkHeaderIgnored() {
		stubContext();
		stubFor(pageRequest(1).willReturn(okJson(events("e1")).withHeader("X-Page-Complete", "False")
				.withHeader("Link", CONTEXT_LINK)));

		create(withOverride(), new InMemoryCloudEventsCursorRepository()).run();

		assertThat(emittedIds()).containsExactly("e1");
		verify(0, getRequestedFor(urlEqualTo("/ctx.jsonld")));
	}

	@Test
	void when_NoContextAvailable_then_NothingEmittedAndErrorLogged() {
		stubPage(1, "True", "\"etag1\"", events("e1"));
		final var repository = new InMemoryCloudEventsCursorRepository();

		create(new HashMap<>(), repository).run();

		verifyNoInteractions(executor);
		assertThat(repository.get(PIPELINE)).isEmpty();
		assertThat(logs.list).anyMatch(event -> event.getLevel() == Level.ERROR);
	}

	@Test
	void when_LinkedContextDoesNotMapDataAsJson_then_NothingEmittedAndErrorLogged() {
		stubFor(get(urlEqualTo("/ctx.jsonld")).willReturn(aResponse().withHeader("Content-Type", "application/ld+json")
				.withBody("{\"@context\": {\"@vocab\": \"https://example.org/vocab#\"}}")));
		stubFor(pageRequest(1).willReturn(okJson(events("e1")).withHeader("X-Page-Complete", "True")
				.withHeader("Link", CONTEXT_LINK)));
		final var repository = new InMemoryCloudEventsCursorRepository();

		create(new HashMap<>(), repository).run();

		verifyNoInteractions(executor);
		assertThat(repository.get(PIPELINE)).isEmpty();
		assertThat(logs.list).anyMatch(event -> event.getLevel() == Level.ERROR);
	}

	@Test
	void when_ServerError_then_NothingEmittedAndCursorUnchanged() {
		stubFor(pageRequest(1).willReturn(serverError()));
		final var repository = new InMemoryCloudEventsCursorRepository();

		create(withOverride(), repository).run();

		verifyNoInteractions(executor);
		assertThat(repository.get(PIPELINE)).isEmpty();
		assertThat(logs.list).anyMatch(event -> event.getLevel() == Level.ERROR);
	}

	@Test
	void when_ApiKeyConfigured_then_HeaderSentOnEveryRequestAndNeverLogged() {
		stubPage(1, "True", "\"etag1\"", events("e1"));
		stubPage(2, "False", "\"etag2\"", events("e2"));
		final Map<String, String> config = withOverride();
		config.put("auth.type", "API_KEY");
		config.put("auth.api-key", API_KEY_VALUE);
		config.put("auth.api-key-header", "x-api-key");
		((Logger) LoggerFactory.getLogger(LdioCloudEventsHttpIn.class)).setLevel(Level.TRACE);

		try {
			create(config, new InMemoryCloudEventsCursorRepository()).run();
		} finally {
			((Logger) LoggerFactory.getLogger(LdioCloudEventsHttpIn.class)).setLevel(null);
		}

		final RequestPatternBuilder all = getRequestedFor(urlPathEqualTo(FEED));
		assertThat(findAll(all)).hasSize(2)
				.allSatisfy(request -> assertThat(request.getHeader("x-api-key")).isEqualTo(API_KEY_VALUE));
		assertThat(logs.list).noneMatch(event -> event.getFormattedMessage().contains(API_KEY_VALUE));
	}

	private void stubPage(int page, String complete, String etag, String body) {
		stubFor(pageRequest(page).willReturn(aResponse().withStatus(200)
				.withHeader("Content-Type", "application/cloudevents-batch+json")
				.withHeader("X-Page-Complete", complete)
				.withHeader("ETag", etag)
				.withBody(body)));
	}

	private static com.github.tomakehurst.wiremock.client.MappingBuilder pageRequest(int page) {
		return get(urlPathEqualTo(FEED)).withQueryParam("pagina", equalTo(String.valueOf(page)));
	}

	private static void stubContext() {
		stubFor(get(urlEqualTo("/ctx.jsonld")).willReturn(aResponse().withHeader("Content-Type", "application/ld+json")
				.withBody(CloudEventsTestContext.envelopeContext().toString())));
	}

	private static String events(String... ids) {
		final List<String> events = new ArrayList<>();
		for (String id : ids) {
			events.add("""
					{"specversion": "1.0", "id": "%s", "source": "https://example.org/feed",
					 "type": "https://example.org/events/created", "time": "2026-01-01T10:00:00Z",
					 "dataschema": "https://example.org/schemas/thing",
					 "data": {"thing": "https://example.org/things/%s"}}""".formatted(id, id));
		}
		return "[" + String.join(",", events) + "]";
	}

	private Map<String, String> withOverride() {
		final Map<String, String> config = new HashMap<>();
		config.put("envelope-context", CloudEventsTestContext.envelopeContext().toString());
		return config;
	}

	private ComponentProperties properties(Map<String, String> extra) {
		final Map<String, String> config = new HashMap<>(extra);
		config.put("url", baseUrl + FEED + "?type=things");
		config.put("retries.enabled", "false");
		return new ComponentProperties(PIPELINE, LdioCloudEventsHttpIn.NAME, config);
	}

	private LdioCloudEventsHttpIn create(Map<String, String> extra, CloudEventsCursorRepository repository) {
		final ComponentProperties properties = properties(extra);
		final var input = new LdioCloudEventsHttpIn(executor, LdioObserver.register(LdioCloudEventsHttpIn.NAME, PIPELINE, null),
				new LdioRequestExecutorSupplier().getRequestExecutor(properties),
				LdioCloudEventsHttpInProperties.fromComponentProperties(properties), repository, publisher);
		inputs.add(input);
		return input;
	}

	private List<Model> emittedModels() {
		final ArgumentCaptor<Model> captor = ArgumentCaptor.forClass(Model.class);
		verify(executor, atLeast(0)).transformLinkedData(captor.capture());
		return captor.getAllValues();
	}

	private List<String> emittedIds() {
		return emittedModels().stream()
				.map(model -> model.listObjectsOfProperty(ResourceFactory.createProperty(CloudEventsVocabulary.ID))
						.next().asLiteral().getString())
				.toList();
	}
}
