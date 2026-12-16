package com.example.ldio;

import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

/**
 * Registers {@link TripleCountOut} with LDIO. See {@link TagTransformerConnector} for how the registration works.
 */
@LdioConnector(
		name = TripleCountOut.NAME,
		type = ConnectorType.OUTPUT,
		description = "Logs how many triples each model contains.",
		properties = @LdioProperty(name = TripleCountOutConnector.LABEL, defaultValue = "default",
				example = "from-plugins-folder", description = "Label added to every log line."))
public class TripleCountOutConnector implements LdioOutputConfigurator {
	public static final String LABEL = "label";

	@Override
	public LdiComponent configure(ComponentProperties properties) {
		// The declared default is applied before configure() is called, so the property is always present.
		return new TripleCountOut(properties.getProperty(LABEL));
	}
}
