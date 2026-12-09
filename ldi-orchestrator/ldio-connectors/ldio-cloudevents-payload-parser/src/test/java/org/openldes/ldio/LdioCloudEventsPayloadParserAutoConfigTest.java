package org.openldes.ldio;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ResourceFactory;
import org.junit.jupiter.api.Test;
import org.openldes.ldi.cloudevents.CloudEventsEnvelopeParser;
import org.openldes.ldi.rdf.parser.JenaContextProvider;
import org.openldes.ldio.config.LdioCloudEventsPayloadParserAutoConfig;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.ConfigPropertyMissingException;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openldes.ldio.LdioCloudEventsPayloadParser.NAME;

class LdioCloudEventsPayloadParserAutoConfigTest {

	private static final String SCHEMA = "https://example.org/s.json";
	private static final String LOKALE_ID = "https://data.vlaanderen.be/ns/generiek#lokaleIdentificator";
	private static final String EVENT = """
			{"specversion": "1.0", "id": "1", "source": "https://example.org/feed",
			 "type": "https://example.org/events/changed", "dataschema": "%s",
			 "time": "2026-01-01T00:00:00Z",
			 "data": {"objectId": "1", "naamruimte": "https://example.org/id/thing",
			          "versieId": "2026-01-01T00:00:00+01:00", "attributen": []}}""".formatted(SCHEMA);

	private final LdioTransformerConfigurator configurator =
			new LdioCloudEventsPayloadParserAutoConfig().ldioCloudEventsPayloadParserConfigurator();

	private static String resourcePath() throws Exception {
		return Path.of(LdioCloudEventsPayloadParserAutoConfigTest.class
				.getResource("/payload-context.jsonld").toURI()).toString();
	}

	private static Model event() {
		var envelope = new CloudEventsEnvelopeParser(List.of(CloudEventsTestContext.envelopeContext()),
				JenaContextProvider.create().getContext());
		return envelope.parse(EVENT).get(0);
	}

	private List<Model> run(Map<String, String> config) {
		LdioTransformer transformer = configurator.configure(new ComponentProperties("p", NAME, config));
		List<Model> received = new ArrayList<>();
		LdioTransformer.link(transformer, List.of(new LdioTransformer() {
			@Override
			public void apply(Model model) {
				received.add(model);
			}
		}));
		transformer.apply(event());
		return received;
	}

	@Test
	void context_given_as_filesystem_path() throws Exception {
		var received = run(Map.of("payload-contexts.0.dataschema", SCHEMA, "payload-contexts.0.context", resourcePath()));
		assertThat(received).hasSize(1);
		assertThat(received.get(0).contains(null, ResourceFactory.createProperty(LOKALE_ID), "1")).isTrue();
	}

	@Test
	void context_given_as_file_uri_and_second_entry() throws Exception {
		var uri = Path.of(resourcePath()).toUri().toString();
		var received = run(Map.of(
				"payload-contexts.0.dataschema", "https://example.org/other.json",
				"payload-contexts.0.context", "{\"@context\": {}}",
				"payload-contexts.1.dataschema", SCHEMA,
				"payload-contexts.1.context", uri));
		assertThat(received.get(0).contains(null, ResourceFactory.createProperty(LOKALE_ID), "1")).isTrue();
	}

	@Test
	void missing_payload_contexts_fails() {
		var props = new ComponentProperties("p", NAME, Map.of());
		assertThatThrownBy(() -> configurator.configure(props))
				.isInstanceOf(ConfigPropertyMissingException.class)
				.hasMessageContaining("payload-contexts.0.dataschema");
	}
}
