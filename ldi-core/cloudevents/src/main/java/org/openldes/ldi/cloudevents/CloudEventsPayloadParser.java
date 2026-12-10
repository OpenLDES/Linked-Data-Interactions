package org.openldes.ldi.cloudevents;

import jakarta.json.*;
import org.apache.jena.rdf.model.*;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RiotException;
import org.apache.jena.sparql.util.Context;
import org.apache.jena.vocabulary.RDF;
import org.openldes.ldi.types.LdiOneToOneTransformer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Parses the <code>ce:data</code> payload (an <code>rdf:JSON</code> literal) of a CloudEvent to RDF, with a
 * JSON-LD context chosen by the event's <code>ce:dataschema</code>. The triples are added to the event model.
 * Events without a mapped schema, without data, or whose data contains JSON-LD keywords are left unchanged.
 */
public class CloudEventsPayloadParser implements LdiOneToOneTransformer {

	private static final Logger LOGGER = LoggerFactory.getLogger(CloudEventsPayloadParser.class);
	private static final int MAX_REPORTED_SCHEMAS = 100;
	private static final int MAX_LOGGED_LENGTH = 200;
	private static final String LD_CONTEXT = "@context";
	private static final String LD_TYPE = "@type";
	private static final String LD_VALUE = "@value";
	private static final Property DATA = ResourceFactory.createProperty(CloudEventsVocabulary.DATA);
	private static final Property DATASCHEMA = ResourceFactory.createProperty(CloudEventsVocabulary.DATASCHEMA);

	private final Map<String, JsonValue> contextsByDataschema = new HashMap<>();
	/** One resolved JSON-LD context per distinct configured context value. */
	private final Map<Object, JsonValue> resolved = new HashMap<>();
	private final Set<String> reportedSchemas = ConcurrentHashMap.newKeySet();
	private final Context jenaContext;

	public CloudEventsPayloadParser(Map<String, Object> contextsByDataschema, Context jenaContext) {
		this.jenaContext = jenaContext;
		contextsByDataschema.forEach((schema, context) ->
				this.contextsByDataschema.put(schema, resolved.computeIfAbsent(context, CloudEventsPayloadParser::resolve)));
	}

	private static JsonValue resolve(Object context) {
		if (context instanceof String iri) {
			if (iri.startsWith("file:") || iri.startsWith("http://") || iri.startsWith("https://")) {
				return Json.createValue(iri);
			}
			throw new IllegalArgumentException("Context IRI must be a file: URI or an http(s) URL: " + iri);
		}
		if (context instanceof JsonObject object) {
			return object.containsKey(LD_CONTEXT) ? object.get(LD_CONTEXT) : object;
		}
		throw new IllegalArgumentException("Context must be an IRI or a JSON object: " + context);
	}

	int reportedSchemaCount() {
		return reportedSchemas.size();
	}

	int resolvedContextCount() {
		return resolved.size();
	}

	@Override
	public Model transform(Model event) {
		final Statement dataStatement = findData(event);
		if (dataStatement == null) {
			return event;
		}
		final Resource subject = dataStatement.getSubject();
		final Statement schemaStatement = subject.getProperty(DATASCHEMA);
		if (schemaStatement == null || !schemaStatement.getObject().isLiteral()) {
			return event;
		}
		final String schema = schemaStatement.getLiteral().getLexicalForm();
		final JsonValue context = contextsByDataschema.get(schema);
		if (context == null) {
			reportUnmappedSchema(schema);
			return event;
		}
		addPayload(event, subject, schema, context, dataStatement.getLiteral().getLexicalForm());
		return event;
	}

	private void reportUnmappedSchema(String schema) {
		if (reportedSchemas.size() < MAX_REPORTED_SCHEMAS && reportedSchemas.add(schema) && LOGGER.isDebugEnabled()) {
			LOGGER.debug("No payload context for dataschema {}: payload left as rdf:JSON", truncate(schema));
		}
	}

	private void addPayload(Model event, Resource subject, String schema, JsonValue context, String json) {
		try {
			final JsonValue data;
			try (JsonReader reader = Json.createReader(new StringReader(json))) {
				data = reader.readValue();
			}
			if (!(data instanceof JsonObject object) || containsKeyword(object)) {
				if ((data instanceof JsonObject || data instanceof JsonArray) && LOGGER.isWarnEnabled()) {
					LOGGER.warn("Payload of event {} (dataschema {}) contains JSON-LD keywords or is not an object: left unchanged",
							eventId(subject), truncate(schema));
				}
				return;
			}
			final JsonObject withContext = Json.createObjectBuilder(object).add(LD_CONTEXT, context).build();
			final Model payload = ModelFactory.createDefaultModel();
			RDFParser.fromString(withContext.toString(), Lang.JSONLD).context(jenaContext).parse(payload);
			event.add(payload);
		} catch (RiotException | JsonException e) {
			if (LOGGER.isWarnEnabled()) {
				LOGGER.warn("Payload of event {} (dataschema {}) could not be parsed ({}): left unchanged",
						eventId(subject), truncate(schema), e.getClass().getSimpleName());
			}
		}
	}

	private static String truncate(String value) {
		return value.length() > MAX_LOGGED_LENGTH ? value.substring(0, MAX_LOGGED_LENGTH) : value;
	}

	private static String eventId(Resource subject) {
		final Statement id = subject.getProperty(ResourceFactory.createProperty(CloudEventsVocabulary.ID));
		return id != null && id.getObject().isLiteral() ? truncate(id.getLiteral().getLexicalForm()) : "<no id>";
	}

	private static Statement findData(Model event) {
		final StmtIterator it = event.listStatements(null, DATA, (RDFNode) null);
		try {
			while (it.hasNext()) {
				final Statement s = it.next();
				if (s.getObject().isLiteral()
						&& RDF.dtRDFJSON.getURI().equals(s.getLiteral().getDatatypeURI())) {
					return s;
				}
			}
		} finally {
			it.close();
		}
		return null;
	}

	private static final Set<String> ALLOWED_KEYWORDS = Set.of(LD_TYPE, LD_VALUE, "@language", "@direction");
	private static final Set<String> VALUE_OBJECT_KEYS = Set.of(LD_VALUE, "@language", LD_TYPE, "@direction");

	/**
	 * Any JSON-LD keyword at any depth other than @type, @value, @language and @direction: the feed must not steer
	 * the JSON-LD processor. An object with @value must be a plain value object: only value keywords, scalar @value. The allowed keywords cannot fetch a document or create a named or shared node; every
	 * other one (@context, @import, @id, @graph, @included, ...) is refused.
	 */
	private static boolean containsKeyword(JsonValue value) {
		if (value instanceof JsonObject object) {
			if (object.containsKey(LD_VALUE)
					&& (!VALUE_OBJECT_KEYS.containsAll(object.keySet()) || object.get(LD_VALUE) instanceof JsonStructure)) {
				return true;
			}
			if (object.containsKey(LD_TYPE) && !isStringOrStrings(object.get(LD_TYPE))) {
				return true;
			}
			return object.entrySet().stream()
					.anyMatch(e -> (e.getKey().startsWith("@") && !ALLOWED_KEYWORDS.contains(e.getKey()))
							|| containsKeyword(e.getValue()));
		}
		if (value instanceof JsonArray array) {
			return array.stream().anyMatch(CloudEventsPayloadParser::containsKeyword);
		}
		return false;
	}

	private static boolean isStringOrStrings(JsonValue value) {
		return value instanceof JsonString
				|| value instanceof JsonArray array && array.stream().allMatch(v -> v instanceof JsonString);
	}
}
