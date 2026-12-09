package org.openldes.ldi.cloudevents;

import jakarta.json.*;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.sparql.util.Context;
import org.apache.jena.vocabulary.RDF;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses a JSON array of CloudEvents (or one event) to one RDF model per event, using a JSON-LD context.
 */
public class CloudEventsEnvelopeParser {

	private static final String LD_CONTEXT = "@context";
	private static final Property CE_DATA = ResourceFactory.createProperty(CloudEventsVocabulary.DATA);

	private final JsonArray contextArray;
	private final Context jenaContext;

	public CloudEventsEnvelopeParser(List<Object> contexts, Context jenaContext) {
		final JsonArrayBuilder builder = Json.createArrayBuilder();
		for (Object context : contexts) {
			if (context instanceof String iri) {
				builder.add(iri);
			} else if (context instanceof JsonObject object) {
				builder.add(object.containsKey(LD_CONTEXT) ? object.get(LD_CONTEXT) : object);
			} else {
				throw new IllegalArgumentException("Context must be an IRI or a JSON object: " + context);
			}
		}
		this.contextArray = builder.build();
		this.jenaContext = jenaContext;
	}

	public List<Model> parse(String body) {
		final JsonStructure json;
		try (JsonReader reader = Json.createReader(new StringReader(body))) {
			json = reader.read();
		}
		final List<JsonValue> events = json instanceof JsonArray array ? array : List.of(json);
		final List<Model> models = new ArrayList<>();
		for (JsonValue event : events) {
			if (!(event instanceof JsonObject object)) {
				throw new IllegalArgumentException("A CloudEvent must be a JSON object: " + event);
			}
			models.add(parseEvent(object));
		}
		return models;
	}

	private Model parseEvent(JsonObject event) {
		final String eventId = event.getString("id", "<no id>");
		for (var entry : event.entrySet()) {
			if (!"data".equals(entry.getKey())) {
				rejectKeywords(eventId, entry.getKey(), entry.getValue());
			}
		}
		// JSON-LD turns "data": null into an rdf:JSON literal "null"; a null data means: no data
		final JsonObjectBuilder builder = Json.createObjectBuilder(event).add(LD_CONTEXT, contextArray);
		if (JsonValue.NULL.equals(event.get("data"))) {
			builder.remove("data");
		}
		final JsonObject withContext = builder.build();
		final Model model = ModelFactory.createDefaultModel();
		RDFParser.fromString(withContext.toString(), Lang.JSONLD).context(jenaContext).parse(model);
		final JsonValue data = event.get("data");
		if ((data instanceof JsonObject || data instanceof JsonArray) && !hasJsonData(model)) {
			throw new DataNotJsonLiteralException(event.getString("id", "<no id>"));
		}
		return model;
	}

	/** JSON-LD keywords in an event would let the feed steer the parser (e.g. remote or file: contexts). */
	private static void rejectKeywords(String eventId, String key, JsonValue value) {
		if (key.startsWith("@")) {
			throw new IllegalArgumentException(
					"CloudEvent '%s' contains the JSON-LD keyword '%s', which is not allowed in an event".formatted(eventId, key));
		}
		if (value instanceof JsonObject object) {
			object.forEach((k, v) -> rejectKeywords(eventId, k, v));
		} else if (value instanceof JsonArray array) {
			array.forEach(v -> rejectKeywords(eventId, key, v));
		}
	}

	private boolean hasJsonData(Model model) {
		return model.listObjectsOfProperty(CE_DATA)
				.filterKeep(o -> o.isLiteral() && RDF.dtRDFJSON.getURI().equals(o.asLiteral().getDatatypeURI()))
				.hasNext();
	}
}
