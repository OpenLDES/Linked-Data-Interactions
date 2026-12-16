package org.openldes.ldio.connector.groups;

import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.LdioPropertyGroup;

/**
 * Properties read by {@code LdiRdfWriterProperties}: how a connector serialises RDF.
 */
@LdioPropertyGroup(
		id = "rdf-writer",
		prefix = "rdf-writer",
		description = "How the model is serialised.",
		properties = {
				@LdioProperty(name = "content-type", defaultValue = "text/turtle", example = "application/ld+json",
						description = "Target content type.",
						supportedValues = "Any type supported by [Apache Jena](https://jena.apache.org/documentation/io/rdf-input.html#determining-the-rdf-syntax)"),
				@LdioProperty(name = "frame",
						description = "Additional JSON-LD Frame to format the outputted JSON-LD Object.",
						example = "See https://www.w3.org/TR/json-ld11-framing/#sample-library-frame",
						supportedValues = "Any valid JSON Object that describes a JSON-LD Frame")
		})
public final class RdfWriterPropertyGroup {
	private RdfWriterPropertyGroup() {
	}
}
