package org.openldes.ldio;

import org.openldes.ldi.RmlAdapter;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.pipeline.creation.LdioAdapterConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import static org.openldes.ldio.LdioRmlAdapterConnector.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.ADAPTER,
		description = "Transforms a non-LD object (json/CSV/XML) to an RDF object with an RML mapping.",
		properties = @LdioProperty(name = LdioRmlAdapterConnector.MAPPING, required = true,
				description = "Path to content of RML/content of RML mapping.",
				example = "mapping.ttl",
				supportedValues = "Path/String"))
public class LdioRmlAdapterConnector implements LdioAdapterConfigurator {
	public static final String NAME = "Ldio:RmlAdapter";
	public static final String MAPPING = "mapping";

	@Override
	public LdiAdapter configure(ComponentProperties config) {
		String rmlMapping = config.getOptionalPropertyFromFile(MAPPING).orElse(config.getProperty(MAPPING));

		return new RmlAdapter(rmlMapping);
	}
}
