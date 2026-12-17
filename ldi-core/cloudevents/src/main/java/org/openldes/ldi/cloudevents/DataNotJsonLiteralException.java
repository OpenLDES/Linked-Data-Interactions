package org.openldes.ldi.cloudevents;

/**
 * Thrown when the data of a CloudEvent is a JSON object or array, but the applied context does not map it to a
 * <code>ce:data</code> literal of datatype <code>rdf:JSON</code>.
 */
public class DataNotJsonLiteralException extends RuntimeException {

	public DataNotJsonLiteralException(String eventId) {
		super("Data of CloudEvent '%s' is not a ce:data rdf:JSON literal: the context must map data with \"@type\": \"@json\""
				.formatted(eventId));
	}
}
