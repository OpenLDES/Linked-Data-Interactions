package org.openldes.ldi.cloudevents;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/** The CloudEvents envelope context that the tests use; operators configure their own. */
final class CloudEventsTestContext {
	private CloudEventsTestContext() {
	}

	static JsonObject envelopeContext() {
		try (InputStream in = CloudEventsTestContext.class.getResourceAsStream("/cloudevents-context.jsonld");
			 JsonReader reader = Json.createReader(in)) {
			return reader.readObject();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
