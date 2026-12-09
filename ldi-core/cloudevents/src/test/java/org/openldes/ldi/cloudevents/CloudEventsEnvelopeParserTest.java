package org.openldes.ldi.cloudevents;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.vocabulary.RDF;
import org.junit.jupiter.api.Test;
import org.openldes.ldi.rdf.parser.JenaContextProvider;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CloudEventsEnvelopeParserTest {

	private static final org.apache.jena.sparql.util.Context JENA = JenaContextProvider.create().getContext();
	private static final Property ID = prop(CloudEventsVocabulary.ID);
	private static final Property TYPE = prop(CloudEventsVocabulary.TYPE);
	private static final Property TIME = prop(CloudEventsVocabulary.TIME);
	private static final Property DATASCHEMA = prop(CloudEventsVocabulary.DATASCHEMA);
	private static final Property DATA = prop(CloudEventsVocabulary.DATA);

	private final CloudEventsEnvelopeParser parser = new CloudEventsEnvelopeParser(
			List.of(CloudEventsTestContext.envelopeContext()), JENA);

	private static Property prop(String iri) {
		return ResourceFactory.createProperty(iri);
	}

	private static String batch() throws IOException {
		try (var in = CloudEventsEnvelopeParserTest.class.getResourceAsStream("/batch.json")) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@Test
	void parses_one_model_per_event() throws IOException {
		assertThat(parser.parse(batch())).hasSize(3);
	}

	@Test
	void event_with_object_data() throws IOException {
		Model model = parser.parse(batch()).get(0);
		var event = model.listSubjectsWithProperty(ID).next();

		assertThat(event.getProperty(ID).getLiteral().getDatatype()).isEqualTo(XSDDatatype.XSDstring);
		assertThat(event.getProperty(ID).getLiteral().getLexicalForm()).isEqualTo("1");
		assertThat(event.getProperty(TYPE).getString()).isEqualTo("https://example.org/events/created");
		assertThat(event.getProperty(TIME).getLiteral().getDatatype()).isEqualTo(XSDDatatype.XSDdateTime);
		assertThat(event.getProperty(DATASCHEMA).getLiteral().getDatatype()).isEqualTo(XSDDatatype.XSDanyURI);

		var data = model.listObjectsOfProperty(DATA).toList();
		assertThat(data).hasSize(1);
		var literal = data.get(0).asLiteral();
		assertThat(literal.getDatatypeURI()).isEqualTo("http://www.w3.org/1999/02/22-rdf-syntax-ns#JSON");
		JsonObject parsed = Json.createReader(new StringReader(literal.getLexicalForm())).readObject();
		assertThat(parsed).isEqualTo(Json.createReader(new StringReader(
				"{\"thing\": \"https://example.org/things/1\", \"names\": [\"a\", \"b\"], \"count\": 2}")).readObject());
		assertThat(RDF.dtRDFJSON.getURI()).isEqualTo(literal.getDatatypeURI());
	}

	@Test
	void event_with_null_data_has_no_data_triple() throws IOException {
		Model model = parser.parse(batch()).get(1);
		assertThat(model.listObjectsOfProperty(DATA).toList()).isEmpty();
		assertThat(model.listObjectsOfProperty(ID).toList()).hasSize(1);
	}

	@Test
	void event_without_dataschema() throws IOException {
		Model model = parser.parse(batch()).get(2);
		assertThat(model.listObjectsOfProperty(DATASCHEMA).toList()).isEmpty();
		assertThat(model.listObjectsOfProperty(DATA).toList()).hasSize(1);
	}

	@Test
	void single_event_object() {
		var models = parser.parse("{\"specversion\":\"1.0\",\"id\":\"x\",\"data\":{\"a\":1}}");
		assertThat(models).hasSize(1);
	}

	@Test
	void extension_context_maps_extra_field() {
		JsonObject ext = Json.createReader(new StringReader(
				"{\"eventkind\": \"https://example.org/ext#eventkind\"}")).readObject();
		var p = new CloudEventsEnvelopeParser(List.of(CloudEventsTestContext.envelopeContext(), ext), JENA);
		Model model = p.parse("{\"specversion\":\"1.0\",\"id\":\"x\",\"eventkind\":\"created\"}").get(0);
		assertThat(model.contains(null, prop("https://example.org/ext#eventkind"), "created")).isTrue();
	}

	@Test
	void extension_context_redefining_protected_term_fails() {
		JsonObject ext = Json.createReader(new StringReader(
				"{\"type\": \"https://example.org/ext#type\"}")).readObject();
		var p = new CloudEventsEnvelopeParser(List.of(CloudEventsTestContext.envelopeContext(), ext), JENA);
		assertThatThrownBy(() -> p.parse("{\"specversion\":\"1.0\",\"id\":\"x\",\"type\":\"t\"}"))
				.isInstanceOf(RuntimeException.class);
	}

	@Test
	void context_not_mapping_data_as_json_fails() {
		JsonObject vocab = Json.createReader(new StringReader(
				"{\"@context\": {\"@vocab\": \"https://example.org/v#\"}}")).readObject();
		var p = new CloudEventsEnvelopeParser(List.of(vocab), JENA);
		assertThatThrownBy(() -> p.parse("{\"id\":\"x\",\"data\":{\"a\":1}}"))
				.isInstanceOf(DataNotJsonLiteralException.class);
	}

	@Test
	void event_with_own_context_is_rejected() {
		assertThatThrownBy(() -> parser.parse("{\"@context\":\"file:///etc/passwd\",\"id\":\"x\"}"))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("@context").hasMessageContaining("'x'");
	}

	@Test
	void event_with_graph_or_nested_keyword_is_rejected() {
		assertThatThrownBy(() -> parser.parse("{\"@graph\":[],\"id\":\"x\"}"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> parser.parse("{\"id\":\"x\",\"ext\":{\"@id\":\"https://example.org/a\"}}"))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void keywords_inside_data_are_inert() {
		var models = parser.parse("{\"id\":\"x\",\"data\":{\"@context\":\"file:///etc/passwd\"}}");
		assertThat(models).hasSize(1);
	}
}
