package org.openldes.ldio;

import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

@LdioConnector(
		name = LdioNoopOut.NAME,
		type = ConnectorType.OUTPUT,
		description = "Discards every model. Useful for pipelines whose transformers do the actual work, and for testing.")
public class LdioNoopOutConnector implements LdioOutputConfigurator {

	@Override
	public LdiComponent configure(ComponentProperties config) {
		return new LdioNoopOut();
	}
}
