package org.openldes.ldio;

import org.apache.jena.rdf.model.Model;
import org.openldes.ldi.cloudevents.CloudEventsPayloadParser;
import org.openldes.ldio.pipeline.creation.LdioTransformer;

public class LdioCloudEventsPayloadParser extends LdioTransformer {
	public static final String NAME = "Ldio:CloudEventsPayloadParser";

	private final CloudEventsPayloadParser parser;

	public LdioCloudEventsPayloadParser(CloudEventsPayloadParser parser) {
		this.parser = parser;
	}

	@Override
	public void apply(Model model) {
		next(parser.transform(model));
	}
}
