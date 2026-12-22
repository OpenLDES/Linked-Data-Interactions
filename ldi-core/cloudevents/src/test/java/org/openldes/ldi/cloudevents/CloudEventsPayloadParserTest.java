package org.openldes.ldi.cloudevents;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.sparql.util.Context;
import org.apache.jena.vocabulary.RDF;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.openldes.ldi.rdf.parser.JenaContextProvider;

import java.io.IOException;
import java.io.StringReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CloudEventsPayloadParserTest {

	private static final Context JENA = JenaContextProvider.create().getContext();
	private static final String SCHEMA_A = "https://example.org/schema/a";
	private static final String SCHEMA_B = "https://example.org/schema/b";
	private static final String GENERIEK = "https://data.vlaanderen.be/ns/generiek#";
	private static final String CF = "https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#";
	private static final String EX = "https://example.org/ns#";

	private static final String DATA = """
			{"objectId": "1", "naamruimte": "https://example.org/id/thing",
			 "versieId": "2026-01-01T00:00:00+01:00",
			 "attributen": [
			   {"naam": "status", "oudeWaarde": null, "nieuweWaarde": "https://example.org/concept/a"},
			   {"naam": "label", "oudeWaarde": [], "nieuweWaarde": [{"@value": "X", "@language": "nl"}]}
			 ]}""";

	private final CloudEventsEnvelopeParser envelope = new CloudEventsEnvelopeParser(
			List.of(CloudEventsTestContext.envelopeContext()), JENA);

	private static Property prop(String iri) {
		return ResourceFactory.createProperty(iri);
	}

	private static String path() throws URISyntaxException {
		return Path.of(CloudEventsPayloadParserTest.class.getResource("/payload-context.jsonld").toURI())
				.toUri().toString();
	}

	private static JsonObject inlineContext() throws IOException {
		try (var in = CloudEventsPayloadParserTest.class.getResourceAsStream("/payload-context.jsonld");
			 var reader = Json.createReader(new StringReader(new String(in.readAllBytes(), StandardCharsets.UTF_8)))) {
			return reader.readObject();
		}
	}

	private Model event(String dataschema, String dataJson) {
		String schema = dataschema == null ? "" : "\"dataschema\": \"" + dataschema + "\",";
		String data = dataJson == null ? "" : ", \"data\": " + dataJson;
		return envelope.parse("""
				{"specversion": "1.0", "id": "1", "source": "https://example.org/feed",
				 "type": "https://example.org/events/changed", %s
				 "time": "2026-01-01T00:00:00Z"%s}""".formatted(schema, data)).get(0);
	}

	@Test
	void parses_payload_with_file_context() throws Exception {
		Model model = event(SCHEMA_A, DATA);
		long before = model.size();
		CloudEventsPayloadParser parser = new CloudEventsPayloadParser(Map.of(SCHEMA_A, path()), JENA);

		Model result = parser.transform(model);

		assertThat(result).isSameAs(model);
		assertThat(result.size()).isGreaterThan(before);
		assertThat(result.contains(null, prop(GENERIEK + "lokaleIdentificator"), "1")).isTrue();
		Resource status = result.listSubjectsWithProperty(RDF.type, ResourceFactory.createResource(EX + "status")).next();
		RDFNode nieuw = status.getProperty(prop(CF + "nieuweWaarde")).getObject();
		assertThat(nieuw.isURIResource()).isTrue();
		assertThat(nieuw.asResource().getURI()).isEqualTo("https://example.org/concept/a");
		Resource label = result.listSubjectsWithProperty(RDF.type, ResourceFactory.createResource(EX + "label")).next();
		var lit = label.getProperty(prop(CF + "nieuweWaarde")).getLiteral();
		assertThat(lit.getLexicalForm()).isEqualTo("X");
		assertThat(lit.getLanguage()).isEqualTo("nl");
		assertThat(result.contains(null, prop(CloudEventsVocabulary.ID), "1")).isTrue();
	}

	@Test
	void parses_payload_with_inline_context() throws Exception {
		Model model = event(SCHEMA_A, DATA);
		new CloudEventsPayloadParser(Map.of(SCHEMA_A, inlineContext()), JENA).transform(model);
		assertThat(model.contains(null, prop(GENERIEK + "lokaleIdentificator"), "1")).isTrue();
	}

	@Test
	void unmapped_dataschema_leaves_model_unchanged() throws Exception {
		Model model = event("https://example.org/schema/other", DATA);
		Model copy = org.apache.jena.rdf.model.ModelFactory.createDefaultModel().add(model);
		Model result = new CloudEventsPayloadParser(Map.of(SCHEMA_A, path()), JENA).transform(model);
		assertThat(result.isIsomorphicWith(copy)).isTrue();
	}

	@Test
	void event_without_data_is_unchanged() throws Exception {
		Model model = event(SCHEMA_A, null);
		Model copy = org.apache.jena.rdf.model.ModelFactory.createDefaultModel().add(model);
		Model result = new CloudEventsPayloadParser(Map.of(SCHEMA_A, path()), JENA).transform(model);
		assertThat(result.isIsomorphicWith(copy)).isTrue();
	}

	@Test
	void event_without_dataschema_is_unchanged() throws Exception {
		Model model = event(null, DATA);
		Model copy = org.apache.jena.rdf.model.ModelFactory.createDefaultModel().add(model);
		Model result = new CloudEventsPayloadParser(Map.of(SCHEMA_A, path()), JENA).transform(model);
		assertThat(result.isIsomorphicWith(copy)).isTrue();
	}

	@Test
	void data_with_context_at_any_depth_is_unchanged() throws Exception {
		for (String data : List.of(
				"{\"@context\": \"file:///etc/passwd\", \"objectId\": \"1\"}",
				"{\"objectId\": \"1\", \"attributen\": [{\"naam\": \"status\", \"nieuweWaarde\": {\"@context\": \"http://localhost:1/x\"}}]}",
				"[{\"a\": {\"@id\": \"x\"}}]",
				"{\"objectId\": \"1\", \"x\": {\"@value\": \"v\", \"@context\": \"file:///etc/passwd\"}}")) {
			Model model = event(SCHEMA_A, data);
			Model copy = org.apache.jena.rdf.model.ModelFactory.createDefaultModel().add(model);
			Model result = new CloudEventsPayloadParser(Map.of(SCHEMA_A, path()), JENA).transform(model);
			assertThat(result.isIsomorphicWith(copy)).as(data).isTrue();
		}
	}

	@Test
	void node_object_with_type_inside_attribute_value_is_parsed() {
		JsonObject context = Json.createReader(new StringReader("""
				{"@context": {"V": "https://example.org/vocab#", "Shape": "V:Shape", "coordinates": "V:coordinates",
				 "attributen": {"@id": "V:attributen", "@container": "@set",
				   "@context": {"naam": "@type", "nieuweWaarde": "V:nieuweWaarde", "geometrie": "V:geometrie"}}}}"""))
				.readObject();
		Model model = event(SCHEMA_A, """
				{"attributen": [{"naam": "geometrie", "nieuweWaarde": [{"@type": "Shape", "coordinates": "1 2"}]}]}""");
		new CloudEventsPayloadParser(Map.of(SCHEMA_A, context), JENA).transform(model);

		Resource point = model.listSubjectsWithProperty(RDF.type,
				ResourceFactory.createResource("https://example.org/vocab#Shape")).next();
		assertThat(point.isAnon()).isTrue();
		assertThat(point.getProperty(prop("https://example.org/vocab#coordinates")).getString()).isEqualTo("1 2");
	}

	@Test
	void id_keyword_in_data_is_unchanged() throws Exception {
		Model model = event(SCHEMA_A, "{\"objectId\": \"1\", \"attributen\": [{\"naam\": \"status\", \"nieuweWaarde\": {\"@id\": \"https://example.org/x\"}}]}");
		Model copy = org.apache.jena.rdf.model.ModelFactory.createDefaultModel().add(model);
		new CloudEventsPayloadParser(Map.of(SCHEMA_A, path()), JENA).transform(model);
		assertThat(model.isIsomorphicWith(copy)).isTrue();
	}

	@Test
	void same_context_for_two_schemas_is_resolved_once() throws Exception {
		CloudEventsPayloadParser parser = new CloudEventsPayloadParser(
				Map.of(SCHEMA_A, path(), SCHEMA_B, path()), JENA);

		Model a = parser.transform(event(SCHEMA_A, DATA));
		Model b = parser.transform(event(SCHEMA_B, DATA));

		assertThat(a.contains(null, prop(GENERIEK + "lokaleIdentificator"), "1")).isTrue();
		assertThat(b.contains(null, prop(GENERIEK + "lokaleIdentificator"), "1")).isTrue();
		assertThat(parser.resolvedContextCount()).isEqualTo(1);
	}

	@Test
	void reported_unmapped_schemas_are_bounded() throws Exception {
		CloudEventsPayloadParser parser = new CloudEventsPayloadParser(Map.of(SCHEMA_A, path()), JENA);
		for (int i = 0; i < 150; i++) {
			parser.transform(event("https://example.org/schema/unknown" + i, DATA));
		}
		assertThat(parser.reportedSchemaCount()).isLessThanOrEqualTo(100);
	}

	private List<ILoggingEvent> warningsFor(String dataJson, boolean rawLiteral) throws Exception {
		ch.qos.logback.classic.Logger logger = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(CloudEventsPayloadParser.class);
		ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		logger.addAppender(appender);
		try {
			Model model = event(SCHEMA_A, rawLiteral ? "{}" : dataJson);
			if (rawLiteral) {
				var data = model.listStatements(null, prop(CloudEventsVocabulary.DATA), (RDFNode) null).next();
				data.getSubject().removeAll(prop(CloudEventsVocabulary.DATA));
				data.getSubject().addLiteral(prop(CloudEventsVocabulary.DATA),
						model.createTypedLiteral(dataJson, RDF.dtRDFJSON));
			}
			Model copy = org.apache.jena.rdf.model.ModelFactory.createDefaultModel().add(model);
			Model result = new CloudEventsPayloadParser(Map.of(SCHEMA_A, path()), JENA).transform(model);
			assertThat(result.isIsomorphicWith(copy)).as(dataJson).isTrue();
			return appender.list.stream().filter(e -> e.getLevel() == Level.WARN).toList();
		} finally {
			logger.detachAppender(appender);
		}
	}

	@Test
	void malformed_payloads_are_left_unchanged_with_one_warning() throws Exception {
		for (String data : List.of("{\"objectId\": \"1\", \"x\": {\"@type\": 5}}",
				"{\"objectId\": \"1\", \"x\": {\"@type\": {}}}")) {
			var warnings = warningsFor(data, false);
			assertThat(warnings).as(data).hasSize(1);
			assertThat(warnings.get(0).getFormattedMessage()).contains("event 1").doesNotContain("objectId");
		}
	}

	@Test
	void invalid_value_objects_are_left_unchanged() throws Exception {
		for (String data : List.of("{\"x\": {\"@value\": [1, 2]}}",
				"{\"x\": {\"@value\": \"v\", \"extra\": \"y\"}}",
				"{\"x\": {\"@value\": {\"a\": 1}, \"@type\": \"@json\"}}")) {
			warningsFor(data, false);
		}
	}

	@Test
	void invalid_json_in_the_literal_is_left_unchanged_with_a_warning() throws Exception {
		assertThat(warningsFor("{not json", true)).hasSize(1);
	}
}
